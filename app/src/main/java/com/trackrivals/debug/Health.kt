package com.trackrivals.debug

import java.util.Locale

/** A copy of one car's readings for the screen. Times are in milliseconds, voltages in millivolts, signal in dBm. */
data class Reading(
    val id: String, val up: Boolean, val upMs: Long, val quietMs: Long?, val mv: Int?, val highestMv: Int?, val lowestMv: Int?, val onCharger: Boolean, val saysLow: Boolean, val rssi: Int?,
    val asked: Int, val measured: Int?, val piece: Int?, val messages: Int, val damaged: Int, val drops: Int, val lastDrop: String?,
)

/** Cars on the charger do not drive, and look as if the game is broken. @param names of the cars that say they are on it */
fun chargerLine(names: List<String>): String? = when (names.size) {
    0 -> null
    1 -> "${names[0]} is on the charger. Put it on the track."
    else -> "${names.dropLast(1).joinToString()} and ${names.last()} are on the charger. Put them on the track."
}

/** Everything worth knowing about one car while testing. */
class Health(private val id: String) {
    private var up = false
    private var since = 0L
    private var heardAt: Long? = null
    private var mv: Int? = null
    private var highestMv: Int? = null
    var onCharger = false; private set
    var saysLow = false; private set
    private var full = false
    private var spentMs = 0L
    private var lowestMv: Int? = null
    private var rssi: Int? = null
    private var asked = 0
    private var measured: Int? = null
    private var piece: Int? = null
    private var messages = 0
    private var damaged = 0
    private var drops = 0
    private var lastDrop: String? = null
    /** False while a car is linked but has not said a word: it looks connected and does nothing. */
    var answered = false; private set
    private var silentAt: Long? = null

    fun connected(t: Long) { up = true; answered = false; since = t; heardAt = t; asked = 0; measured = null; lowestMv = null; highestMv = null; rssi = null; onCharger = false; saysLow = false; full = false }
    /** @return true for the first message since the car connected */
    fun heard(t: Long): Boolean { heardAt = t; messages++; silentAt = null; return !answered.also { answered = true } }
    /** The car links up again and again but never answers. Only a restart helped so far. */
    fun silent(t: Long) = (up && !answered && t - since > ANSWER_MS) || (!answered && silentAt?.let { t - it < SILENT_MS } == true)
    fun damaged() { damaged++ }
    fun signal(dbm: Int) { rssi = dbm }
    fun asked(mm: Int) { asked = mm }
    /** A car that reads the track is not on the charger, whatever it said last. */
    fun position(piece: Int, mm: Int) { this.piece = piece; measured = mm; onCharger = false }
    fun battery(v: Int, t: Long) { mv = v; highestMv = maxOf(highestMv ?: v, v); if (v <= (lowestMv ?: v)) { lowestMv = v; spentMs = t - since } }
    /** @return true if this is news */
    fun status(onCharger: Boolean, low: Boolean, full: Boolean): Boolean { val news = onCharger != this.onCharger || low != saysLow || full != this.full; this.onCharger = onCharger; saysLow = low; this.full = full; return news }

    /** The car is gone although the game still wants it. Returns the line for the log. */
    fun dropped(t: Long, why: String): String {
        val cause = cause()
        val line = "event=dropout car=$id why='$why' up_ms=${t - since} quiet_ms=${heardAt?.let { t - it }} mv=$mv highest_mv=$highestMv lowest_mv=$lowestMv says_low=$saysLow rssi=$rssi asked_mm=$asked guess='$cause'"
        if (!answered) silentAt = t
        up = false; drops++; lastDrop = cause; measured = null; onCharger = false; saysLow = false
        return line
    }

    fun released() { up = false; measured = null }

    /** A guess from the last readings. The battery limits fit the first real run, on worn batteries (26 December 2026); the signal limits are estimates. */
    private fun cause(): String {
        val low = lowestMv; val high = highestMv; val dbm = rssi
        return when {
            !answered -> "The car connected but never answered. Restart it with its own button"
            saysLow -> "Battery: the car said it was low${if (low != null) ", at ${volts(low)}" else ""}"
            low != null && low < LOW_MV -> "Battery: it fell to ${volts(low)}"
            low != null && high != null && high - low >= SAG_MV && spentMs < SAG_MS -> "Battery: it fell from ${volts(high)} to ${volts(low)} in ${spentMs / 1000} s"
            dbm != null && dbm <= WEAK_DBM -> "Signal: it was weak, $dbm dBm"
            dbm != null && dbm >= STRONG_DBM -> "Car lost power: the signal was strong until it went silent"
            else -> "Not clear from the readings"
        }
    }

    fun reading(t: Long) = Reading(id, up, if (up) t - since else 0, if (up) heardAt?.let { t - it } else null, mv, highestMv, lowestMv, onCharger, saysLow, rssi, asked, measured, piece, messages, damaged, drops, lastDrop)

    companion object {
        /** A healthy car answers within a tenth of a second. */
        const val ANSWER_MS = 3_000L
        /** Longer than the pause between two attempts to connect. */
        const val SILENT_MS = 30_000L
        const val LOW_MV = 3_550
        const val SAG_MV = 250
        const val SAG_MS = 180_000L
        const val WEAK_DBM = -88
        const val STRONG_DBM = -80
        fun volts(mv: Int) = String.format(Locale.ROOT, "%.2f V", mv / 1000.0)
    }
}

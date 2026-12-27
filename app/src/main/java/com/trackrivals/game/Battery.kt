package com.trackrivals.game

import kotlin.math.roundToInt

enum class Power { UNKNOWN, CHARGING, CHARGED, MEASURING, RUNNING }

/**
 * What the game can honestly say about one car's battery.
 * @param percent measured: of what a healthy battery holds, and only off the charger
 * @param guess while nothing can be measured: how full it should be by now, from the time on the charger
 * @param atLeast it was charging before the game saw it, so the guess is only the least it can be
 * @param worn it ran low within minutes of a full charge
 * @param lastRunS how long the car drove on its last full charge
 */
data class BatteryView(val power: Power = Power.UNKNOWN, val percent: Int? = null, val low: Boolean = false, val chargeLeftMs: Long? = null, val worn: Boolean = false, val lastRunS: Int? = null, val guess: Int? = null, val atLeast: Boolean = false) {
    val onCharger get() = power == Power.CHARGING || power == Power.CHARGED

    /** How full, measured or not. */
    val full get() = percent ?: guess
    /** The same for the screen. Only a measured number, or a finished charge, goes without "about". */
    val number get() = percent?.let { "$it %" } ?: guess?.let { if (power == Power.CHARGED) "$it %" else if (atLeast) "at least $it %" else "about $it %" }

    /** For next to the number. */
    val state get() = when (power) { Power.RUNNING -> if (low) "Low. Charge it before you race" else "left"; Power.MEASURING -> if (guess != null) "Measuring" else line; else -> line }

    /** All of it in one line, for where no number stands next to it. */
    val line get() = when (power) {
        Power.UNKNOWN -> "Battery not known yet"
        Power.CHARGING -> "Charging" + (chargeLeftMs?.let { ", ${minutes(it)} to go" } ?: "")
        Power.CHARGED -> "Charged"
        Power.MEASURING -> "Measuring the battery"
        Power.RUNNING -> if (low) "Low, $percent %. Charge it before you race" else "Battery $percent %"
    }

    /** The line and the number together. */
    val told get() = if (percent != null) line else listOfNotNull(line, number).joinToString(", ")

    /** For places with little room. Null if there is nothing worth saying. */
    val short get() = when (power) { Power.CHARGING -> "charging"; Power.CHARGED -> "charged"; Power.RUNNING -> "battery"; else -> guess?.let { "battery" } }?.let { w -> number?.let { "$w, $it" } ?: w }

    /** What the last charge was worth. */
    val note get() = when {
        worn && lastRunS != null -> "Worn battery. Its last full charge gave ${span(lastRunS)} of driving."
        worn -> "Worn battery. It ran low within minutes of a full charge."
        lastRunS != null -> "Its last full charge gave ${span(lastRunS)} of driving."
        else -> null
    }

    private fun minutes(ms: Long) = if (ms < 60_000) "less than a minute" else (ms / 60_000.0).roundToInt().let { "about $it ${if (it == 1) "minute" else "minutes"}" }
    private fun span(s: Int) = if (s < 100) "$s seconds" else (s / 60.0).roundToInt().let { "$it ${if (it == 1) "minute" else "minutes"}" }
}

/**
 * Follows one real car's battery. What it relies on was seen in the logs of five real cars on 26 December 2026:
 * - On the charger the car keeps repeating an old voltage, so a voltage from there says nothing.
 * - The car says it is full 6 minutes after it is put on the charger, however empty it was. That is a timer, not a measurement.
 * - A drained car that restarts on the charger says it is full at once.
 * - For the first 20 seconds off the charger, or after a restart, the voltage reads up to 0.3 V too high.
 * - It says it is low near 3.55 V and goes silent near 3.3 V.
 */
class Battery(saved: String? = null) {
    var lastRunS: Int? = saved?.substringBefore(',')?.trim()?.toIntOrNull(); private set
    var worn = saved?.substringAfter(',', "")?.trim() == "1"; private set
    val saved get() = "${lastRunS ?: ""},${if (worn) 1 else 0}"

    private var docked: Boolean? = null                                     // unknown until the car says so
    private var dockedAt: Long? = null
    private var seenAt = 0L                                                  // on the charger, whether it just arrived or not
    private var full = false
    private var saidNotFull = false                                         // since it was put on the charger
    private var settleFrom: Long? = null
    private var beganFull = false
    private var saidLow = false
    private val recent = ArrayDeque<Int>()
    private var shown: Int? = null
    /** How full it was when it was put on the charger, and when it was taken off. Not measured there, but known from before or from the time. */
    private var before = 0
    private var lifted: Int? = null
    private var driving = false
    private var drivingAt = 0L
    private var driveMs = 0L
    private var restMs = 0L
    private var last: Long? = null
    private var goneAt: Long? = null

    fun connected(t: Long) {
        // After a long gap anything may have happened to the car, even a new battery.
        if (goneAt?.let { t - it > FORGET_MS } != false) { docked = docked.takeIf { it == false }; dockedAt = null; full = false; beganFull = false; lifted = null; before = 0; clear() }
        settleFrom = t; driving = false; last = t; goneAt = null
    }

    fun gone(t: Long) { if (goneAt != null) return; pass(t); if (docked != true) judge(); driving = false; last = null; goneAt = t }

    fun asked(mm: Int, t: Long) { pass(t); if ((mm > 0) != driving) { driving = mm > 0; drivingAt = t } }

    fun status(onCharger: Boolean, low: Boolean, full: Boolean, t: Long) {
        pass(t)
        if (onCharger) {
            if (docked != true) { if (docked == false) judge(); dockedAt = if (docked == false) t else null; seenAt = t; saidNotFull = false; before = shown ?: lifted ?: 0; lifted = null; clear() }
            docked = true
            this.full = full
            if (!full) saidNotFull = true
        } else {
            if (docked == true || (docked == null && full)) leave(t, docked == null || charged(t))
            docked = false
            if (low && !saidLow) { saidLow = true; if (beganFull && driveMs < HEALTHY_DRIVE_MS && driveMs + restMs < HEALTHY_MS) worn = true }
        }
    }

    /** A car that reads the track is not on the charger, whatever it said last. */
    fun onTrack(t: Long) { if (docked == true) { pass(t); leave(t, charged(t)); docked = false } }

    fun volts(mv: Int, t: Long) {
        pass(t)
        if (docked == true) return
        val now = percentOf(mv + if (driving && t - drivingAt > LOAD_MS) DRIVING_SAG_MV else 0)
        // Too high just after charging, so the only thing it can prove there is that the battery is nearly empty.
        if (settleFrom?.let { t - it < SETTLE_MS } == true) { if (now < EARLY_PERCENT) shown = minOf(shown ?: 100, now); return }
        recent.addLast(now); if (recent.size > READINGS) recent.removeFirst()
        val middle = recent.sorted()[recent.size / 2]
        shown = if (shown == null || recent.size < READINGS) minOf(middle, shown?.takeIf { it < EARLY_PERCENT } ?: 100) else minOf(shown!!, middle)
    }

    fun view(t: Long): BatteryView {
        if (docked == true) return if (charged(t)) BatteryView(Power.CHARGED, worn = worn, lastRunS = lastRunS, guess = 100) else BatteryView(Power.CHARGING, chargeLeftMs = dockedAt?.let { (CHARGE_MS - (t - it)).coerceAtLeast(0) }, worn = worn, lastRunS = lastRunS, guess = byTime(t), atLeast = dockedAt == null)
        val p = shown?.let { if (saidLow) minOf(it, LOW_PERCENT) else it } ?: return BatteryView(if (settleFrom != null) Power.MEASURING else Power.UNKNOWN, worn = worn, lastRunS = lastRunS, guess = lifted.takeIf { settleFrom != null })
        return BatteryView(Power.RUNNING, p, saidLow || p <= LOW_PERCENT, worn = worn, lastRunS = lastRunS)
    }

    /** Its own word counts if the game did not see it arrive, or saw it charging first. */
    private fun charged(t: Long) = full && dockedAt.let { it == null || saidNotFull || t - it >= CHARGE_MS }

    /** Estimated: evenly from what it had to full, over the 6 minutes. If the game did not see the car arrive, from nothing and from when it saw it first. */
    private fun byTime(t: Long): Int? {
        val from = if (dockedAt == null) 0 else before
        val now = (from + (100 - from) * (t - (dockedAt ?: seenAt)).coerceIn(0, CHARGE_MS).toDouble() / CHARGE_MS).roundToInt().coerceAtMost(99)
        return now.takeIf { dockedAt != null || it >= 5 }
    }

    private fun clear() { recent.clear(); shown = null; saidLow = false; driveMs = 0; restMs = 0 }
    private fun leave(t: Long, wasFull: Boolean) { lifted = if (wasFull) 100 else byTime(t); clear(); settleFrom = t; beganFull = wasFull }

    private fun pass(t: Long) {
        val d = last?.let { (t - it).coerceIn(0, 15_000) } ?: 0
        last = t
        if (docked == true) return
        if (driving) driveMs += d else restMs += d
        if (beganFull && !saidLow && driveMs >= HEALTHY_DRIVE_MS) worn = false
    }

    /** A run from full to low tells what a charge is worth, unless the car mostly stood still. */
    private fun judge() { if (beganFull && (saidLow || (shown ?: 100) <= LOW_PERCENT) && driveMs >= 5_000 && restMs <= 3 * driveMs + 60_000) lastRunS = (driveMs / 1000).toInt() }

    companion object {
        /** Observed: 5 min 58 s, five times. */
        const val CHARGE_MS = 360_000L
        /** Observed on worn batteries. */
        const val SETTLE_MS = 20_000L
        /** Observed on a healthy car in its first races. A worn one drops far more, and that is worth showing. */
        const val DRIVING_SAG_MV = 40
        /** Estimated, as are all numbers below. */
        const val LOAD_MS = 1_500L
        const val READINGS = 5
        const val EARLY_PERCENT = 30
        const val LOW_PERCENT = 15
        const val HEALTHY_DRIVE_MS = 180_000L
        const val HEALTHY_MS = 600_000L
        const val FORGET_MS = 120_000L

        /** A healthy battery of this kind at a light load. The bottom end fits what the cars did. */
        private val CURVE = listOf(3300 to 0, 3400 to 2, 3500 to 5, 3600 to 11, 3650 to 17, 3700 to 26, 3750 to 38, 3800 to 50, 3870 to 65, 3950 to 80, 4050 to 92, 4150 to 100)

        fun percentOf(mv: Int): Int {
            if (mv <= CURVE.first().first) return 0
            val i = CURVE.indexOfFirst { mv < it.first }.takeIf { it > 0 } ?: return 100
            val (v0, p0) = CURVE[i - 1]; val (v1, p1) = CURVE[i]
            return (p0 + (p1 - p0) * (mv - v0).toDouble() / (v1 - v0)).roundToInt()
        }
    }
}

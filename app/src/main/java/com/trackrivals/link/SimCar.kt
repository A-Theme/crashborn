package com.trackrivals.link

import com.trackrivals.game.Kind
import com.trackrivals.game.Piece
import com.trackrivals.game.Track
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.random.Random

/** Faults a simulated car can have, to prove the game copes with each. Chances are per track piece. */
class SimFaults(
    val missedCodes: Double = 0.1, val garbage: Double = 0.0, val wrongCode: Double = 0.0, val missedBars: Double = 0.0,
    /** The car loses the track for a moment on every strip. */
    val confusedByStrip: Boolean = false,
    /** The strip answers with a different one of its three codes each time. */
    val stripCodeVaries: Boolean = false,
    /** The car does not know the message for turning round and drives on. */
    val neverTurns: Boolean = false,
)

/**
 * A car that exists only in memory. It takes the same bytes as a real car and answers with the same bytes, so everything
 * above the radio is tested by it. [step] moves it.
 */
class SimCar(
    override val id: String, override val model: Int?, private val track: Track, startPiece: Int, private val events: CarEvents,
    var faults: SimFaults = SimFaults(), private val rng: Random = Random(1),
) : CarPort {
    override val simulated = true
    @Volatile override var state = LinkState.OFF; private set
    @Volatile override var wanted = false; private set

    var piece = startPiece; private set
    /** 1 along the scan, -1 after turning round. Left and right are always the car's own. */
    var dir = 1; private set
    var along = 0.05; private set
    var speedMm = 0.0; private set
    private var wantMm = 0
    private var accel = 1000
    var offsetMm = -23f; private set
    private var wantOffset = -23f
    private var sideMm = 300
    var batteryMv = 4000.0
    private var codeRead = false
    private var downMs = 0L
    private var clock = 0L
    private var deafUntil = 0L
    val received = ArrayList<ByteArray>()

    override fun connect() { wanted = true; if (state != LinkState.READY && downMs <= 0) up() }
    private fun up() { state = LinkState.READY; events.onLink(this, true); send("sdk_mode", Cmd.sdkMode()) }
    override fun disconnect() { wanted = false; down(0) }

    /** Picks the car up and puts it down at the start of a piece, driving the usual way. @param side millimetres from the middle, or null to leave that as it is */
    fun putDown(on: Int, side: Float? = null) { piece = on; along = 0.05; codeRead = false; dir = 1; if (side != null) { offsetMm = side; wantOffset = side } }

    /** Something solid is in the way: the car is pushed back this far on its piece, and rolls no faster than [mm]. For tests. */
    internal fun blocked(back: Double, mm: Double) { along = max(0.0, along - back); speedMm = min(speedMm, mm) }

    /** Drops the connection. It comes back by itself after [ms] if the game still wants the car. */
    fun dropOut(ms: Long) = down(ms)
    private fun down(ms: Long) { downMs = ms; wantMm = 0; if (state == LinkState.READY) { state = LinkState.OFF; events.onLink(this, false) } }

    override fun send(name: String, bytes: ByteArray) {
        if (state != LinkState.READY) return
        check(Cmd.mayBeSent(bytes)) { "a message that must never reach a car: ${Decode.hex(bytes)}" }
        if (received.size < 20_000) received.add(bytes)
        val b = ByteBuffer.wrap(bytes, 2, bytes.size - 2).order(ByteOrder.LITTLE_ENDIAN)
        when (bytes[1].toInt() and 0xff) {
            Msg.SET_SPEED -> { wantMm = b.short.toInt(); accel = max(b.short.toInt(), 100) }
            Msg.CHANGE_LANE -> { sideMm = max(b.short.toInt(), 50); b.short; wantOffset = b.float }
            // Observed on a real car: told twice within 53 ms, it turned once.
            Msg.TURN -> if (!faults.neverTurns && clock >= deafUntil) { deafUntil = clock + 900; along = lengthOf(track.pieces[piece]) - along; dir = -dir; offsetMm = -offsetMm; wantOffset = -wantOffset; speedMm *= 0.3; codeRead = along >= lengthOf(track.pieces[piece]) * 0.4 }
            Msg.PING_REQ -> say(Msg.PING_RESP) {}
            Msg.BATTERY_REQ -> say(Msg.BATTERY_RESP) { putShort(batteryMv.toInt().toShort()) }
        }
    }

    private fun say(id: Int, body: ByteBuffer.() -> Unit) {
        val b = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
        b.put(0).put(id.toByte()); b.body()
        val n = b.position(); b.put(0, (n - 1).toByte())
        raw(b.array().copyOf(n))
    }

    /** Hands the game any bytes at all, exactly as the radio would. */
    fun raw(bytes: ByteArray?) = events.onMessage(this, Decode.rx(bytes))

    private fun lengthOf(p: Piece) = if (p.turn == 0) Track.lengthOf(p) else (Track.RADIUS_M + p.turn * dir * offsetMm / 1000) * PI / 2

    fun step(ms: Long) {
        clock += ms
        if (state != LinkState.READY) {
            if (downMs > 0) { downMs -= ms; if (downMs <= 0 && wanted) up() }
            speedMm = max(0.0, speedMm - 2500 * ms / 1000.0)
            return
        }
        val dt = ms / 1000.0
        speedMm += (wantMm - speedMm).let { sign(it) * min(abs(it), accel * dt) }
        val side = (wantOffset - offsetMm).let { sign(it) * min(abs(it), sideMm * dt.toFloat() * min(1f, speedMm.toFloat() / 200)) }
        offsetMm += side
        batteryMv -= speedMm * dt * 0.0002                                  // slow, or a long practice would end with a low battery
        var move = speedMm / 1000 * dt
        while (move > 0) {
            val p = track.pieces[piece]
            val len = lengthOf(p)
            if (!codeRead && along >= len * 0.4) { codeRead = true; readCode(p) }
            val left = len - along
            if (move < left) { along += move; if (!codeRead && along >= len * 0.4) { codeRead = true; readCode(p) }; return }
            move -= left
            along = 0.0
            codeRead = false
            if (rng.nextDouble() >= faults.missedBars) bar(p, len)
            piece = (piece + dir + track.size) % track.size
            if (track.pieces[piece].kind == Kind.STRIP) {
                say(Msg.STRIP_CROSSED) { put(1) }
                if (faults.confusedByStrip) say(Msg.DELOCALIZED) {}
            }
        }
    }

    private fun readCode(p: Piece) {
        if (rng.nextDouble() < faults.garbage) raw(ByteArray(rng.nextInt(0, 21)).also { rng.nextBytes(it) })
        if (rng.nextDouble() < faults.missedCodes) return
        val id = when {
            rng.nextDouble() < faults.wrongCode -> rng.nextInt(1, 60)
            p.kind == Kind.STRIP && faults.stripCodeVaries -> listOf(53, 54, 57).random(rng)
            else -> p.id
        }
        say(Msg.POSITION_UPDATE) {
            put(3); put(id.toByte()); putFloat(offsetMm); putShort(speedMm.toInt().toShort()); put(if (p.reversed != (dir < 0)) 0x47 else 0x07)
            put(0); put(0); putShort(0); putShort(wantMm.toShort())
        }
    }

    private fun bar(p: Piece, len: Double) {
        val half = 0.0175 * PI / 2 * p.turn * dir
        say(Msg.TRANSITION_UPDATE) {
            put(0); put(0); putFloat(offsetMm); put(0); put(0); putShort(0); put(0); put(0); put(0); put(0)
            put(((len - half) * 100).toInt().toByte()); put(((len + half) * 100).toInt().toByte())
        }
    }

    companion object {
        /** Builds a drivable track from a layout's shape, with the strip on one of its straights if there is room. */
        /** @param stripAt which letter of [shape] is the strip, or the first straight after the start */
        fun trackFor(shape: String, strip: Boolean, stripAt: Int = -1): Track {
            var strips = if (strip) 1 else 0
            val curves = intArrayOf(17, 18, 20, 23)
            val straights = intArrayOf(36, 39, 40, 48)
            val out = ArrayList<Piece>()
            shape.forEachIndexed { i, ch ->
                when {
                    ch == 'L' -> out.add(Piece(curves[i % 4], false, 1))
                    ch == 'R' -> out.add(Piece(curves[i % 4], true, -1))
                    i == 0 -> { out.add(Piece(34, false, 0)); out.add(Piece(33, false, 0)) }
                    strips > 0 && (if (stripAt < 0) i > 1 else i == stripAt) -> { strips--; out.add(Piece(57, false, 0)) }
                    else -> out.add(Piece(straights[i % 4], false, 0))
                }
            }
            return Track(out)
        }
    }
}

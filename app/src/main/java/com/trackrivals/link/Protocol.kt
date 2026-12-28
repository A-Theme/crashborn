package com.trackrivals.link

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

// From Electric Racer (Apache-2.0), changed for Crashborn. Wire format per the makers' open drive-sdk (Apache-2.0).
// Frame: [size][msgId][payload...], size = 1 + payload length, little-endian, max 20 bytes.

object Uuids {
    val SERVICE: UUID = UUID.fromString("BE15BEEF-6186-407E-8381-0BD89C4D8DF4")
    val READ: UUID = UUID.fromString("BE15BEE0-6186-407E-8381-0BD89C4D8DF4")
    val WRITE: UUID = UUID.fromString("BE15BEE1-6186-407E-8381-0BD89C4D8DF4")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}

object Msg {
    const val DISCONNECT = 0x0d
    const val PING_REQ = 0x16
    const val PING_RESP = 0x17
    const val VERSION_REQ = 0x18
    const val VERSION_RESP = 0x19
    const val BATTERY_REQ = 0x1a
    const val BATTERY_RESP = 0x1b
    const val SET_SPEED = 0x24
    const val CHANGE_LANE = 0x25
    const val POSITION_UPDATE = 0x27
    const val TRANSITION_UPDATE = 0x29
    const val INTERSECTION_UPDATE = 0x2a
    const val DELOCALIZED = 0x2b
    const val SET_OFFSET = 0x2c
    const val OFFSET_UPDATE = 0x2d
    const val TURN = 0x32
    const val LIGHTS_PATTERN = 0x33
    /** Observed on real cars on 26 December 2026: on the track, on the charger, battery low, battery full. */
    const val STATUS = 0x3f
    const val STRIP_CROSSED = 0x53
    const val SDK_MODE = 0x90
}

object Cmd {
    /**
     * The only messages this app can send to a car. [mayBeSent] is checked at the last step before the radio, so nothing
     * else (a firmware or model update above all) can go out, even by mistake.
     */
    private val ALLOWED = setOf(
        Msg.DISCONNECT, Msg.PING_REQ, Msg.VERSION_REQ, Msg.BATTERY_REQ, Msg.SET_SPEED, Msg.CHANGE_LANE,
        Msg.SET_OFFSET, Msg.LIGHTS_PATTERN, Msg.SDK_MODE, Msg.TURN,
    )

    fun mayBeSent(b: ByteArray) =
        b.size in 2..20 && (b[0].toInt() and 0xff) == b.size - 1 && (b[1].toInt() and 0xff) in ALLOWED

    private fun frame(id: Int, build: ByteBuffer.() -> Unit = {}): ByteArray {
        val b = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
        b.put(0).put(id.toByte())
        b.build()
        val len = b.position()
        b.put(0, (len - 1).toByte())
        return b.array().copyOf(len)
    }

    fun ping() = frame(Msg.PING_REQ)
    fun version() = frame(Msg.VERSION_REQ)
    fun battery() = frame(Msg.BATTERY_REQ)
    fun disconnect() = frame(Msg.DISCONNECT)
    fun sdkMode() = frame(Msg.SDK_MODE) { put(1); put(1) }

    fun speed(mmPerSec: Int, accelMmPerSec2: Int) = frame(Msg.SET_SPEED) {
        putShort(mmPerSec.coerceIn(0, MAX_SPEED_MM).toShort()); putShort(accelMmPerSec2.coerceIn(0, 30_000).toShort()); put(0)
    }

    fun changeLane(offsetMm: Float, hSpeedMmPerSec: Int, hAccelMmPerSec2: Int) = frame(Msg.CHANGE_LANE) {
        putShort(hSpeedMmPerSec.toShort()); putShort(hAccelMmPerSec2.toShort()); putFloat(offsetMm); put(0); put(0)
    }

    /** Turns the car round on the spot: kind 3 is a U-turn, 0 means at once. As drive-sdk describes it; no car here can test it yet. */
    fun turnRound() = frame(Msg.TURN) { put(3); put(0) }

    fun setOffset(offsetMm: Float) = frame(Msg.SET_OFFSET) { putFloat(offsetMm) }

    /** One channel of a light pattern. Intensity 0..14; for a flash [start] and [end] are moments, 0..11. [cycles] is per ten seconds. */
    class Channel(val channel: Int, val effect: Int, val start: Int, val end: Int, val cycles: Int)

    /** Always the full 3-channel frame, as drive-sdk sends it. */
    fun lightsPattern(channels: List<Channel>) = frame(Msg.LIGHTS_PATTERN) {
        val use = channels.take(3)
        put(use.size.toByte())
        for (i in 0 until 3) {
            val c = use.getOrNull(i)
            put((c?.channel ?: 0).toByte()); put((c?.effect ?: 0).toByte())
            put((c?.start ?: 0).coerceIn(0, 14).toByte()); put((c?.end ?: 0).coerceIn(0, 14).toByte())
            put((c?.cycles ?: 0).toByte())
        }
    }

    const val CH_RED = 0
    const val CH_TAIL = 1
    const val CH_BLUE = 2
    const val CH_GREEN = 3
    /** The two front lights: left and right, or red and green, depending on the car. */
    const val CH_FRONT_A = 4
    const val CH_FRONT_B = 5
    const val FX_STEADY = 0
    const val FX_THROB = 2
    const val FX_FLASH = 3
    const val FX_RANDOM = 4

    /** Hard ceiling for any speed command. The fastest value in the spec is 1.9 m/s plus a 0.6 m/s boost. */
    const val MAX_SPEED_MM = 2500
}

/** What a car said. Every byte sequence decodes to exactly one of these; none of them throws. */
sealed interface CarMsg {
    /** @param reversed the car read this piece's code backwards, which tells a left curve from a right one */
    data class Position(val piece: Int, val offsetMm: Float, val speedMm: Int, val reversed: Boolean) : CarMsg
    data class Transition(val offsetMm: Float, val leftCm: Int, val rightCm: Int) : CarMsg
    data class Battery(val mv: Int) : CarMsg
    data class Offset(val offsetMm: Float) : CarMsg
    /** What the car itself says about its battery and where it stands. */
    data class Status(val onTrack: Boolean, val onCharger: Boolean, val low: Boolean, val full: Boolean) : CarMsg
    data object StripCrossed : CarMsg
    data object Delocalized : CarMsg
    data object Pong : CarMsg
    data class Version(val value: Int) : CarMsg
    /** A message this app does not use, or does not know. */
    data class Other(val id: Int) : CarMsg
    /** Cut off, empty or otherwise damaged. */
    data class Bad(val why: String) : CarMsg
}

object Decode {
    fun hex(b: ByteArray?) = b?.joinToString("") { "%02x".format(it) } ?: "null"

    private const val PARSE_REVERSED = 0x40

    fun rx(bytes: ByteArray?): CarMsg {
        if (bytes == null || bytes.size < 2) return CarMsg.Bad("too short")
        return try { decode(bytes) } catch (e: java.nio.BufferUnderflowException) { CarMsg.Bad("cut off") }
    }

    private fun decode(bytes: ByteArray): CarMsg {
        val id = bytes[1].toInt() and 0xff
        val p = ByteBuffer.wrap(bytes, 2, bytes.size - 2).order(ByteOrder.LITTLE_ENDIAN)
        fun u8() = p.get().toInt() and 0xff
        fun u16() = p.short.toInt() and 0xffff
        // NaN or infinity from a damaged message would poison every later calculation, so read it as "not known".
        fun offset() = p.float.let { if (it.isFinite()) it else NO_OFFSET }
        return when (id) {
            Msg.PING_RESP -> CarMsg.Pong
            Msg.VERSION_RESP -> CarMsg.Version(u16())
            Msg.BATTERY_RESP -> CarMsg.Battery(u16())
            Msg.POSITION_UPDATE -> {
                u8()                                         // location within the piece
                CarMsg.Position(u8(), offset(), u16(), (u8() and PARSE_REVERSED) != 0)
            }
            Msg.TRANSITION_UPDATE -> {
                u8(); u8()                                   // piece and previous piece: always 0 on these cars
                val off = offset()
                repeat(8) { u8() }                           // lane change ids, lane change speed, drift, activity, up, down
                CarMsg.Transition(off, u8(), u8())
            }
            Msg.OFFSET_UPDATE -> CarMsg.Offset(offset())
            // Its payload is not documented and not needed: the message itself says "this car is on the strip".
            Msg.STRIP_CROSSED -> CarMsg.StripCrossed
            Msg.DELOCALIZED -> CarMsg.Delocalized
            Msg.STATUS -> CarMsg.Status(u8() != 0, u8() != 0, u8() != 0, u8() != 0)
            else -> CarMsg.Other(id)
        }
    }

    /** What a car itself reports when it has no lane reference yet is 654321; anything past [OFFSET_LIMIT] means the same. */
    const val NO_OFFSET = 654321f
    const val OFFSET_LIMIT = 1000f
}

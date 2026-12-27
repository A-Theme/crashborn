package com.trackrivals

import com.trackrivals.link.CarMsg
import com.trackrivals.link.Cmd
import com.trackrivals.link.Decode
import com.trackrivals.link.Radio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MessageTest {
    private fun hex(s: String) = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test fun realMessagesDecode() {
        assertEquals(CarMsg.Battery(3881), Decode.rx(hex("03 1b 29 0f")))          // from a real car
        assertEquals(CarMsg.Status(false, true, false, true), Decode.rx(hex("05 3f 00 01 00 01")))   // a real car, full, on its charger
        assertEquals(CarMsg.Status(true, false, true, false), Decode.rx(hex("05 3f 01 00 01 00")))   // a real car, nearly empty, on the track
        assertTrue(Decode.rx(hex("03 3f 00 01")) is CarMsg.Bad)
        assertEquals(CarMsg.Version(0x3060), Decode.rx(hex("05 19 60 30 00 00")))  // from a real car
        assertEquals(CarMsg.Position(57, -23f, 300, true), Decode.rx(hex("10 27 03 39 0000b8c1 2c01 47 00 00 0000 2c01")))
        assertEquals(CarMsg.Transition(23f, 41, 46), Decode.rx(hex("11 29 00 00 0000b841 00 00 0000 00 00 00 00 29 2e")))
    }

    @Test fun stripMessageOfAnyLengthCounts() {
        for (n in 0..18) assertEquals(CarMsg.StripCrossed, Decode.rx(byteArrayOf((n + 1).toByte(), 0x53) + Random(n).nextBytes(n)))
    }

    @Test fun nothingACarSendsCanCrashTheDecoder() {
        assertTrue(Decode.rx(null) is CarMsg.Bad)
        assertTrue(Decode.rx(ByteArray(0)) is CarMsg.Bad)
        // Every message number at every length, then plain noise.
        for (id in 0..255) for (n in 0..24) Decode.rx(byteArrayOf((n + 1).toByte(), id.toByte()) + Random(id * 31 + n).nextBytes(n))
        val r = Random(7)
        repeat(200_000) { Decode.rx(r.nextBytes(r.nextInt(0, 25))) }
    }

    @Test fun cutOffMessagesAreReportedAsBad() {
        val whole = hex("10 27 03 39 0000b8c1 2c01 47 00 00 0000 2c01")
        for (n in 2..10) assertTrue("length $n", Decode.rx(whole.copyOf(n)) is CarMsg.Bad)
    }

    @Test fun damagedNumbersNeverBecomeNaN() {
        for (bits in listOf("0000c07f", "0000807f", "000080ff")) {
            val m = Decode.rx(hex("10 27 03 39 $bits 2c01 47 00 00 0000 2c01")) as CarMsg.Position
            assertTrue(m.offsetMm.isFinite())
        }
    }

    @Test fun onlySafeCommandsCanBeSent() {
        val ok = listOf(Cmd.ping(), Cmd.version(), Cmd.battery(), Cmd.disconnect(), Cmd.sdkMode(), Cmd.speed(900, 1000), Cmd.changeLane(23f, 300, 1000), Cmd.setOffset(0f), Cmd.turnRound(), Cmd.lightsPattern(emptyList()))
        ok.forEach { assertTrue(Decode.hex(it), Cmd.mayBeSent(it)) }
        val sendable = (0..255).filter { Cmd.mayBeSent(byteArrayOf(1, it.toByte())) }
        assertEquals(listOf(0x0d, 0x16, 0x18, 0x1a, 0x24, 0x25, 0x2c, 0x32, 0x33, 0x90), sendable)
        assertFalse(Cmd.mayBeSent(byteArrayOf(5, 0x16)))                            // wrong length byte
        assertFalse(Cmd.mayBeSent(ByteArray(0)))
    }

    @Test fun speedCommandsStayWithinTheLimit() {
        fun mm(b: ByteArray) = (b[2].toInt() and 0xff) or (b[3].toInt() shl 8)
        assertEquals(Cmd.MAX_SPEED_MM, mm(Cmd.speed(99_999, 1000)))
        assertEquals(0, mm(Cmd.speed(-500, 1000)))
    }

    @Test fun damagedAdvertisementsAreIgnored() {
        assertEquals(0x12, Radio.modelOf(hex("09 ff ef be 00 12 01 02 03 04 00")))
        assertNull(Radio.modelOf(null))
        assertNull(Radio.modelOf(hex("09 ff ef be 00")))
        val r = Random(3)
        repeat(50_000) { Radio.modelOf(r.nextBytes(r.nextInt(0, 62))) }
    }
}

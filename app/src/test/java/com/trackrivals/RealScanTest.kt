package com.trackrivals

import com.trackrivals.game.CarBus
import com.trackrivals.game.CarTracker
import com.trackrivals.game.Engine
import com.trackrivals.game.Entry
import com.trackrivals.game.LightFx
import com.trackrivals.game.Phase
import com.trackrivals.game.Pieces
import com.trackrivals.game.Role
import com.trackrivals.link.CarMsg
import com.trackrivals.link.Decode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plays back what two real cars said while they scanned a real track. */
class RealScanTest {
    @Test fun theRecordedScanGivesTheRealTrack() {
        val (engine, tick) = play("/real_scan.txt", listOf("truck" to 18, "muscle" to 19))
        val track = engine.currentTrack!!
        assertEquals(Phase.IDLE, engine.currentPhase)
        assertEquals(listOf(33, 18, 17, 39, 36, 18, 17, 57, 34), track.pieces.map { it.id })
        assertTrue(track.hasStrip && track.closes && track.unknownIds.isEmpty())
        assertEquals("layout_2", engine.view(tick + 100).layout?.id)
        assertNull(engine.view(tick + 100).message)
    }

    /** The scan that gave no map: driven the wrong way round, one curve never read. The user stopped it after 35 seconds. */
    @Test fun aBackwardsScanWithAnUnreadCurveGivesTheTrack() {
        val (engine, tick) = play("/real_scan_backwards.txt", listOf("fa90" to 8, "efaa" to 9, "f939" to 10, "4ba2" to 19))
        val track = engine.currentTrack!!
        assertEquals(Phase.IDLE, engine.currentPhase)
        assertEquals(listOf(33, 23, 57, Pieces.UNREAD_CURVE, 36, 39, 17, 18, 18, 17, 34), track.pieces.map { it.id })
        assertEquals(listOf(0, -1, 0, -1, 0, 0, -1, -1, 1, -1, 0), track.pieces.map { it.turn })
        assertTrue(track.closes && track.hasStrip && track.rightWayRound); assertEquals(0, track.line)
        assertTrue("known after one lap, not two: $doneAt ms", doneAt in 1..20_000)
        assertTrue(engine.view(tick + 100).message!!.contains("backwards"))
        println("layout ${engine.view(tick + 100).layout?.id}, shape ${track.shape}, known after $doneAt ms")
        // In a race the curve's real code may come through after all. It must not look like another track or a wrong turn.
        val t = CarTracker(track); t.onPosition(33, false)
        repeat(3) { t.onTransition() }; repeat(4) { t.onPosition(20, true) }
        assertEquals(3, t.index); assertEquals(0, t.offMap); assertEquals(0, t.wrongWay)
    }

    /** The same shape with the start pieces turned round. The car ran off at one curve, was put back and drove on. */
    @Test fun aCarThatRanOffAndWasPutBackStillGivesTheTrack() {
        val (engine, tick) = play("/real_scan_lost.txt", listOf("fa90" to 8, "efaa" to 9))
        val track = engine.currentTrack!!
        val curve = Pieces.UNREAD_CURVE
        assertEquals(listOf(33, curve, 18, 18, 17, 39, 36, curve, 57, 23, 34), track.pieces.map { it.id })
        assertEquals(listOf(0, 1, -1, 1, 1, 0, 0, 1, 0, 1, 0), track.pieces.map { it.turn })
        assertTrue("one lap after it was put back: $doneAt ms", doneAt in 30_000..34_000)
        assertNull("it drove the usual way", engine.view(tick + 100).message)
        // The whole track was read a minute later. With its codes a race on the map with two gaps must still know where the car is.
        val real = listOf(33 to false, 17 to false, 18 to true, 18 to false, 17 to false, 39 to true, 36 to false, 18 to false, 57 to false, 23 to false, 34 to false)
        for (from in real.indices) {
            val t = CarTracker(track)
            for (k in 0 until 44) {
                val at = (from + k) % real.size
                if (k > 0) t.onTransition()
                t.onPosition(real[at].first, real[at].second)
                if (k >= 11) assertEquals("from $from after $k pieces", at, t.index)
            }
            assertEquals(0, t.offMap); assertEquals(0, t.wrongWay)
        }
    }

    @Test fun nonsenseFromTheWheelsGivesNoTrack() {
        // Lifted, turned round or spinning: none of it may close a loop.
        val r = kotlin.random.Random(7)
        repeat(300) {
            val l = com.trackrivals.game.TrackLearner()
            repeat(40) {
                if (r.nextInt(8) == 0) l.onLost()
                if (r.nextInt(3) == 0) l.onPosition(listOf(33, 34, 17, 18, 36, 57).random(r), r.nextBoolean())
                l.onTransition(r.nextInt(0, 160), r.nextInt(0, 160))?.let { t -> assertTrue(t.closes) }
            }
        }
    }

    private var doneAt = 0L

    private fun play(file: String, cars: List<Pair<String, Int>>): Pair<Engine, Long> {
        val bus = object : CarBus {
            override fun speed(car: String, mm: Int, accel: Int) = Unit
            override fun lane(car: String, offsetMm: Float) = Unit
            override fun calibrate(car: String) = Unit
            override fun lights(car: String, fx: LightFx, rgb: Int) = Unit
            override fun log(line: String) = Unit
        }
        val engine = Engine(bus, SPEC)
        engine.setRoster(cars.map { (id, model) -> SPEC.car(model).let { Entry(id, id, it, 0, if (id == cars[0].first) Role.HUMAN else Role.RIVAL, SPEC.startKit(it)) } })
        cars.forEach { engine.onLink(it.first, true, 0) }
        val start = 1_000L
        engine.startScan(start)
        val lines = javaClass.getResource(file)!!.readText().lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split(" ") }
        assertTrue(lines.size > 50)
        var tick = start
        for ((ms, car, raw) in lines) {
            val t = start + ms.toLong()
            while (tick < t) { engine.tick(tick); tick += 50 }
            when (val m = Decode.rx(raw.chunked(2).map { it.toInt(16).toByte() }.toByteArray())) {
                is CarMsg.Position -> engine.onPosition(car, m.piece, m.reversed, m.offsetMm, t)
                is CarMsg.Transition -> { engine.onOffset(car, m.offsetMm, t); engine.onTransition(car, m.leftCm, m.rightCm, t) }
                is CarMsg.Offset -> engine.onOffset(car, m.offsetMm, t)
                CarMsg.StripCrossed -> engine.onStrip(car, t)
                CarMsg.Delocalized -> engine.onDelocalized(car, t)
                is CarMsg.Bad -> throw AssertionError("a real message did not decode: $raw")
                else -> Unit
            }
            if (doneAt == 0L && engine.currentPhase == Phase.IDLE) doneAt = ms.toLong()
        }
        engine.tick(tick + 50)
        return engine to tick
    }
}

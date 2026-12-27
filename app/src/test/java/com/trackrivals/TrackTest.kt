package com.trackrivals

import com.trackrivals.game.CarTracker
import com.trackrivals.game.Kind
import com.trackrivals.game.Piece
import com.trackrivals.game.Pieces
import com.trackrivals.game.Track
import com.trackrivals.game.TrackLearner
import com.trackrivals.link.SimCar
import com.trackrivals.link.SimFaults
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot

class TrackTest {
    @Test fun pieceTableMatchesTheSpec() {
        val o = JSONObject(File(ROOT, "data/tracks.json").readText()).getJSONObject("piece_ids")
        fun ids(k: String) = o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }
        assertEquals(ids("curve"), Pieces.CURVES)
        assertEquals(ids("strip"), Pieces.STRIPS)
        assertTrue(Pieces.STRAIGHTS.containsAll(ids("straight")))
        assertEquals(o.getInt("start"), Pieces.START)
        assertEquals(o.getInt("finish_line"), Pieces.FINISH)
        (0..255).forEach { Pieces.kind(it) }
        assertEquals(Kind.UNKNOWN, Pieces.kind(200))
    }

    @Test fun everyLayoutClosesAndIsRecognised() {
        SPEC.layouts.forEach { l ->
            val t = SimCar.trackFor(l.shape, strip = true)
            assertTrue(l.name, t.closes)
            assertEquals(l.name, l.shape, t.shape)
            assertEquals(l.name, listOf(l.id), SPEC.layouts.filter { Track.sameShape(t.shape, it.shape) }.map { it.id })
        }
    }

    @Test fun everyLayoutIsLearnedFromOneCarAnyStart() {
        SPEC.layouts.forEach { l -> for (seed in 1..6) {
            val rig = Rig(SimCar.trackFor(l.shape, strip = true), SimFaults(missedCodes = 0.15, stripCodeVaries = true), seed)
            assertTrue("${l.name} seed $seed", rig.scan())
            assertEquals("${l.name} seed $seed", l.id, rig.view.layout?.id)
        } }
    }

    @Test fun oneCleanLapIsEnough() {
        val t = SimCar.trackFor("SSRRSSRR", strip = true)
        val rig = Rig(t, SimFaults(missedCodes = 0.0))
        assertTrue(rig.scan())
        val metres = rig.sims.maxOf { s -> rig.now / 1000.0 * 0.3 }
        assertTrue("took $metres m for a ${t.length} m lap", metres < t.length * 1.5)
    }

    @Test fun badReadsAndNoiseDoNotSpoilTheScan() {
        for (seed in 1..8) {
            val rig = Rig(SimCar.trackFor("SLLSSRRRSL", strip = true), SimFaults(missedCodes = 0.2, wrongCode = 0.04, garbage = 0.2, confusedByStrip = true, stripCodeVaries = true), seed)
            assertTrue("seed $seed", rig.scan())
            assertEquals("seed $seed", "layout_5", rig.view.layout?.id)
        }
    }

    @Test fun unknownPieceIsDrivenAsAStraight() {
        val t = Track(listOf(Piece(34, false, 0), Piece(33, false, 0), Piece(200, false, 0), Piece(18, true, -1), Piece(20, true, -1), Piece(61, false, 0), Piece(40, false, 0), Piece(18, true, -1), Piece(23, true, -1)))
        val rig = Rig(t, SimFaults(missedCodes = 0.0))
        assertTrue(rig.scan())
        assertEquals("layout_2", rig.view.layout?.id)
        assertEquals(setOf(200, 61), rig.view.track!!.unknownIds.toSet())
        assertTrue(rig.log.any { it.startsWith("event=unknown_piece") })
    }

    @Test fun curveDirectionIsCheckedAgainstTheWheels() {
        // The same lap with the read direction meaning the opposite: the wheels must win.
        val l = TrackLearner()
        val lap = listOf(33, 36, 18, 17, 39, 40, 18, 23, 34)
        var t: Track? = null
        l.onTransition(0, 0)
        repeat(3) { for (p in lap) { if (t != null) break; l.onPosition(p, false); t = l.onTransition(if (p in Pieces.CURVES) 38 else 56, if (p in Pieces.CURVES) 49 else 56) } }
        assertNotNull(t)
        assertEquals(4, t!!.pieces.count { it.turn == 1 })       // right wheel went further, so these are left curves
    }

    @Test fun poseMovesSmoothlyAllTheWayRound() {
        SPEC.layouts.forEach { l ->
            val t = SimCar.trackFor(l.shape, strip = false)
            for (lane in listOf(-68f, 0f, 68f)) for (i in 0 until t.size) {
                val a = t.pose(i, 1.0, lane); val b = t.pose((i + 1) % t.size, 0.0, lane)
                assertTrue("${l.name} piece $i lane $lane", hypot(a.x - b.x, a.y - b.y) < 0.001)
            }
        }
        // Positive is to the right of the driving direction.
        val p = SimCar.trackFor("SSRRSSRR", false).pose(0, 0.0, 50f)
        assertEquals(-0.05, p.y, 1e-9)
    }

    // ---- lap counting ----

    private val oval = Track(listOf(18, 36, 17, 39, 20, 40, 23, 34, 33).map { Piece(it, false, if (it in Pieces.CURVES) 1 else 0) })
    private fun CarTracker.drive(n: Int) = repeat(n) { onTransition() }

    @Test fun gridJustBehindLineGetsARunUp() {
        val t = CarTracker(oval)
        t.onPosition(34, false); t.drive(1)
        assertEquals(1, t.crossings)
        t.drive(8); assertEquals(0, t.laps)
        t.drive(1); assertEquals(1, t.laps)
    }

    @Test fun lateReadFixesWhereTheCountBegan() {
        val t = CarTracker(oval)
        t.drive(5); t.onPosition(20, false)
        assertEquals(0, t.crossings)
        t.drive(4); assertEquals(1, t.laps)
    }

    @Test fun oneMisreadCodeMovesNothing() {
        val t = CarTracker(oval)
        t.onPosition(18, false); t.drive(2)
        t.onPosition(40, false)                                  // wrong: the car is on 17
        assertEquals(2, t.index)
        t.drive(1); t.onPosition(39, false)
        assertEquals(3, t.index); assertEquals(3, t.transitions)
    }

    @Test fun missedBarsAreMadeUpAfterTwoReadsAgree() {
        val t = CarTracker(oval)
        t.onPosition(18, false); t.drive(2)
        t.onPosition(39, false); t.drive(1); t.onPosition(20, false)
        assertEquals(4, t.index); assertEquals(4, t.transitions)
    }

    @Test fun codesFromNowhereAreIgnored() {
        val t = CarTracker(oval)
        t.onPosition(18, false)
        for (id in listOf(0, 99, 200, 255)) t.onPosition(id, true)
        assertEquals(0, t.index); assertEquals(0, t.offMap)
    }

    @Test fun afterADropoutTheNextReadPlacesTheCar() {
        val t = CarTracker(oval)
        t.onPosition(18, false); t.drive(1)
        t.lostTouch(); t.onPosition(39, false)
        assertEquals(3, t.index)
        assertNull(CarTracker(oval).index)
        assertFalse(CarTracker(Track(listOf(18, 17, 18, 23).map { Piece(it, false, 1) })).hasLine)
    }
}

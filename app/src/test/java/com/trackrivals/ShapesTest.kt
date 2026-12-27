package com.trackrivals

import com.trackrivals.game.*
import com.trackrivals.link.SimCar
import com.trackrivals.link.SimFaults
import com.trackrivals.ui.pieces
import com.trackrivals.ui.track
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

/** Every shape the game suggests must be buildable from both boxes, scan correctly and be raceable. */
class ShapesTest {
    private val mine = SPEC.shapes.filter { !it.campaign }

    @Test fun everyShapeUsesOnlyPartsFromTheBoxes() {
        assertEquals(20, mine.size)
        assertEquals(SPEC.layouts.map { it.id to it.shape }, SPEC.shapes.filter { it.campaign }.map { it.id to it.shape })
        assertEquals(SPEC.shapes.size, SPEC.shapes.map { it.name }.toSet().size)
        for (s in SPEC.shapes) {
            assertEquals(s.name, s.curves, s.shape.count { it != 'S' }); assertEquals(s.name, s.straights, s.shape.count { it == 'S' })
            val (c, st, r) = if (s.bothBoxes) Triple(12, 7, 4) else Triple(6, 4, 2)
            assertTrue(s.name, s.curves <= c && s.straights <= st && s.risers <= r && s.risers == 2 * s.raised.size)
            assertEquals(s.name, listOf(s.id), SPEC.shapes.filter { Track.sameShape(s.shape, it.shape) }.map { it.id })
            val t = s.track()
            assertTrue(s.name, t.closes); assertEquals(s.name, s.shape, t.shape)
            assertEquals(s.name, 1, t.pieces.count { it.kind == Kind.START })
            assertEquals(s.name, s.pieces(setOf(s.strip)).single(), t.pieces.indexOfFirst { it.kind == Kind.STRIP })
        }
    }

    /** Measured on the map in metres, apart from the tool that chose the shapes. */
    @Test fun roadsOnlyMeetAtABridge() {
        for (s in SPEC.shapes) {
            val t = s.track(); val up = s.pieces(s.raised); var bridges = 0
            val dots = (0 until t.size).map { i -> (0..12).map { t.pose(i, it / 12.0, 0f) } }
            for (i in 0 until t.size) for (j in i + 2 until t.size) {
                if (t.size - j + i < 2) continue
                // The start piece answers as two pieces, so its neighbours are one further away.
                if (t.pieces[i].kind == Kind.START && j == i + 2 || t.pieces[j].kind == Kind.START && i == (j + 2) % t.size || i == 1 && j == t.size - 1) continue
                val near = dots[i].minOf { a -> dots[j].minOf { b -> hypot(a.x - b.x, a.y - b.y) } }
                if (near > 0.23) continue
                assertTrue("${s.name}: $i and $j are $near m apart", (i in up) != (j in up))
                val turn = abs(t.pose(i, 0.5, 0f).heading - t.pose(j, 0.5, 0f).heading) % PI
                assertEquals("${s.name}: $i and $j", PI / 2, turn, 0.01)
                bridges++
            }
            assertTrue("${s.name}: $bridges", if (s.raised.isEmpty()) bridges == 0 else bridges >= s.raised.size)
            // The ramps next to a raised piece may not lie under the other road.
            val low = (0 until t.size).filter { i -> i !in up && up.any { u -> dots[u].minOf { a -> dots[i].minOf { b -> hypot(a.x - b.x, a.y - b.y) } } < 0.1 && abs(i - u) > 1 && abs(i - u) < t.size - 1 } }
            val ramps = up.flatMap { listOf((it + 1) % t.size, (it - 1 + t.size) % t.size) }.toSet() - up
            assertTrue("${s.name}: $low under, $ramps ramps", low.none { it in ramps })
        }
    }

    @Test fun everyShapeIsLearnedFromAScan() {
        for (s in mine) for (seed in 1..4) {
            val rig = Rig(s.track(), SimFaults(missedCodes = 0.15, stripCodeVaries = true), seed)
            assertTrue("${s.name} seed $seed", rig.scan())
            assertTrue("${s.name} seed $seed: ${rig.view.track!!.shape}", Track.sameShape(s.shape, rig.view.track!!.shape))
            assertNull(s.name, rig.view.layout)
        }
    }

    @Test fun everyShapeCanBeRaced() {
        for (s in mine) {
            val rig = Rig(s.track(), SimFaults(missedCodes = 0.1), 3).also { assertTrue(it.scan()) }
            val v = rig.play(Setup(Mode.RACE, 3, 1), 180_000)
            assertEquals(s.name, Phase.FINISHED, v.phase)
            assertEquals(s.name, 3, v.cars.maxOf { it.laps })
        }
    }
}

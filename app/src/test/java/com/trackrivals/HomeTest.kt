package com.trackrivals

import com.trackrivals.game.Engine
import com.trackrivals.game.Kind
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Setup
import com.trackrivals.link.SimCar
import com.trackrivals.link.SimFaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** When a race is over the cars drive back and line up behind the starting line. */
class HomeTest {
    private fun rig(shape: String = "SLLSLL", cars: List<Int> = listOf(18, 19), faults: SimFaults = SimFaults(), seed: Int = 3) =
        Rig(SimCar.trackFor(shape, strip = true), faults, seed, cars).also { assertTrue(it.scan()) }

    private fun Rig.finish(mode: Mode = Mode.RACE, target: Int = 2, speed: Double = 0.7): Rig {
        play(Setup(mode, target, 1), 400_000, speed)
        assertEquals(Phase.FINISHED, engine.currentPhase); assertTrue("they set off", view.homing)
        return this
    }

    /** How far a car really is behind the line. */
    private fun Rig.behind(c: SimCar): Double {
        val line = track.pieces.indexOfFirst { it.kind == Kind.FINISH }
        return track.ahead(track.distance(c.piece, 0.0) + c.along, track.distance(line, 0.0))
    }

    /** @param side how far apart from side to side is far enough. Neighbouring lanes are 45 mm apart. */
    private fun Rig.apart(a: SimCar, b: SimCar, side: Int = 60, length: Double = 0.085): Boolean {
        val d = track.ahead(behind(a), behind(b)).let { minOf(it, track.length - it) }
        return d > length || abs(a.offsetMm - b.offsetMm) > side
    }

    @Test fun twoCarsLineUpSideBySideOnEveryTrack() {
        for ((n, l) in SPEC.layouts.withIndex()) for (mode in listOf(Mode.RACE, Mode.BATTLE)) {
            val r = rig(l.shape, seed = 3 + n).finish(mode, if (mode == Mode.BATTLE) 1 else 2)
            assertTrue("${l.id} $mode", r.run(90_000, { !r.view.homing }))
            r.run(1_000)
            for (c in r.sims) { assertTrue("${l.id} $mode ${c.id} is ${r.behind(c)} m behind the line", r.behind(c) in 0.01..0.17); assertEquals(0.0, c.speedMm, 0.0); assertEquals("facing the right way", 1, c.dir) }
            assertTrue("${l.id} $mode side by side", abs(r.sims[0].offsetMm - r.sims[1].offsetMm) > 60)
        }
    }

    @Test fun fourCarsStandInRowsAndNeverTouchOnTheWay() {
        var wide = 0; var all = 0
        for (seed in 1..40) {
            val r = rig("SSLLSSLL", listOf(18, 19, 8, 9), seed = seed).finish()
            // How they came to a stop after the race is not up to this. From when each has left its neighbours, nobody runs into anybody.
            val free = HashSet<Pair<Int, Int>>(); r.run(Engine.HOME_PAUSE_MS)
            assertTrue(r.run(90_000, { !r.view.homing }) {
                for (a in 0..3) for (b in 0 until a) if (r.apart(r.sims[a], r.sims[b], 40, 0.075)) free += a to b else assertFalse("seed $seed: cars $a and $b touch at ${r.behind(r.sims[a])} and ${r.behind(r.sims[b])}", a to b in free)
            })
            r.run(1_000)
            val back = r.sims.map { r.behind(it) }.sorted()
            assertTrue("seed $seed: $back", back.all { it in 0.0..1.1 })
            for (a in 0..3) for (b in 0 until a) { assertTrue("seed $seed: $a and $b stand apart: $back", r.apart(r.sims[a], r.sims[b], 40)); all++; if (r.apart(r.sims[a], r.sims[b])) wide++ }
        }
        println("home, four cars: $wide of $all pairs with a lane between them"); assertTrue("$wide of $all", wide >= all * 0.95)
    }

    @Test fun theyDriveSlowlyAndTheResultStays() {
        val r = rig(cars = listOf(18, 19, 8)).finish()
        val before = r.view.cars.associate { it.id to listOf(it.place, it.laps, it.knockouts, it.finishedMs) }; val won = r.view.result; val t = r.now
        val hits = r.log.count { "event=strip" in it }
        assertTrue(r.run(90_000, { !r.view.homing }) { assertEquals(before, r.view.cars.associate { it.id to listOf(it.place, it.laps, it.knockouts, it.finishedMs) }) })
        assertTrue(r.speeds.values.all { v -> v.filter { it.first > t }.all { it.second <= Engine.HOME_MM } })
        assertTrue(won === r.view.result); assertEquals("the strip does nothing now", hits, r.log.count { "event=strip" in it })
    }

    @Test fun closingTheResultDoesNotStrandThem() {
        val r = rig().finish(); r.run(3_000); r.engine.dismiss()
        r.engine.setRoster(emptyList())                                   // the garage changes: that waits until they are home
        assertTrue(r.run(90_000, { !r.view.homing })); assertTrue(r.sims.all { r.behind(it) < 0.17 })
        assertTrue(r.view.cars.isEmpty())
    }

    @Test fun theyStopWhenAskedAndForAnythingNew() {
        val stops = listOf<Pair<String, (Rig) -> Unit>>("stop" to { it.engine.stop(it.now) }, "button" to { it.engine.stopHoming(it.now) })
        for ((what, stop) in stops) { val r = rig().finish(); r.run(3_000); stop(r); assertFalse(r.view.homing); r.run(1_500); assertTrue(what, r.sims.all { it.speedMm == 0.0 }) }
        val r = rig().finish(); r.run(3_000)
        r.engine.start(Setup(Mode.RACE, 2, 1), r.now); assertFalse(r.view.homing); r.run(2_500)
        assertTrue("they wait for the countdown", r.sims.all { it.speedMm == 0.0 }); assertEquals(Phase.COUNTDOWN, r.engine.currentPhase)
        val q = rig().finish(); q.run(3_000); assertTrue("a scan works straight away", q.scan())
    }

    @Test fun aCarThatWasPickedUpStaysPutAndTheOtherGoesHome() {
        val r = rig().finish(); r.run(3_000)
        r.engine.onDelocalized("c1", r.now)
        // In a hand it reads nothing more.
        val held = r.sims[1]; held.disconnect(); r.engine.onLink("c1", false, r.now); r.run(200); held.connect()
        assertTrue(r.run(90_000, { !r.view.homing })); r.run(2_000)
        assertEquals(0.0, held.speedMm, 0.0); assertTrue(r.behind(r.sims[0]) < 0.17)
    }

    @Test fun aCarThatTurnedRoundComesHomeTheRightWay() {
        val r = rig(); r.begin(Setup(Mode.RACE, 2, 1))
        r.run(120_000, { r.engine.currentPhase == Phase.FINISHED }) { t -> r.engine.setThrottle(if (t % 9_000 < 4_000) 0.4 else 0.8) }
        assertEquals(Phase.FINISHED, r.engine.currentPhase)
        assertTrue(r.run(90_000, { !r.view.homing })); assertTrue(r.sims.all { it.dir == 1 })
    }

    @Test fun badReadingsEndWithEveryCarStanding() {
        var near = 0; var all = 0
        for (seed in 1..12) {
            val r = rig(seed = seed); r.sims.forEach { it.faults = SimFaults(missedCodes = 0.3, garbage = 0.1, wrongCode = 0.05, missedBars = 0.05, confusedByStrip = true, stripCodeVaries = true) }
            r.play(Setup(Mode.RACE, 2, 1), 400_000, 0.7)
            assertTrue(r.run(60_000, { !r.view.homing })); r.run(1_500)
            assertTrue(r.sims.all { it.speedMm == 0.0 })
            r.sims.forEach { all++; if (r.behind(it).let { d -> d < 0.6 || d > r.track.length - 0.3 }) near++ }
        }
        println("home with bad readings: $near of $all near the line"); assertTrue("$near of $all", near >= all * 3 / 4)
    }
}

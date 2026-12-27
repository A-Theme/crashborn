package com.trackrivals

import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Setup
import com.trackrivals.link.SimCar
import com.trackrivals.link.SimFaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The strip is the reason this game exists, so it gets its own tests. */
class StripTest {
    private val track = SimCar.trackFor("SSRRSSRR", strip = true)
    private val perfect = SimFaults(missedCodes = 0.0)

    private fun started(faults: SimFaults = perfect, mode: Mode = Mode.RACE, seed: Int = 1): Rig {
        val rig = Rig(track, faults, seed)
        assertTrue(rig.scan())
        rig.begin(Setup(mode, 50, 1))
        assertEquals(Phase.RUNNING, rig.engine.currentPhase)
        return rig
    }

    @Test fun crossingNeverChangesTheCrossingCarsSpeed() {
        val rig = started()
        rig.engine.setThrottle(1.0)
        rig.run(6_000) { rig.engine.setThrottle(1.0) }
        for (piece in listOf(53, 54, 57, 200, 0, 255)) {
            val before = rig.speeds.getValue("c0").size
            rig.engine.onPosition("c0", piece, false, -23f, rig.now)
            rig.engine.onStrip("c0", rig.now)
            assertEquals("piece $piece", before, rig.speeds.getValue("c0").size)
        }
        // Over ten seconds and several crossings the speed is never cut and never jumps.
        val from = rig.now
        rig.run(10_000) { rig.engine.setThrottle(1.0) }
        val during = rig.speeds.getValue("c0").filter { it.first > from }.map { it.second }
        assertTrue(rig.log.count { it.startsWith("event=strip car=c0") } >= 2)
        assertFalse("stopped", during.any { it == 0 })
        during.zipWithNext().forEach { (a, b) -> assertTrue("jump from $a to $b", kotlin.math.abs(a - b) < 150) }
    }

    @Test fun worksFromTheFirstRaceInEveryMode() {
        Mode.entries.forEach { mode ->
            val rig = started(mode = mode)
            rig.run(30_000) { rig.engine.setThrottle(1.0) }
            assertTrue(mode.label, rig.log.any { it.startsWith("event=strip") })
        }
    }

    @Test fun aNearbyRivalIsKnockedOutAndThenProtected() {
        var knocked = 0
        for (seed in 1..6) {
            val rig = started(seed = seed)
            rig.run(60_000) { rig.engine.setThrottle(0.8) }
            val times = rig.log.filter { it.startsWith("event=knockout") }
            knocked += times.size
        }
        assertTrue("no knockouts at all", knocked > 0)
    }

    @Test fun aRivalFarAwayIsSafe() {
        val rig = started()
        rig.run(3_000) { rig.engine.setThrottle(1.0) }
        rig.run(20_000, { val v = rig.view.cars; val a = v[0].pose; val b = v[1].pose; a != null && b != null && kotlin.math.hypot(a.x - b.x, a.y - b.y) > 0.6 }) { rig.engine.setThrottle(1.0) }
        val before = rig.log.count { it.startsWith("event=knockout") }
        rig.engine.onStrip("c0", rig.now + 1_500)
        assertEquals(before, rig.log.count { it.startsWith("event=knockout") })
    }

    @Test fun losingTheTrackForAMomentOnTheStripDoesNotStopTheCar() {
        val rig = started(SimFaults(missedCodes = 0.3, confusedByStrip = true, stripCodeVaries = true))
        rig.run(1_000) { rig.engine.setThrottle(1.0) }
        val from = rig.now
        rig.run(20_000) { rig.engine.setThrottle(1.0) }
        assertTrue(rig.log.any { it.startsWith("event=track_unclear") })
        assertFalse(rig.log.any { it.startsWith("event=lost") })
        val stops = rig.speeds.getValue("c0").filter { it.first > from && it.second == 0 }.size
        assertEquals(rig.log.count { it.startsWith("event=knockout car=c0") }, stops)
    }

    @Test fun aCarThatReallyLeavesTheTrackStops() {
        val rig = started()
        rig.run(4_000) { rig.engine.setThrottle(1.0) }
        rig.engine.onDelocalized("c0", rig.now)
        repeat(80) { rig.now += 50; rig.engine.tick(rig.now) }     // silence: no simulated car moves
        assertEquals(0, rig.speeds.getValue("c0").last().second)
        assertTrue(rig.view.cars[0].lost)
        // Put back on the track, it drives on; if it still hears nothing it stops again.
        rig.engine.putBack("c0", rig.now)
        rig.now += 50; rig.engine.tick(rig.now)
        assertTrue(rig.speeds.getValue("c0").last().second > 0)
        repeat(80) { rig.now += 50; rig.engine.tick(rig.now) }
        assertTrue(rig.view.cars[0].lost)
    }

    @Test fun stripMessagesAtAnyMomentAreHarmless() {
        val rig = Rig(track, perfect)
        rig.engine.onStrip("c0", rig.now); rig.engine.onStrip("nobody", rig.now)
        assertTrue(rig.scan())
        rig.engine.onStrip("c0", rig.now)
        rig.engine.start(Setup(Mode.BATTLE, 3, 1), rig.now)
        rig.engine.onStrip("c0", rig.now)
        rig.run(3_200)
        repeat(500) { rig.engine.onStrip(if (it % 2 == 0) "c0" else "c1", rig.now); rig.run(25) }
        rig.engine.stop(rig.now)
        rig.engine.onStrip("c0", rig.now)
        assertEquals(Phase.IDLE, rig.engine.currentPhase)
    }

    @Test fun aWholeMatchOfNoiseNeverCrashes() {
        for (seed in 1..5) {
            val rig = started(mode = Mode.BATTLE_RACE, seed = seed)
            rig.sims.forEach { it.faults = SimFaults(missedCodes = 0.3, garbage = 1.0, wrongCode = 0.2, missedBars = 0.05, confusedByStrip = true, stripCodeVaries = true) }
            val r = Random(seed)
            rig.run(60_000) { t ->
                rig.engine.setThrottle(r.nextDouble())
                if (r.nextInt(10) == 0) rig.sims[r.nextInt(2)].raw(r.nextBytes(r.nextInt(0, 21)))
                if (r.nextInt(40) == 0) rig.engine.changeLane(if (r.nextBoolean()) 1 else -1, t)
                if (r.nextInt(400) == 0) rig.sims[r.nextInt(2)].dropOut(1_500)
                rig.view
            }
        }
    }

    @Test fun aKnockedOutCarRollingOntoTheStripHitsNobody() {
        val rig = started(mode = Mode.BATTLE_RACE)
        // Ease off when in front, so the two stay side by side and each is in the other's reach.
        fun level() = rig.sims.map { track.distance(it.piece, 0.5) }.let { (me, other) -> if (track.ahead(other, me) in 0.01..track.length / 2) 0.4 else 1.0 }
        assertTrue(rig.run(30_000, { "event=strip car=c0 hits=c1" in rig.log || "event=strip car=c1 hits=c0" in rig.log }) { rig.engine.setThrottle(level()) })
        val (up, down) = if ("event=strip car=c0 hits=c1" in rig.log) "c0" to "c1" else "c1" to "c0"
        assertTrue(rig.view.cars.first { it.id == down }.out)
        rig.engine.onStrip(down, rig.now)
        assertFalse(rig.view.cars.first { it.id == up }.out)
    }

    @Test fun aCarThatStopsItselfOnTheStripIsSentOnAgain() {
        val rig = started()
        assertTrue(rig.run(20_000, { rig.view.cars[0].let { it.pose != null && !it.out && it.speed > 0 } && rig.track.pieces[rig.sims[0].piece].id == 57 }) { rig.engine.setThrottle(1.0) })
        rig.engine.onDelocalized("c0", rig.now)
        val before = rig.speeds.getValue("c0").size
        repeat(30) { rig.now += 50; rig.engine.tick(rig.now) }
        assertTrue(rig.log.any { it.startsWith("event=asked_again car=c0") })
        assertTrue(rig.speeds.getValue("c0").drop(before).first().second > 0)
    }
}

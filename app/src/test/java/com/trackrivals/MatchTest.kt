package com.trackrivals

import com.trackrivals.game.Campaign
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Progress
import com.trackrivals.game.Setup
import com.trackrivals.link.LinkState
import com.trackrivals.link.SimCar
import com.trackrivals.link.SimFaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchTest {
    private fun rig(shape: String = "SSRRSSRR", seed: Int = 1, models: List<Int> = listOf(18, 19), faults: SimFaults = SimFaults(missedCodes = 0.15)) =
        Rig(SimCar.trackFor(shape, strip = true), faults, seed, models).also { assertTrue(it.scan()) }

    @Test fun aRaceCountsLapsLikeTheCarsDo() {
        val r = rig()
        val v = r.play(Setup(Mode.RACE, 8, 1), 180_000)
        assertEquals(Phase.FINISHED, v.phase)
        assertEquals(8, v.cars.maxOf { it.laps })
        val lap = v.cars.mapNotNull { it.bestLapMs }.min()
        assertTrue("best lap $lap ms for ${v.track!!.length} m", lap > v.track!!.length / 2.2 * 1000)
    }

    /** Who is in front decides who is held back a little, so it has to be right on every shape of track. */
    @Test fun theGameKnowsWhoIsInFront() {
        for (l in SPEC.layouts.filter { it.shape != null }) for (seed in 1..2) {
            val r = Rig(SimCar.trackFor(l.shape!!, strip = seed == 1), SimFaults(missedCodes = 0.15), seed)
            assertTrue(r.scan())
            r.begin(Setup(Mode.RACE, 60, 1))
            var right = 0; var seen = 0
            r.run(60_000) { t ->
                r.engine.setThrottle(0.9)
                val a = r.engine.coveredBy("c0", t) ?: return@run
                val b = r.engine.coveredBy("c1", t) ?: return@run
                fun at(i: Int) = r.track.distance(r.sims[i].piece, 0.5)
                val real = r.track.ahead(at(1), at(0)).let { if (it > r.track.length / 2) it - r.track.length else it }
                val said = (a - b).let { d -> d - Math.round((d - real) / r.track.length) * r.track.length }
                seen++
                if (kotlin.math.abs(said - real) < 0.6) right++
                // Both start on the line, so neither can be a whole round ahead in the first seconds. A strip hit can cost half of the shortest track.
                if (seen < 80) assertTrue("${l.id} apart ${a - b}", kotlin.math.abs(a - b) < r.track.length * 0.8)
            }
            assertTrue("${l.id}: right $right of $seen", right > seen * 0.93)
        }
    }

    @Test fun everyModeCanBeWonAndLost() {
        for (mode in Mode.entries - Mode.DERBY) {                                        // a derby is driven differently: DerbyTest
            val target = if (mode == Mode.BATTLE) 5 else 10
            val wins = (1..4).count { rig(seed = it).play(Setup(mode, target, 1), 400_000).result?.won == true }
            assertTrue("$mode keen player won only $wins of 4", wins >= 2)
            // The easy rival drives at 0.8 m/s, as in the old game. Someone slower than that must not win.
            val idle = (1..3).count { rig(seed = it).play(Setup(mode, target, 1), 400_000, throttle = 0.15, keen = false).result?.won == true }
            assertTrue("$mode slow player won $idle of 3", idle <= 1)
        }
    }

    @Test fun aGoalPaysOnlyOnceAndOnlyForAWin() {
        val m = SPEC.matches.first()
        val won = com.trackrivals.game.Result(true, Campaign.setup(m, 1.0), 60_000, SPEC.layouts.first(), SPEC.car(18), listOf(SPEC.car(19)), emptySet())
        val first = Campaign.earned(m, won, Progress())
        assertEquals(3, first.size)                                                 // right track, under time and a win, all at once
        assertTrue(Campaign.earned(m, won, Campaign.add(Progress(), first)).isEmpty())
        val lost = com.trackrivals.game.Result(false, won.setup, 60_000, won.layout, won.myCar, won.rivalCars, emptySet())
        assertTrue(Campaign.earned(m, lost, Progress()).isEmpty())
    }

    @Test fun aCarThatDropsOutComesBackAndKeepsItsLaps() {
        val r = rig()
        r.begin(Setup(Mode.RACE, 30, 1))
        r.run(15_000) { r.engine.setThrottle(1.0) }
        val laps = r.view.cars[0].laps
        assertTrue(laps >= 2)
        r.sims[0].dropOut(3_000)
        assertTrue(r.view.cars[0].linkDown)
        r.run(4_000)
        assertEquals(LinkState.READY, r.sims[0].state)
        r.run(10_000) { r.engine.setThrottle(1.0) }
        val c = r.view.cars[0]
        assertTrue("laps $laps then ${c.laps}", !c.linkDown && c.laps in (laps + 1)..(laps + 6))
        assertTrue(r.sims[0].speedMm > 300)
    }

    /** People put their thumb on the slider during the countdown. The car must wait for GO, and then drive without a second touch. */
    @Test fun aThumbOnTheSliderBeforeGoCounts() {
        val r = rig()
        r.sims.forEach { it.putDown(0) }
        r.engine.start(Setup(Mode.RACE, 30, 1), r.now)                                // not r.begin: that runs until after GO
        assertEquals(Phase.COUNTDOWN, r.view.phase)
        r.engine.setThrottle(0.8)
        r.run(2_000)
        assertEquals(Phase.COUNTDOWN, r.view.phase)
        assertEquals(0.0, r.sims[0].speedMm, 0.0)
        r.run(6_000)
        assertEquals(Phase.RUNNING, r.view.phase)
        assertTrue("speed ${r.sims[0].speedMm}", r.sims[0].speedMm > 300)
    }

    @Test fun raceHasNoWeapons() {
        val r = rig()
        r.begin(Setup(Mode.RACE, 30, 1))
        r.run(10_000) { r.engine.setThrottle(1.0); r.engine.press(0, r.now) }
        assertTrue(r.log.none { it.startsWith("event=knockout") && "Shock Strip" !in it })
        assertTrue(r.view.cars[0].let { it.out || it.energy == 1f })
        assertTrue(r.view.cars[0].items.none { it.ready })
    }

    @Test fun weakBatteriesGetGentleAcceleration() {
        val r = rig()
        r.engine.onBattery("c0", 3500); r.engine.onBattery("c1", 4000)
        r.begin(Setup(Mode.RACE, 30, 1))
        r.run(2_000) { r.engine.setThrottle(1.0) }
        fun accel(i: Int) = r.sims[i].received.last { it[1].toInt() == 0x24 && (it[2].toInt() or it[3].toInt()) != 0 }.let { (it[4].toInt() and 0xff) or (it[5].toInt() shl 8) }
        assertEquals(1200, accel(0)); assertEquals(4000, accel(1))
    }

    @Test fun unknownCarCanRace() {
        val r = rig(models = listOf(77, 250))
        assertEquals("car_unknown", r.view.cars[0].model.id)
        assertEquals(Phase.FINISHED, r.play(Setup(Mode.BATTLE_RACE, 5, 2), 180_000).phase)
    }

    @Test fun nothingBreaksWithoutCarsOrTrack() {
        val e = com.trackrivals.game.Engine(object : com.trackrivals.game.CarBus {
            override fun speed(car: String, mm: Int, accel: Int) = Unit
            override fun lane(car: String, offsetMm: Float) = Unit
            override fun calibrate(car: String) = Unit
            override fun lights(car: String, fx: com.trackrivals.game.LightFx, rgb: Int) = Unit
            override fun log(line: String) = Unit
        }, SPEC)
        e.startScan(1); assertNotNull(e.view(1).message)
        e.start(Setup(Mode.RACE, 3, 1), 2); assertNotNull(e.view(2).message)
        e.stop(3); e.dismiss(); e.press(0, 4); e.release(9, 4); e.changeLane(1, 5); e.setThrottle(1.0); e.tick(6)
        e.onTransition("x", 1, 1, 7); e.onPosition("x", 1, false, 0f, 8); e.onLink("x", false, 9); e.onDelocalized("x", 10)
    }
}

class EveryCarTest {
    @Test fun everyModelOnSaleCanFinishAMatch() {
        SPEC.cars.values.forEach { c ->
            val r = Rig(SimCar.trackFor("SSRRSSRR", strip = true), SimFaults(), c.byte!!, listOf(c.byte!!, 19)) { SPEC.rivalKit("loadout_battle_aggressive_t2", it, 3) }
            assertTrue(c.id, r.scan())
            assertEquals(c.id, Phase.FINISHED, r.play(Setup(Mode.BATTLE_RACE, 3, 2), 120_000).phase)
        }
    }
}

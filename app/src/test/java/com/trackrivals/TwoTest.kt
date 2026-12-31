package com.trackrivals

import com.trackrivals.game.BatteryView
import com.trackrivals.game.Cue
import com.trackrivals.game.DerbyRule
import com.trackrivals.game.Duel
import com.trackrivals.game.Engine
import com.trackrivals.game.GarageCar
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Quick
import com.trackrivals.game.Role
import com.trackrivals.game.Score
import com.trackrivals.game.Setup
import com.trackrivals.game.seated
import com.trackrivals.link.LinkState
import com.trackrivals.link.SimCar
import com.trackrivals.link.SimFaults
import com.trackrivals.pad.Device
import com.trackrivals.pad.Drivers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Two people race each other on one phone. */
class TwoTest {
    private fun rig(cars: List<Int> = listOf(18, 19), seed: Int = 3, faults: SimFaults = SimFaults()) = Rig(SimCar.trackFor("SSRRSSRR", strip = true), faults, seed, cars, friend = true).also { assertTrue(it.scan()) }
    private fun Rig.race(s: Setup, one: Double, two: Double, limitMs: Long = 400_000, each: (Long) -> Unit = {}): Rig {
        begin(s)
        run(limitMs, { engine.currentPhase == Phase.FINISHED }) { t -> engine.setThrottle(one); engine.setThrottle(two, Role.FRIEND); each(t) }
        assertEquals(Phase.FINISHED, engine.currentPhase)
        return this
    }
    private fun Rig.turns(i: Int) = sims[i].received.count { it[1].toInt() == 0x32 }

    @Test fun everybodyDrivesTheirOwnCarAndNobodyDrivesARival() {
        val r = rig(listOf(18, 19, 8)); r.begin(Setup(Mode.RACE, 9, 1))
        r.engine.setThrottle(1.0, Role.RIVAL); r.engine.setThrottle(0.0); r.engine.setThrottle(0.8, Role.FRIEND); r.run(2_500)
        assertEquals("nobody touched the first one", 0.0, r.sims[0].speedMm, 0.0); assertTrue(r.sims[1].speedMm > 300)
        val lanes = r.view.cars.map { it.lane }
        r.engine.changeLane(1, r.now, Role.RIVAL); r.engine.changeLane(if (lanes[1] == 0) 1 else -1, r.now, Role.FRIEND)
        assertEquals(lanes[0], r.view.cars[0].lane); assertTrue(lanes[1] != r.view.cars[1].lane)
        r.engine.setThrottle(1.0); r.engine.setThrottle(0.0, Role.FRIEND); r.run(2_500)
        assertTrue(r.sims[0].speedMm > 300); assertEquals(0.0, r.sims[1].speedMm, 0.0)
    }

    @Test fun eachFiresTheirOwnWeapons() {
        val r = rig(); r.begin(Setup(Mode.BATTLE, 5, 1)); r.run(3_000) { r.engine.setThrottle(0.6); r.engine.setThrottle(0.6, Role.FRIEND) }
        r.run(10_000, { !r.view.cars[1].out }); r.cues.clear()
        val slot = r.view.cars[1].items.indexOfFirst { it.item.attack }
        r.engine.press(slot, r.now, Role.FRIEND); r.run(100); r.engine.release(slot, r.now, Role.FRIEND)
        val heard = r.cues.filter { it.first in setOf(Cue.SHOT, Cue.HOLD, Cue.CHARGE) }.map { it.second }
        assertEquals("$heard", setOf("c1"), heard.toSet())
        r.engine.press(slot, r.now, Role.RIVAL); assertEquals(heard.size, r.cues.count { it.first in setOf(Cue.SHOT, Cue.HOLD, Cue.CHARGE) })
    }

    @Test fun whoeverIsFasterWins() {
        for (mode in listOf(Mode.RACE, Mode.BATTLE_RACE)) for ((one, two) in listOf(1.0 to 0.35, 0.35 to 1.0)) {
            val r = rig().race(Setup(mode, 3, 1), one, two)
            val first = if (one > two) Role.HUMAN else Role.FRIEND
            assertEquals(first, r.view.result!!.duel!!.winner); assertEquals(first, r.view.result!!.duel!!.better)
            assertEquals(one > two, r.view.result!!.won)
            assertEquals("somebody at the phone won", 1, r.cues.count { it.first == Cue.WON }); assertTrue(r.view.homing)
        }
    }

    @Test fun oneOfThemIsBetterAlsoIfARivalWins() {
        val r = rig(listOf(18, 19, 8, 9)).race(Setup(Mode.RACE, 3, 3, 1.0, Setup.QUICK.getValue(3)), 0.05, 0.2)
        val d = r.view.result!!.duel!!
        assertEquals(Role.RIVAL, d.winner); assertEquals(Role.FRIEND, d.better); assertFalse(r.view.result!!.won); assertEquals(1, r.cues.count { it.first == Cue.LOST })
    }

    @Test fun aRaceOfYourOwnHasNoDuel() = assertNull(Rig(SimCar.trackFor("SSRRSSRR", strip = true), seed = 3).also { it.scan(); it.play(Setup(Mode.RACE, 2, 1), 300_000) }.view.result!!.duel)

    @Test fun aDerbyEndsWithTheLastCarOrWhenBothPeopleAreOut() {
        val two = rig(faults = SimFaults(missedCodes = 0.0)); two.solid = true
        two.race(Setup(Mode.DERBY, 1, 1, 1.0), 1.0, 0.4, 600_000)
        assertEquals(1, two.view.cars.count { it.wreckedMs == null })
        val four = rig(listOf(18, 19, 8, 9)); four.solid = true
        four.race(Setup(Mode.DERBY, 3, 3, 1.0, Setup.QUICK.getValue(3)), 0.3, 0.3, 900_000) {
            val cars = four.view.cars; val out = cars.filter { it.role.person && it.wreckedMs != null }
            // While one of the two is still in it, the other one's wreck ends nothing.
            if (out.size == 1 && cars.count { it.wreckedMs == null } > 1) assertEquals(Phase.RUNNING, four.engine.currentPhase)
        }
        assertNotNull(four.view.result!!.duel)
    }

    // ---- who sits where ----

    private fun car(id: String, role: Role, link: LinkState = LinkState.READY, silent: Boolean = false, tired: Boolean = false) =
        SPEC.car(18).let { GarageCar(id, id, it, true, 0, role, link, BatteryView(), false, SPEC.startKit(it), silent = silent, tired = tired) }
    private fun List<GarageCar>.roles() = associate { it.id to it.role }

    @Test fun theSecondPersonGetsACar() {
        val cars = listOf(car("a", Role.HUMAN), car("b", Role.RIVAL), car("c", Role.RIVAL), car("d", Role.OFF))
        assertEquals("one player changes nothing", cars, cars.seated(Quick()))
        assertEquals(mapOf("a" to Role.HUMAN, "b" to Role.FRIEND, "c" to Role.OFF, "d" to Role.OFF), cars.seated(Quick(two = true)).roles())
        assertEquals(mapOf("a" to Role.HUMAN, "b" to Role.FRIEND, "c" to Role.RIVAL, "d" to Role.OFF), cars.seated(Quick(two = true, rivals = true)).roles())
        assertEquals("what they drove last", Role.FRIEND, cars.seated(Quick(two = true, friend = "d")).roles()["d"])
        assertEquals("your own car stays yours", Role.HUMAN, cars.seated(Quick(two = true, friend = "a")).roles()["a"])
    }

    @Test fun aCarThatCannotDriveIsNotGivenToAnybody() {
        val cars = listOf(car("a", Role.HUMAN), car("b", Role.RIVAL, silent = true), car("c", Role.RIVAL, LinkState.OFF), car("d", Role.RIVAL, tired = true), car("e", Role.OFF))
        assertEquals("rather a fresh one", Role.FRIEND, cars.seated(Quick(two = true)).roles()["e"])
        assertEquals("one they had last does not help if it is gone", Role.FRIEND, cars.seated(Quick(two = true, friend = "c")).roles()["e"])
        val alone = listOf(car("a", Role.HUMAN), car("b", Role.RIVAL, LinkState.OFF)); assertEquals(alone, alone.seated(Quick(two = true)))
    }

    @Test fun thereIsRoomForTwoRivalsAtMost() {
        val cars = listOf(car("a", Role.HUMAN)) + ("bcdef".map { car("$it", Role.RIVAL) })
        assertEquals(2, cars.seated(Quick(two = true, rivals = true)).count { it.role == Role.RIVAL })
    }

    // ---- what is kept ----

    @Test fun whatYouChoseComesBack() {
        val q = Quick(Mode.DERBY, 15, 10, 3, 2, listOf("rival_4", "rival_9"), two = true, rivals = true, equal = true, friend = "bac3")
        assertEquals(q, Quick.load(q.save())); assertEquals(Quick(), Quick.load(Quick().save()))
        for (bad in listOf(null, "", "nonsense", "{}", "[]")) assertEquals(Quick(), Quick.load(bad))
        val odd = Quick.load("""{"mode":"CHESS","laps":-4,"tier":9,"lasts":0}"""); assertEquals(Mode.RACE, odd.mode); assertEquals(1, odd.laps); assertEquals(3, odd.tier); assertEquals(1, odd.lasts)
        assertEquals(listOf(15, 15, 10, 3), listOf(Mode.RACE, Mode.BATTLE_RACE, Mode.BATTLE, Mode.DERBY).map { q.copy(mode = it).target })
    }

    @Test fun theScoreCounts() {
        val s = Score().after(Duel(Role.HUMAN, Role.HUMAN)).after(Duel(Role.RIVAL, Role.FRIEND)).after(Duel(Role.FRIEND, Role.FRIEND)).after(Duel(Role.RIVAL, null))
        assertEquals(Score(1, 2), s); assertEquals(s, Score.load("$s"))
        for (bad in listOf(null, "", "3", "1,x", "-1,2", "1,2,3")) assertEquals(Score(), Score.load(bad))
    }

    // ---- who holds which controller ----

    private val pro = Device(5, "pro", "Nintendo Switch Pro Controller"); private val left = Device(6, "l", "Nintendo Switch Left Joy-Con"); private val right = Device(7, "r", "Nintendo Switch Right Joy-Con")

    @Test fun theFirstControllerGoesToTheSecondPlayer() {
        val d = Drivers(); d.list(listOf(pro)); assertEquals(1, d.of(5)); assertEquals("Pro Controller", d.hands.single().name)
        d.list(listOf(pro, left, right)); assertEquals(1, d.of(5)); assertEquals("both halves together", listOf(0, 0), listOf(d.of(6), d.of(7))); assertEquals(2, d.hands.size)
        assertEquals("an unknown one is the first player's", 0, d.of(99))
    }

    @Test fun aDropoutNeverSwapsTheDrivers() {
        val d = Drivers(); d.list(listOf(left, right, pro)); val was = d.hands.associate { it.name to it.player }
        d.list(listOf(pro)); d.list(emptyList()); d.list(listOf(pro.copy(id = 21))); d.list(listOf(right.copy(id = 22), pro.copy(id = 21), left.copy(id = 23)))
        assertEquals(was, d.hands.associate { it.name to it.player })
        // One half of a pair that is gone for a moment does not make it somebody else's.
        d.list(listOf(pro, left)); assertEquals(was["Joy-Cons"], d.of(6))
    }

    @Test fun controllersCanBeSwapped() {
        val d = Drivers(); d.list(listOf(pro, left, right)); d.swap(); assertEquals(0, d.of(5)); assertEquals(1, d.of(6)); assertEquals(1, d.of(7))
        d.list(listOf(left, right, pro)); assertEquals("it stays that way", 0, d.of(5))
        d.list(listOf(pro)); assertEquals(0, d.of(5)); d.tidy(); assertEquals("the last one left is for the second player", 1, d.of(5))
    }

    // ---- the cars afterwards ----

    @Test fun aStoppedRaceSendsTheCarsHome() {
        for (mode in Mode.entries) {
            val r = Rig(SimCar.trackFor("SSRRSSRR", strip = true), seed = 5).also { it.scan() }
            r.begin(Setup(mode, 9, 1)); r.run(9_000) { r.engine.setThrottle(0.8) }
            r.engine.stop(r.now, home = true)
            assertEquals(Phase.IDLE, r.engine.currentPhase); assertNull("nobody won", r.view.result); assertTrue("$mode", r.view.homing)
            assertTrue("$mode", r.run(120_000, { !r.view.homing })); r.run(1_000)
            val line = r.track.pieces.indexOfFirst { it.kind == com.trackrivals.game.Kind.FINISH }
            for (c in r.sims) { assertEquals(0.0, c.speedMm, 0.0); assertEquals(1, c.dir); assertTrue("$mode", r.track.ahead(r.track.distance(c.piece, 0.0) + c.along, r.track.distance(line, 0.0)) < 0.3) }
        }
    }

    @Test fun beforeTheStartAndWhenYouLeaveTheyStayWhereTheyAre() {
        val r = rig(); r.sims.forEach { it.putDown(0) }; r.engine.start(Setup(Mode.RACE, 3, 1), r.now); r.run(1_000); assertEquals(Phase.COUNTDOWN, r.engine.currentPhase)
        r.engine.stop(r.now, home = true); assertFalse(r.view.homing)
        r.begin(Setup(Mode.RACE, 9, 1)); r.run(5_000) { r.engine.setThrottle(1.0) }; r.engine.stop(r.now); assertFalse(r.view.homing); r.run(2_000); assertTrue(r.sims.all { it.speedMm == 0.0 })
    }

    // ---- turning round ----

    /** As it happened on the table: a car was told to turn, and 54 ms later a crash told it again. It turned once, the game counted two. */
    @Test fun aCarIsNeverToldToTurnTwiceInAMoment() {
        val told = ArrayList<Long>(); var closest = Long.MAX_VALUE; var all = 0
        for (seed in 1..12) {
            val r = Rig(SimCar.trackFor("SSRRSSRR", strip = true), SimFaults(missedCodes = 0.1), seed, listOf(18, 19, 8)).also { it.scan() }; r.solid = true
            val last = IntArray(3); val at = LongArray(3) { -100_000 }
            r.watch = { t -> for (i in 0..2) r.turns(i).let { n -> if (n > last[i]) { if (n - last[i] > 1) closest = 0; closest = minOf(closest, t - at[i]); at[i] = t; last[i] = n; all++; told.add(t) } } }
            r.derby(Setup(Mode.DERBY, 2, 3, 1.0, Setup.QUICK.getValue(3)))
            assertEquals("seed $seed", 0, r.log.count { "faces_the_other_way" in it })
        }
        println("derby: $all turns, the closest two of one car $closest ms apart"); assertTrue("$all", all > 20); assertTrue("$closest", closest >= 1_000)
    }

    @Test fun aShortTapOnFlipsideStillTurnsBack() {
        val m = SPEC.car(8); val flip = SPEC.items.values.first { it.car == m.itemSet && it.kind == "reverse" }
        val kit = com.trackrivals.game.Kit(listOf(SPEC.items.getValue(m.defaultWeapon)), listOf(flip), com.trackrivals.game.Stats(SPEC, emptyList()))
        val r = Rig(SimCar.trackFor("SSRRSLRRSR", strip = true), SimFaults(missedCodes = 0.0), 3, listOf(8, 19), kit).also { it.scan() }
        r.begin(Setup(Mode.BATTLE_RACE, 40, 1)); fun go(ms: Long) = r.run(ms) { r.engine.setThrottle(1.0) }
        val s = r.view.cars[0].items.indexOfFirst { it.item.kind == "reverse" }; go(8_000)
        r.engine.press(s, r.now); go(100); r.engine.release(s, r.now); assertEquals("not yet", -1, r.sims[0].dir); go(1_200)
        assertEquals("but soon", 1, r.sims[0].dir); assertFalse(r.view.cars[0].wrongWay); assertEquals(2, r.turns(0))
        // Pressed again before it turned back, it simply stays turned.
        go(6_000); r.engine.press(s, r.now); go(100); r.engine.release(s, r.now); go(200); r.engine.press(s, r.now); go(1_500); assertEquals(-1, r.sims[0].dir); assertEquals(3, r.turns(0))
        // A race that ends in between leaves no turn behind that comes out of nowhere.
        r.engine.release(s, r.now); go(5_000); r.engine.press(s, r.now); go(100); val n = r.turns(0); r.engine.stop(r.now); r.run(3_000); assertEquals(n, r.turns(0))
    }

    @Test fun theDerbyButtonWaitsForTheLastTurn() {
        val r = rig(); r.begin(Setup(Mode.DERBY, 2, 1)); r.run(3_000) { r.engine.setThrottle(0.8); r.engine.setThrottle(0.5, Role.FRIEND) }
        val i = r.view.cars[1].items.indexOfFirst { it.item.id == DerbyRule.TURN }
        r.engine.press(i, r.now, Role.FRIEND); r.run(900) { r.engine.press(i, r.now, Role.FRIEND) }; assertEquals(1, r.turns(1)); assertEquals(0, r.turns(0)); assertTrue(Engine.TURN_AGAIN_MS >= 900)
    }
}

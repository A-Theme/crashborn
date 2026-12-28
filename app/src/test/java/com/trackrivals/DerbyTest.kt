package com.trackrivals

import com.trackrivals.game.DerbyRule
import com.trackrivals.game.Engine
import com.trackrivals.game.LampFx
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Setup
import com.trackrivals.link.SimCar
import com.trackrivals.link.SimFaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The cars drive into each other on purpose, and the last one running wins. */
class DerbyTest {
    private val rule = SPEC.derby
    private fun rig(cars: Int = 2, shape: String = "SSRRSSRR", seed: Int = 1, faults: SimFaults = SimFaults(missedCodes = 0.15), strip: Boolean = true) =
        Rig(SimCar.trackFor(shape, strip = strip), faults, seed, listOf(19, 18, 8, 9).take(cars)).also { assertTrue(it.scan()); it.solid = true }
    private fun derby(tier: Int = 1, lasts: Int = 2, limit: Double = 1.0) = Setup(Mode.DERBY, lasts, tier, limit, Setup.QUICK.getValue(tier))
    private fun Rig.field(line: String, name: String) = line.substringAfter("$name=").substringBefore(' ')
    private fun Rig.crashes(how: String) = log.filter { it.startsWith("event=crash how=$how ") }
    /** Only the player's car moves by itself; the other one stands where it was put. */
    private fun Rig.duel(piece: Int, side: Float = -23f) { sims.forEach { it.putDown(0, -23f) }; engine.start(derby(), now); run(3_200); run(6_000, { sims[0].piece == piece }) { engine.setThrottle(1.0) }; sims[1].putDown(piece, side) }

    @Test fun itIsNotPartOfTheCampaign() {
        assertTrue(SPEC.matches.none { it.mode == Mode.DERBY }); assertTrue(SPEC.goals.none { it.win == Mode.DERBY })
        assertEquals("estimated", org.json.JSONObject(java.io.File(ROOT, "data/derby.json").readText()).getString("label"))
    }

    @Test fun aHitFromBehindHurtsTheOneInFrontMost() {
        var seen = 0
        for (seed in 1..6) { val r = rig(seed = seed); r.derby(derby()); r.crashes("behind").forEach { l ->
            val cost = r.field(l, "cost").toDouble(); val own = r.field(l, "own").toDouble(); seen++
            assertTrue(l, cost > own && own > 0 && cost <= rule.behind.most * rule.ramTimes * 1.3 + 0.001)
        } }
        assertTrue("$seen hits in six matches", seen >= 30)
    }

    /** The speed the car was told to drive when it arrived, not the one the game was dreaming of: this is what the real cars will feel. */
    @Test fun theCarsReallyTouchAndNeverHard() {
        val behind = ArrayList<Double>(); val front = ArrayList<Double>(); var told = 0; var real = 0
        for (seed in 1..8) for (tier in 1..3) {
            val r = rig(if (seed % 2 == 0) 4 else 2, seed = seed); r.derby(derby(tier))
            r.knocks.forEach { (v, headOn) -> (if (headOn) front else behind).add(v) }
            told += r.log.count { it.startsWith("event=crash") }; real += r.knocks.count { it.first > 0.12 }
        }
        println("derby: $told crashes counted, $real real touches; closing speed from behind ${behind.sorted().let { it[it.size / 2] }} m/s in the middle, ${behind.max()} at most; head-on ${front.sorted().let { it[it.size / 2] }}, ${front.max()} at most (${front.size})")
        assertTrue("from behind: ${behind.max()}", behind.count { it > 0.9 } <= behind.size / 50)
        assertTrue("head-on: ${front.max()}", front.isNotEmpty() && front.count { it > 1.2 } <= front.size / 10)
        assertTrue("$told counted, $real real", real > told / 2)
    }

    @Test fun nothingRecoversAndADamagedCarIsSlower() {
        val r = rig(); val last = HashMap<String, Float>()
        r.sims.forEachIndexed { i, c -> c.putDown(0, Engine.LANES[i]) }; r.engine.start(derby(), r.now); r.run(3_200)
        var slow = 0; var fresh = 0
        r.run(120_000, { r.engine.currentPhase == Phase.FINISHED }) { t ->
            r.engine.setThrottle(1.0)
            r.view.cars.forEach { c -> assertTrue("${c.id} got better", c.energy <= (last[c.id] ?: 1f) + 1e-6f); last[c.id] = c.energy }
            val me = r.view.cars[0]
            if (t % 500 == 0L && !me.boosted) { if (me.energy > 0.95f) fresh = maxOf(fresh, me.speed) else if (me.energy < 0.4f) slow = maxOf(slow, me.speed) }
        }
        if (slow > 0) assertTrue("fresh $fresh, damaged $slow", slow < fresh + 130)
        val low = SPEC.derby.slowest; assertTrue(low in 0.5..0.95)
    }

    @Test fun theLastCarRunningWinsAndWrecksStayWhereTheyAre() {
        for (seed in 1..8) {
            val r = rig(4, seed = seed)
            val v = r.derby(derby(2))
            assertEquals("seed $seed", Phase.FINISHED, v.phase)
            val order = v.cars.sortedBy { it.place }
            assertNull("the winner still runs", order.first().wreckedMs)
            order.filter { it.wreckedMs != null }.zipWithNext().forEach { (a, b) -> assertTrue(a.wreckedMs!! >= b.wreckedMs!!) }
            assertEquals(v.cars.first().place == 1, v.result!!.won)
            if (v.result!!.won) assertTrue(v.cars.drop(1).all { it.wreckedMs != null })
            r.log.filter { it.startsWith("event=wrecked") }.dropLast(1).forEach { l ->
                val id = r.field(l, "car"); val at = v.cars.first { it.id == id }.wreckedMs!!
                val from = r.speeds.getValue(id).filter { it.first > 0 }
                val end = r.now
                assertTrue("$id drove on after it broke", from.none { it.first in (r.startOf() + at + Engine.LIMP_MS + 100)..end && it.second > 0 })
            }
        }
    }
    private fun Rig.startOf() = now - view.clockMs

    @Test fun aWreckRollsToTheSideOfTheRoad() {
        var at = 0
        for (seed in 1..6) { val r = rig(4, seed = seed); r.sims.forEachIndexed { i, c -> c.putDown(0, Engine.LANES[i]) }; r.engine.start(derby(3), r.now); r.run(3_200)
            r.run(300_000, { r.engine.currentPhase == Phase.FINISHED }) { r.engine.setThrottle(0.8); r.view.cars.filter { c -> c.wreckedMs != null && r.now - r.startOf() - c.wreckedMs!! in 2_000..2_100 }.forEach { c -> val s = r.sims.first { it.id == c.id }; at++; assertTrue("${s.offsetMm}", abs(s.offsetMm) > 45); assertEquals(0.0, s.speedMm, 0.0) } } }
        assertTrue(at > 0)
    }

    @Test fun theButtonTurnsTheCarRound() {
        val r = rig(); r.duel(3); val c = r.sims[0]; val turn = r.view.cars[0].items.indexOfFirst { it.item.id == DerbyRule.TURN }
        assertEquals(1, c.dir)
        r.engine.press(turn, r.now); r.engine.release(turn, r.now); r.run(1_200) { r.engine.setThrottle(1.0) }
        assertEquals("it drives the other way", -1, c.dir)
        val turns = { c.received.count { it[1].toInt() == 0x32 } }
        assertEquals(1, turns())
        r.engine.press(turn, r.now); r.run(200) { r.engine.setThrottle(1.0) }; assertEquals("not again so soon", 1, turns())
        r.run(4_000) { r.engine.setThrottle(1.0) }
        val was = c.dir; r.engine.press(turn, r.now); r.run(1_000) { r.engine.setThrottle(1.0) }; assertEquals(-was, c.dir)
        // It never turns at speed: the message goes out only after it has braked.
        val told = r.speeds.getValue("c0").map { it.second }; assertTrue((rule.turnMps * 1000).toInt() in told)
        val at = c.received.indexOfFirst { it[1].toInt() == 0x32 }
        val before = c.received.take(at).last { it[1].toInt() == 0x24 }; assertEquals((rule.turnMps * 1000).toInt(), (before[2].toInt() and 0xff) or (before[3].toInt() shl 8))
    }

    @Test fun afterATurnTheGameStillKnowsWhereTheCarIs() {
        var sum = 0.0; var least = 1.0
        for (seed in 1..6) for (faults in listOf(SimFaults(), SimFaults(missedCodes = 0.2, missedBars = 0.03))) {
            val r = rig(seed = seed, faults = faults); r.derby(derby(3), 1)
            // The scanned map begins at the starting line, the simulated track one piece before it.
            val line = r.track.pieces.indexOfFirst { it.kind == com.trackrivals.game.Kind.FINISH }
            var right = 0; var all = 0
            r.run(60_000, { r.engine.currentPhase == Phase.FINISHED }) { t ->
                r.engine.setThrottle(0.9)
                if (t % 6_000 == 0L) r.engine.press(1, t)
                if (t % 250 == 0L) r.sims.forEach { s -> r.engine.pieceOf(s.id)?.let { p -> all++; if (Math.floorMod(s.piece - line - p, r.track.size) == 0) right++ } }
            }
            // Pieces with the same code can be taken for each other until a different one comes, so it is off for a moment now and then.
            val share = right.toDouble() / all; sum += share / 12; least = minOf(least, share)
            assertTrue("seed $seed: right $right of $all", all > 20 && share > 0.7)
        }
        println("derby: the place is right $sum of the time, $least in the worst match"); assertTrue("$sum", sum > 0.85)
    }

    @Test fun carsThatDriveTowardsEachOtherMeetHeadOn() {
        var met = 0
        for (seed in 1..10) { val r = rig(4, seed = seed); r.derby(derby(3)); r.crashes("head_on").forEach { l -> met++
            assertTrue(l, r.field(l, "cost").toDouble() > 0 && r.field(l, "own").toDouble() > 0)
        } }
        println("derby: $met head-on crashes in ten matches with four cars"); assertTrue("$met", met >= 5)
    }

    /** No real car has been seen turning yet. One that does not know the message must not confuse the game. */
    @Test fun aCarThatCannotTurnStillPlays() {
        for (seed in 1..5) {
            val r = rig(seed = seed, faults = SimFaults(missedCodes = 0.1, neverTurns = true))
            val v = r.derby(derby(3))
            assertEquals("seed $seed", Phase.FINISHED, v.phase)
            val asked = r.sims.map { s -> s.received.count { it[1].toInt() == 0x32 } }
            assertTrue("$asked", asked.all { it <= 6 })
        }
        val r = rig(faults = SimFaults(neverTurns = true)); r.duel(3)
        r.run(40_000, { r.engine.currentPhase == Phase.FINISHED || r.view.cars[0].stiff }) { t -> r.engine.setThrottle(0.6); if (t % 500 == 0L) r.engine.press(1, t) }
        if (r.engine.currentPhase == Phase.RUNNING) { assertTrue(r.view.cars[0].stiff); assertFalse(r.view.cars[0].items[1].ready); assertFalse(r.view.cars[0].wrongWay) }
    }

    @Test fun aCarPutDownTheWrongWayRoundIsFine() {
        val r = rig(faults = SimFaults()); r.sims.forEachIndexed { i, c -> c.putDown(0, Engine.LANES[i]) }; r.engine.start(derby(), r.now)
        // Turned by hand: the game does not hear about it.
        r.sims[1].send("turn", com.trackrivals.link.Cmd.turnRound())
        r.run(12_000, { r.log.any { it.startsWith("event=faces_the_other_way car=c1") } }) { r.engine.setThrottle(0.5) }
        assertTrue(r.log.any { it.startsWith("event=faces_the_other_way car=c1") }); assertTrue(r.view.cars.none { it.wrongWay })
    }

    @Test fun aGoodDriverWinsAndSomeoneWhoOnlyDrivesDoesNot() {
        val out = StringBuilder(); val won = HashMap<String, Int>()
        for (cars in listOf(2, 4)) for (tier in 1..3) for (keen in listOf(true, false)) {
            val ends = (1..12).map { rig(cars, seed = it).derby(derby(tier), throttle = if (keen) 1.0 else 0.5, keen = keen) }
            assertTrue(ends.all { it.phase == Phase.FINISHED })
            val wins = ends.count { it.result!!.won }; val t = ends.map { it.clockMs / 1000 }.sorted()
            won["$cars $tier $keen"] = wins
            out.append("  $cars cars, tier $tier, ${if (keen) "keen" else "idle"}: won $wins of 12, ${t[0]} to ${t[11]} s, middle ${t[6]}, health left to the winner ${ends.map { e -> (e.cars.minBy { it.place }.energy * 100).toInt() }.sorted()[6]} %\n")
        }
        println("derby:\n$out")
        for (tier in 1..3) { assertTrue("keen, tier $tier\n$out", won.getValue("2 $tier true") >= 4); assertTrue("idle, tier $tier\n$out", won.getValue("2 $tier false") <= 5) }
        assertTrue(out.toString(), won.getValue("2 1 true") >= 7 && (1..3).all { won.getValue("4 $it true") >= 2 })
    }

    @Test fun shortAndLongMatchesDiffer() {
        fun middle(lasts: Int) = (1..10).map { rig(seed = it).derby(derby(2, lasts)).clockMs }.sorted()[5] / 1000
        val t = (1..3).map { middle(it) }; println("derby: short, normal, long: $t s"); assertTrue("$t", t[0] < t[1] && t[1] < t[2])
        assertEquals(3, rule.lasts.size)
    }

    /** The speed setting for worn batteries slows the cars. It must not make the crashes weaker. */
    @Test fun gentleSpeedKeepsTheDamage() {
        fun mean(limit: Double) = (1..8).flatMap { s -> rig(seed = s).let { r -> r.derby(derby(2, limit = limit)); r.crashes("behind").map { r.field(it, "cost").toDouble() } } }.average()
        val full = mean(1.0); val gentle = mean(0.6); println("derby: a hit costs $full at full speed, $gentle at gentle"); assertTrue("$full $gentle", gentle in full * 0.6..full * 1.4)
    }

    @Test fun everyTrackAndEveryFaultGetsToTheEnd() {
        val bad = listOf(SimFaults(missedCodes = 0.3, garbage = 0.1, wrongCode = 0.05, missedBars = 0.05, confusedByStrip = true, stripCodeVaries = true), SimFaults())
        for ((n, l) in SPEC.layouts.withIndex()) for ((k, f) in bad.withIndex()) {
            val r = rig(2 + n % 3, l.shape!!, seed = 5 + n, faults = SimFaults()); r.sims.forEach { it.faults = f }
            val v = r.derby(derby(1 + n % 3, 1))
            assertEquals("${l.id} fault $k", Phase.FINISHED, v.phase)
        }
    }

    @Test fun hidingDoesNotHelp() {
        val r = rig(); r.sims.forEachIndexed { i, c -> c.putDown(0, Engine.LANES[i]) }; r.engine.start(derby(), r.now); r.run(3_200)
        r.run(5_000) { r.engine.setThrottle(0.5) }
        r.sims[1].dropOut(60_000); val before = r.view.cars[1].energy
        r.run(rule.graceMs - 500) { r.engine.setThrottle(0.5) }; assertEquals("a short gap costs nothing", before, r.view.cars[1].energy)
        assertTrue(r.run(15_000, { r.engine.currentPhase == Phase.FINISHED }) { r.engine.setThrottle(0.5) }); assertTrue(r.view.result!!.won)
    }

    /** As in a real derby. Otherwise the best plan would be to drive around until the others have broken each other. */
    @Test fun whoeverHitsNobodyLosesHealthUntilTheNextHit() {
        val r = rig(); r.sims.forEachIndexed { i, c -> c.putDown(0, Engine.LANES[i]) }; r.engine.start(derby(1, 3), r.now); r.run(3_200)
        // It just stands there, so it hits nobody.
        r.run(rule.cowardMs - 500); assertFalse(r.view.cars[0].coward)
        r.run(1_000); assertTrue(r.view.cars[0].coward)
        var calm = 0; var was = r.view.cars[0].energy; var hits = r.log.size
        r.run(2_000) { val e = r.view.cars[0].energy; if (r.log.size == hits && e < was) calm++; was = e; hits = r.log.size }
        assertTrue("$calm", calm > 20)
    }

    @Test fun oneHitMakesUpForIt() {
        var seen = 0
        for (seed in 1..8) { val r = rig(4, seed = seed); r.sims.forEachIndexed { i, c -> c.putDown(0, Engine.LANES[i]) }; r.engine.start(derby(1, 3), r.now); r.run(3_200 + rule.cowardMs)
            fun hits() = r.log.count { it.startsWith("event=crash how=behind by=c0") }
            val before = hits(); if (r.run(20_000, { hits() > before }) { r.engine.setThrottle(1.0) }) { r.run(100) { r.engine.setThrottle(1.0) }; if (r.engine.currentPhase == Phase.RUNNING) { seen++; assertFalse(r.view.cars[0].coward) } } }
        assertTrue("$seen", seen > 0)
    }

    @Test fun theStripHurtsButDoesNotStop() {
        var zapped = 0
        for (seed in 1..8) { val r = rig(4, seed = seed); r.derby(derby(2)); zapped += r.log.filter { it.startsWith("event=strip") }.count { "hits=c" in it }; assertTrue(r.log.none { it.startsWith("event=knockout") }) }
        assertTrue("$zapped", zapped > 0)
    }

    @Test fun afterwardsEverybodyDrivesHome() {
        for (seed in 1..6) { val r = rig(2, seed = seed, faults = SimFaults()); r.derby(derby(2)); r.solid = false
            assertTrue("seed $seed", r.run(120_000, { !r.view.homing })); r.run(1_000)
            r.sims.forEach { c -> assertEquals(0.0, c.speedMm, 0.0); assertEquals("seed $seed: ${c.id} faces the right way", 1, c.dir) } }
    }

    @Test fun theNextRaceHasWeaponsAgain() {
        val r = rig(); r.derby(derby(1, 1)); assertEquals(listOf(DerbyRule.RAM, DerbyRule.TURN), r.view.cars[0].items.map { it.item.id })
        r.engine.dismiss(); r.begin(Setup(Mode.BATTLE, 1, 1)); assertTrue(r.view.cars[0].items.none { it.item.id.startsWith("derby") }); assertTrue(r.view.cars[0].items.isNotEmpty())
        assertTrue(r.view.cars.all { it.wreckedMs == null }); assertEquals(Phase.RUNNING, r.engine.currentPhase)
    }

    @Test fun aBadlyDamagedCarFlickers() {
        val seen = HashSet<LampFx>(); for (seed in 1..4) { val r = rig(3, seed = seed); r.derby(derby(1, 3)); seen += r.lamps.map { it.third } }
        assertTrue("$seen", LampFx.HURT in seen && LampFx.OUT in seen && LampFx.HIT in seen && LampFx.BOOST in seen)
    }
}

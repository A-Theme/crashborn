package com.trackrivals

import com.trackrivals.game.Career
import com.trackrivals.game.Engine
import com.trackrivals.game.Floor
import com.trackrivals.game.Guests
import com.trackrivals.game.Met
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Progress
import com.trackrivals.game.Role
import com.trackrivals.game.Seats
import com.trackrivals.game.Setup
import com.trackrivals.link.SimCar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class GuestsTest {
    private val shape = SPEC.shapes.first { it.id == "layout_2" }
    private val names = listOf("rival_3", "rival_1", "rival_2")
    private fun race(mode: Mode, target: Int, seed: Int, throttle: Double = 1.0, who: List<String> = names) =
        Rig(SimCar.trackFor(shape.shape, true, shape.strip), seed = seed, models = listOf(18, 19, 9, 8), who = who).also { it.engine.setTrack(it.track); it.play(Setup(mode, target, 2), 400_000, throttle) }

    @Test fun `there is always a rival for every seat`() {
        assertEquals(listOf("rival_1", "rival_2", "rival_3"), Guests.open(SPEC, Progress()).map { it.id })
        val all = Progress(stars = SPEC.goals.map { it.id }.toSet())
        assertEquals(SPEC.rivals.keys, Guests.open(SPEC, all).map { it.id }.toSet())
        for (n in 0..SPEC.goals.size) assertTrue(Guests.open(SPEC, Progress(stars = SPEC.goals.take(n).map { it.id }.toSet())).size >= Seats.RACERS - 1)
    }

    @Test fun `those you picked drive, others fill the seats that are left`() {
        val open = listOf("rival_1", "rival_2", "rival_3", "rival_4"); val cars = listOf("a", "b", "c")
        assertEquals(mapOf("a" to "rival_3", "b" to "rival_1", "c" to "rival_2"), Guests.seat(listOf("rival_3"), cars, open))
        assertEquals(mapOf("a" to "rival_4", "b" to "rival_2", "c" to "rival_1"), Guests.seat(listOf("rival_4", "rival_2"), cars, open))
        assertEquals(mapOf("a" to "rival_4"), Guests.seat(listOf("rival_4", "rival_2"), listOf("a"), open))
        assertEquals("nobody picked is nobody in particular", emptyMap<String, String>(), Guests.seat(emptyList(), cars, open))
        assertEquals("nobody sits in two cars", 3, Guests.seat(listOf("rival_2"), cars, open).values.toSet().size)
    }

    @Test fun `a tap picks and drops a face, and never more than there are cars`() {
        var p = listOf("rival_1")
        p = Guests.tap(p, "rival_2", 3); p = Guests.tap(p, "rival_3", 3)
        assertEquals(listOf("rival_1", "rival_2", "rival_3"), p)
        assertEquals(listOf("rival_2", "rival_3", "rival_4"), Guests.tap(p, "rival_4", 3))
        assertEquals(listOf("rival_1", "rival_3"), Guests.tap(p, "rival_2", 3))
        assertEquals(listOf("rival_2"), Guests.tap(listOf("rival_1"), "rival_2", 1))
        assertEquals(listOf("rival_2"), Guests.tap(emptyList(), "rival_2", 0))
    }

    @Test fun `each of three rivals is counted by whether you finished in front of them`() {
        val seen = HashSet<Int>()
        for ((seed, throttle) in listOf(1 to 1.0, 2 to 0.6, 3 to 0.45, 4 to 0.4, 5 to 0.35, 6 to 0.3, 7 to 0.2)) {
            val r = race(Mode.RACE, 3, seed, throttle)
            assertEquals(Phase.FINISHED, r.engine.currentPhase)
            val v = r.view; val me = v.cars.first { it.role == Role.HUMAN }
            assertEquals(names, v.cars.filter { it.role == Role.RIVAL }.map { it.who })
            val beaten = v.result!!.beaten
            assertEquals(v.cars.filter { it.who != null }.associate { it.who!! to (me.place < it.place) }, beaten)
            assertEquals(v.result!!.won, beaten.values.all { it })
            seen += beaten.values.count { it }
            val before = Progress(met = mapOf("rival_1" to Met(4, 5, true)))
            val (p, _) = Career(SPEC).after(null, v.result!!, before, Random(1))
            names.forEach { n -> val was = before.met[n] ?: Met(); val b = beaten.getValue(n); assertEquals(Met(was.won + if (b) 1 else 0, was.lost + if (b) 0 else 1, b), p.met[n]) }
        }
        assertTrue("some races must end in the middle or the back: $seen", seen.size > 1)
    }

    @Test fun `in a battle equal knockouts beat nobody`() {
        for (seed in 1..5) {
            val r = race(Mode.BATTLE, 3, seed)
            val v = r.view; if (v.phase != Phase.FINISHED) continue
            val me = v.cars.first { it.role == Role.HUMAN }; val best = v.cars.first { it.place == 1 }
            v.cars.filter { it.who != null }.forEach { c ->
                val want = if (best === me) true else if (c === best) false else if (c.knockouts == me.knockouts) null else me.knockouts > c.knockouts
                assertEquals("seed $seed ${c.id}", want, v.result!!.beaten[c.who])
            }
            // Whoever is out can be told who did it.
            r.log.filter { it.startsWith("event=knockout") }.map { it.substringAfter("car=").substringBefore(' ') to it.substringAfter("by=").substringBefore(' ') }.toMap().forEach { (car, by) -> assertEquals(by, v.cars.first { it.id == car }.outBy) }
        }
    }

    @Test fun `cars without a driver bring no record`() {
        val r = race(Mode.RACE, 3, 1, who = emptyList())
        assertTrue(r.view.result!!.beaten.isEmpty())
        assertTrue(Career(SPEC).after(null, r.view.result!!, Progress(), Random(1)).first.met.isEmpty())
    }

    @Test fun `four practice cars start side by side and all come home`() {
        val r = Rig(SimCar.trackFor(shape.shape, true, shape.strip), seed = 3, models = listOf(18, 19, 9, 8)).also { it.engine.setTrack(it.track) }
        r.sims.forEachIndexed { i, s -> s.putDown(0, Engine.LANES[i]) }
        assertEquals(Engine.LANES.toList(), r.sims.map { it.offsetMm })
        r.engine.start(Setup(Mode.RACE, 3, 1), r.now); r.engine.setThrottle(1.0)
        assertTrue(r.run(400_000, { r.engine.currentPhase == Phase.FINISHED }))
        assertTrue(r.run(90_000, { !r.engine.homing }))
        r.run(3_000)
        assertTrue(r.sims.all { it.speedMm < 1.0 })
    }

    /** Simulated cars drive through each other. Real ones do not, so this looks for rivals that turn into the car beside them. */
    @Test fun `three rivals do not turn into each other`() {
        var bumps = 0; var turns = 0
        for (seed in 1..8) for (mode in listOf(Mode.RACE, Mode.BATTLE_RACE)) {
            val r = Rig(SimCar.trackFor(shape.shape, true, shape.strip), seed = seed, models = listOf(18, 19, 9, 8), who = names).also { it.engine.setTrack(it.track) }
            r.sims.forEachIndexed { i, s -> s.putDown(0, Engine.LANES[i]) }
            r.engine.start(Setup(mode, 5, 2), r.now); r.engine.setThrottle(0.9)
            val rivals = r.sims.drop(1); val lanes = HashMap<String, Int>()
            r.run(60_000, { r.engine.currentPhase == Phase.FINISHED }) { now ->
                val v = r.engine.view(now).cars.associateBy { it.id }
                for (c in rivals) {
                    val lane = v.getValue(c.id).lane; val was = lanes.put(c.id, lane)
                    if (was == null || was == lane) continue
                    turns++
                    if (rivals.any { o -> o !== c && v.getValue(o.id).lane == lane && o.piece == c.piece && abs(o.along - c.along) < 0.085 }) bumps++
                }
            }
        }
        println("home turns $turns bumps $bumps")
        assertTrue("$bumps of $turns lane changes ended in another rival", bumps * 100 <= turns)
    }

    @Test fun `only one of them speaks at a time`() {
        val f = Floor()
        assertTrue(f.free(10_000, false)); f.take(10_000, 2_800)
        assertFalse("not while somebody speaks, however urgent", f.free(12_000, true))
        assertTrue(f.free(12_800, true)); assertFalse(f.free(12_800, false)); assertTrue(f.free(12_800 + Floor.PAUSE_MS, false))
    }
}

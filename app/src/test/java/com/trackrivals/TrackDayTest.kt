package com.trackrivals

import com.trackrivals.debug.Health
import com.trackrivals.debug.chargerLine
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Setup
import com.trackrivals.link.SimCar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the track day of 26 December 2026 showed was missing. */
class TrackDayTest {
    private fun field(line: String, name: String) = Regex("(?:^| )$name=('[^']*'|\\S+)").find(line)?.groupValues?.get(1)?.trim('\'')

    @Test fun practiceCanBeRacedOnEveryLayoutWithoutAScan() {
        for (l in SPEC.layouts) {
            val r = Rig(SimCar.trackFor(l.shape, strip = true))
            r.engine.setTrack(r.track)                                      // what practice mode does
            assertEquals(l.id, r.view.layout?.id)
            val v = r.play(Setup(Mode.RACE, 3, 1), 200_000)
            assertEquals(l.id, Phase.FINISHED, v.phase)
            assertEquals(l.id, 3, v.cars.maxOf { it.laps })
            assertFalse("${l.id}: a car got lost", r.log.any { it.startsWith("event=lost") })
        }
    }

    @Test fun carsOnTheChargerAreNamed() {
        assertNull(chargerLine(emptyList()))
        assertEquals("A is on the charger. Put it on the track.", chargerLine(listOf("A")))
        assertEquals("A and B are on the charger. Put them on the track.", chargerLine(listOf("A", "B")))
        assertEquals("A, B and C are on the charger. Put them on the track.", chargerLine(listOf("A", "B", "C")))
    }

    @Test fun aCarThatReadsTheTrackIsNotOnTheCharger() {
        val h = Health("a"); h.connected(0)
        h.status(onCharger = true, low = false, full = true); assertTrue(h.onCharger)
        h.position(36, 400); assertFalse("a lost message must not leave the warning up for the whole race", h.onCharger)
        assertTrue("back on the charger is news again", h.status(onCharger = true, low = false, full = true)); assertTrue(h.onCharger)
    }

    @Test fun everyShotAndHeldGadgetIsInTheLog() {
        val shots = ArrayList<String>(); val holds = ArrayList<String>()
        for (seed in 1..4) {
            val r = Rig(SimCar.trackFor("SLLSLL", strip = true), seed = seed); r.engine.setTrack(r.track)
            r.play(Setup(Mode.BATTLE_RACE, 8, 2), 300_000)
            assertEquals(1, r.log.count { it.startsWith("event=seat car=c0 drives=player") }); assertEquals(1, r.log.count { it.startsWith("event=seat car=c1 drives=game") })
            for (car in listOf("c0", "c1")) {
                val open = r.log.count { it.startsWith("event=hold car=$car ") }; val closed = r.log.count { it.startsWith("event=hold_end car=$car ") }
                assertEquals("$car seed $seed: every hold has an end", open, closed)
            }
            shots += r.log.filter { it.startsWith("event=shot ") }; holds += r.log.filter { it.startsWith("event=hold_end ") }
        }
        assertTrue("shots ${shots.size}, holds ${holds.size}", shots.isNotEmpty() || holds.isNotEmpty())
        for (s in shots) { assertNotNull(s, field(s, "item")); assertNotNull(s, field(s, "hit")); assertNotNull(s, field(s, "nearest")); assertNotNull(s, field(s, "reach")) }
        val hits = shots.filter { field(it, "hit") != "nobody" }; val held = holds.filter { field(it, "reached") != "nobody" }
        assertTrue("someone was reached", hits.isNotEmpty() || held.isNotEmpty())
        for (s in hits) assertTrue(s, field(s, "hit")!!.substringAfter(':').toDouble() >= 0)
        for (s in held) assertTrue(s, field(s, "reached_ms")!!.toInt() in 1..field(s, "held_ms")!!.toInt())
        for (s in holds - held.toSet()) assertEquals(s, "0.0", field(s, "damage"))
        println("shots ${shots.size} hits ${hits.size} holds ${holds.size} reached ${held.size}"); (hits.take(2) + shots.filter { it !in hits }.take(2) + held.take(2)).forEach(::println)
    }

    /** The quick race on the phone: the player in the muscle car, the truck behind it with its towing gadget. */
    @Test fun theLogTellsWhoTowedTheMuscleCar() {
        val tows = ArrayList<String>(); val mine = ArrayList<String>()
        for (seed in 1..4) {
            val r = Rig(SimCar.trackFor("SLLSLL", strip = true), seed = seed, models = listOf(19, 18)) { SPEC.rivalKit("loadout_battle_aggressive_t1", it, 1) }
            r.engine.setTrack(r.track)
            r.play(Setup(Mode.BATTLE_RACE, 8, 1), 300_000)
            tows += r.log.filter { it.startsWith("event=hold_end car=c1 ") && "tractor" in it }; mine += r.log.filter { it.startsWith("event=shot car=c0 ") }
        }
        println("tows ${tows.size}"); tows.take(3).forEach(::println); println("player shots ${mine.size}, hits ${mine.count { "hit=nobody" !in it }}"); mine.take(3).forEach(::println)
        val held = tows.filter { field(it, "reached") == "c0" }
        assertTrue("${tows.size} tows, none reached the player", held.isNotEmpty())
        for (t in held) { assertTrue(t, field(t, "reached_ms")!!.toInt() in 1..field(t, "held_ms")!!.toInt()); assertEquals("towing only slows", "0.0", field(t, "damage")) }
    }

    @Test fun aPressThatDoesNothingSaysWhy() {
        val r = Rig(SimCar.trackFor("SLLSLL", strip = true)); r.engine.setTrack(r.track)
        fun why() = r.log.last { it.startsWith("event=not_used car=c0 ") }.let { field(it, "why") }
        r.begin(Setup(Mode.RACE, 3, 1)); r.engine.press(0, r.now); assertEquals("no weapons in this mode", why())
        r.engine.stop(r.now); r.engine.press(0, r.now); assertEquals("no match running", why())
        r.begin(Setup(Mode.BATTLE_RACE, 3, 1)); r.engine.press(0, r.now); r.engine.press(0, r.now)
        assertTrue(why(), why() == "already held" || why() == "still reloading")
    }
}

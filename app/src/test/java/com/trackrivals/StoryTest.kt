package com.trackrivals

import com.trackrivals.game.Campaign
import com.trackrivals.game.CarView
import com.trackrivals.game.Career
import com.trackrivals.game.Chatter
import com.trackrivals.game.Cue
import com.trackrivals.game.Feats
import com.trackrivals.game.GameView
import com.trackrivals.game.ItemView
import com.trackrivals.game.Met
import com.trackrivals.game.Mode
import com.trackrivals.game.PROPS
import com.trackrivals.game.Phase
import com.trackrivals.game.Pose
import com.trackrivals.game.Progress
import com.trackrivals.game.Result
import com.trackrivals.game.Role
import com.trackrivals.game.Setup
import com.trackrivals.game.farewell
import com.trackrivals.game.greeting
import com.trackrivals.link.SimCar
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

private val STORY by lazy { SPEC.story }
private val CARS by lazy { Career(SPEC) }

/** What is told, when, and that it never gets in the way of the campaign from the spec. */
class StoryTest {
    @Test fun thereIsAPartForEveryChapterAndEveryMatch() {
        assertEquals((1..6).toList(), STORY.chapters.map { it.chapter })
        assertEquals(SPEC.matches.map { it.chapter }.toSet(), STORY.chapters.map { it.chapter }.toSet())
        assertEquals((1..27).toList(), STORY.matches.map { it.match })
        assertEquals(STORY.all.size, STORY.all.map { it.id }.toSet().size)
        assertEquals(STORY.all.size, STORY.all.map { it.title }.toSet().size)
        // A match's scene is about its own rival.
        STORY.matches.forEach { s -> val r = SPEC.matches[s.match - 1].rival; assertTrue(s.id, s.panels.all { it.who in setOf(r, "hero", "nobody", "car") } && s.panels.any { it.who == r }) }
        SPEC.rivals.values.forEach { assertEquals(it.id, 3, it.file.size) }
    }

    @Test fun everyPictureCanBeDrawnAndRead() {
        val lights = SPEC.rivals.keys + setOf("hall", "home", "victory")
        STORY.all.forEach { s ->
            assertTrue(s.id, s.panels.size >= 3 && s.panels.size % 3 == 0)
            s.panels.forEachIndexed { i, f ->
                val at = "${s.id} picture ${i + 1}"
                assertTrue(at, f.at in lights)
                assertTrue(at, f.who in SPEC.rivals.keys + setOf("hero", "nobody", "car"))
                assertTrue(at, (f.cap ?: "").isNotBlank() || (f.says ?: "").isNotBlank())
                assertTrue("$at is too long", (f.cap ?: "").length <= 125 && (f.says ?: "").length <= 110 && (f.cap ?: "").length + (f.says ?: "").length <= 140)
                assertEquals("$at: a drawing belongs where nobody is", f.who == "nobody", f.prop != null)
                f.prop?.let { assertTrue(at, it in PROPS) }
                assertTrue("$at: nobody cannot speak", f.says == null || f.who != "nobody" && f.who != "car")
            }
        }
        val words = STORY.all.flatMap { s -> s.panels.flatMap { listOfNotNull(it.cap, it.says) } } + SPEC.voices.values.flatMap { it.all } + SPEC.thoughts.all + STORY.walls.map { it.page } + SPEC.rivals.values.flatMap { it.file }
        assertEquals("nothing is told twice", words.size, words.toSet().size)
    }

    /** The whole story waits for one line. */
    @Test fun theHeroSaysNothingUntilTheVeryEnd() {
        val spoken = STORY.all.flatMap { s -> s.panels.filter { it.who == "hero" && it.says != null }.map { s.id to it } }
        assertEquals(listOf("match_27", "epilogue"), spoken.map { it.first })
        assertTrue(spoken[0].second === STORY.matches.last().panels.last())
        assertTrue(spoken[1].second === STORY.epilogue.panels.last())
    }

    @Test fun theStoryIsToldInOrderAndOnlyOnce() {
        var p = Progress()
        val told = ArrayList<String>()
        fun tell() { while (true) { val s = STORY.due(SPEC, p) ?: break; told.add(s.id); p = p.copy(seen = p.seen + s.id) } }
        tell()
        assertEquals("it starts at the beginning", listOf("chapter_1"), told)
        for (m in SPEC.matches) {
            // Wins two stars, or all if the next match needs them.
            assertNull("${m.number} is open", Campaign.locked(m, p))
            p = p.copy(stars = p.stars + m.goals.map { it.id }, boxes = p.boxes + m.number)
            if (m.number == 3) { assertFalse("ride_truck" in told); for (c in listOf("car_truck", "car_muscle", "car_model_09", "car_model_08")) p = p.with(c, p.car(c).copy(xp = 60)) }
            if (m.number == 20) p = p.copy(here = listOf("car_truck", "car_model_10", "car_model_03", "car_model_12"))
            tell()
            assertTrue("match_${m.number}", "match_${m.number}" in told)
        }
        assertEquals(STORY.all.map { it.id }.toSet(), told.toSet())
        assertEquals("nothing twice", told.size, told.toSet().size)
        assertEquals("epilogue", told.last())
        assertTrue(told.indexOf("match_1") < told.indexOf("match_2"))
        assertNull(STORY.due(SPEC, p))
    }

    private fun won(vararg n: Int) = Progress(boxes = n.toSet())
    private fun Progress.drove(vararg c: String) = c.fold(this) { p, id -> p.with(id, p.car(id).copy(xp = 60)) }
    private fun open(id: String, p: Progress) = STORY.open(STORY.of(id)!!, SPEC, p)

    @Test fun everyCarOfTheFiveHasItsPeople() {
        val five = mapOf("car_truck" to setOf("rival_2", "rival_9"), "car_muscle" to setOf("rival_1"), "car_model_09" to setOf("rival_3", "rival_6"), "car_model_08" to setOf("rival_4", "rival_7"), "car_model_10" to setOf("rival_5", "rival_8", "rival_9"))
        five.forEach { (car, who) ->
            assertEquals(car, who, STORY.rides.filter { it.car == car }.flatMap { s -> s.panels.map { it.who } }.filter { it.startsWith("rival") }.toSet())
            assertTrue(car, car in SPEC.cars && car in SPEC.suggestedNames && car in SPEC.whose)
        }
        assertEquals("the truck is the hero's", "Dent's own", SPEC.whose["car_truck"])
        assertEquals(five.keys, SPEC.suggestedNames.keys)
        STORY.rides.forEach { s -> assertTrue(s.id, (s.newcomer > 0) == (s.car == "new") && s.after in 0..27); s.panels.forEach { f -> assertTrue(s.id, f.car == null || f.car == s.car) } }
    }

    @Test fun aCarSceneWaitsForItsPeopleAndForTheCar() {
        assertFalse("not driven", open("ride_truck_2", won(1, 2)))
        assertFalse("has not met Odell", open("ride_truck_2", won(1).drove("car_truck")))
        assertTrue(open("ride_truck_2", won(1, 2).drove("car_truck")))
        assertFalse("another car", open("ride_08", won(4, 7).drove("car_truck")))
        // The second part never comes before the first, whatever order the matches are won in.
        assertFalse(open("ride_09_2", won(15).drove("car_model_09"))); assertTrue(open("ride_09_2", won(3, 15).drove("car_model_09")))
    }

    /** Its battery is dead for now, so nothing may wait for it, and yet it is there. */
    @Test fun theRedCarIsInTheStoryWithoutBeingOnTheTrack() {
        assertFalse(open("ride_10", won(5))); assertTrue("without the car", open("ride_10", won(8)))
        assertFalse("raced long ago is not enough", open("ride_10_2", won(8).drove("car_model_10")))
        val back = Progress(here = listOf("car_model_10"))
        assertTrue("both parts, the day it comes back", open("ride_10", back) && open("ride_10_2", back))
        val rest = STORY.all.filter { it.car == null }
        val all = Progress(SPEC.goals.map { it.id }.toSet(), boxes = (1..27).toSet())
        assertTrue("no chapter, match or ending needs it", rest.all { STORY.open(it, SPEC, all) })
    }

    @Test fun aNewCarGetsAnEmptyPlace() {
        val mine = listOf("car_truck", "car_muscle", "car_model_09", "car_model_08", "car_model_10")
        assertFalse("the five are no news", open("ride_new_1", Progress(here = mine)))
        val one = Progress(here = mine + "car_model_03"); val two = one.copy(here = one.here + "car_model_01")
        assertTrue(open("ride_new_1", one)); assertFalse(open("ride_new_2", one)); assertTrue(open("ride_new_2", two))
        assertEquals("in the order they came", listOf("car_model_03", "car_model_01"), STORY.newcomers(two))
        assertEquals("and the order is kept", two.here, Career.load(emptySet(), 0, Career.save(two))!!.here)
    }

    @Test fun aChapterOpensWithItsFirstMatch() = STORY.chapters.forEach { c ->
        val n = STORY.starsFor(c, SPEC)
        val ids = SPEC.goals.map { it.id }
        assertTrue(c.id, STORY.open(c, SPEC, Progress(ids.take(n).toSet())))
        if (n > 0) assertFalse(c.id, STORY.open(c, SPEC, Progress(ids.take(n - 1).toSet())))
        assertTrue(c.id, SPEC.matches.any { it.chapter == c.chapter && it.starsNeeded == n })
    }

    @Test fun whatWasSavedBeforeThereWasAStoryStillLoads() {
        val stars = SPEC.matches.take(2).flatMap { m -> m.goals.map { it.id } }.toSet()
        val p = Progress(stars, 700, mapOf("car_truck" to Progress().car("car_truck")), setOf(1, 2), setOf("chapter_1"), setOf("finish", "double"), mapOf("rival_1" to Met(2, 1, true)), 2, setOf("car_truck"), listOf("car_muscle", "car_truck"))
        assertEquals("all of it comes back", p, Career.load(stars, 700, Career.save(p)))
        val before = JSONObject(Career.save(p)).apply { getJSONObject("story").remove("here") }.toString()
        assertEquals("saved up to 0.6.7", p.copy(here = emptyList()), Career.load(stars, 700, before))
        val old = JSONObject(Career.save(p)).apply { remove("story") }.toString()
        val q = Career.load(stars, 700, old)!!
        assertEquals(p.boxes, q.boxes); assertEquals(p.cars, q.cars); assertEquals(700, q.coins); assertEquals(stars, q.stars)
        assertEquals("won matches do not all play one after the other", setOf("match_1", "match_2"), q.seen)
        assertEquals("but it does begin at the beginning", "chapter_1", STORY.due(SPEC, q)?.id)
        assertTrue(q.marks.isEmpty() && q.met.isEmpty() && q.streak == 0)
    }

    @Test fun rivalsRememberTheLastTime() {
        val m = SPEC.matches[9]                                                   // Juno again, one tier up
        assertEquals("intro" to 1, greeting(m, null, false))
        assertEquals("intro" to 1, greeting(m, Met(1, 0, true), false))
        assertEquals("again" to 2, greeting(m, Met(1, 2, false), false))
        assertEquals("back" to 3, greeting(m, Met(3, 0, true), true))
        assertEquals("a quick race", "intro" to 0, greeting(null, null, false))
        assertEquals("back" to 1, greeting(null, Met(1, 0, true), false))
        assertEquals("beaten" to 1, farewell(m, Met(1, 0, true), won = true, first = true))
        assertEquals("lost" to 4, farewell(m, Met(4, 0, true), won = true, first = false))
        assertEquals("wins" to 1, farewell(m, Met(0, 1, false), won = false, first = true))
        assertEquals("won" to 3, farewell(null, Met(0, 3, false), won = false, first = true))
    }

    @Test fun aRivalDoesNotTalkAllTheTime() {
        val v = SPEC.voices.getValue("rival_1")
        val c = Chatter(v)
        assertEquals(v.any("start", 0), c.say("start", 0, false))
        assertNull(c.say("you_pass", 3_000, false))
        assertEquals("being hit always gets a word", v.any("gets_hit", 0), c.say("gets_hit", 3_500, true))
        assertNull(c.say("you_pass", 3_500 + Chatter.PAUSE_MS - 1, false))
        assertEquals(v.any("you_pass", 0), c.say("you_pass", 3_500 + Chatter.PAUSE_MS, false))
        assertEquals("and not the same one again", v.any("gets_hit", 1), c.say("gets_hit", 40_000, true))
        assertNull(Chatter(null).say("start", 0, true))
    }
}

/** The fifteen marks: each is earned by what it says, and by nothing less. */
class FeatsTest {
    private val truck by lazy { SPEC.car(18) }
    private val muscle by lazy { SPEC.car(19) }
    private val gun by lazy { SPEC.startKit(truck).attack.first() }

    private fun car(id: String, laps: Int = 0, kos: Int = 0, energy: Float = 1f, lane: Int = 1, out: Boolean = false, x: Double = 0.0, turned: Boolean = false) =
        CarView(id, id, truck, 0, if (id == "me") Role.HUMAN else Role.RIVAL, laps, kos, energy, lane, 800, listOf(ItemView(gun, "gun", false, true, 0f, 0f, false, 0f, false)), out, false, false, false, false, false, false, Pose(x, 0.0, if (turned) Math.PI else 0.0), null, null, 1)

    private inner class Game(val s: Setup) {
        val f = Feats().apply { start("me") }
        var now = 10_000L
        var last = GameView(Phase.RUNNING, s, listOf(car("me"), car("him")))
        fun see(me: CarView, him: CarView = car("him"), after: Long = 100) { now += after; last = GameView(Phase.RUNNING, s, listOf(me, him)); f.look(last, now) }
        fun cue(c: Cue, car: String, by: String? = null, after: Long = 0) { now += after; f.cue(c, car, by, now) }
        fun end(won: Boolean = true, used: Set<String> = emptySet()) = f.done(Result(won, s, 60_000, null, truck, listOf(muscle), used), last, now)
    }
    private fun race(laps: Int) = Game(Setup(Mode.RACE, laps, 1))
    private fun battle(n: Int = 5) = Game(Setup(Mode.BATTLE, n, 1))
    private fun both(laps: Int) = Game(Setup(Mode.BATTLE_RACE, laps, 1))

    @Test fun everyMarkIsInTheBookAndEveryPageCanBeEarned() {
        assertEquals(15, STORY.walls.size)
        assertEquals((1..15).toList(), STORY.walls.map { it.number })
        val src = File(ROOT, "app/src/main/java/com/trackrivals/game").listFiles()!!.filter { it.name in setOf("Feats.kt", "Career.kt") }.joinToString { it.readText() }
        STORY.walls.forEach { assertTrue(it.id, "\"${it.id}\"" in src) }
        Regex("found \\+= \"(\\w+)\"").findAll(src).forEach { m -> assertTrue(m.groupValues[1], STORY.walls.any { it.id == m.groupValues[1] }) }
    }

    @Test fun finishingAndLongRaces() {
        assertEquals("losing counts as finishing", setOf("finish"), race(5).apply { see(car("me", 4), car("him", 5)) }.end(false))
        assertTrue("long_haul" in race(25).end(false)); assertFalse("long_haul" in race(24).end()); assertFalse("long_haul" in battle(25).end())
    }

    @Test fun closeCall() {
        fun ending(his: Int, x: Double, turned: Boolean = false, since: Long = 3_000) = race(3).run { see(car("me", 2), car("him", his - 1)); see(car("me", 2), car("him", his)); see(car("me", 3), car("him", his, x = x, turned = turned), since); end() }
        assertTrue("close_call" in ending(2, 0.4))
        assertFalse("too far", "close_call" in ending(2, 0.6)); assertFalse("a lap down", "close_call" in ending(1, 0.1))
        assertFalse("next door, going the other way", "close_call" in ending(2, 0.4, turned = true))
        assertFalse("has only just begun that lap", "close_call" in ending(2, 0.4, since = 500))
    }

    @Test fun cleanShellAndColdBarrels() {
        assertTrue("clean_shell" in battle().end()); assertFalse("clean_shell" in battle().end(false)); assertFalse("no weapons, no danger", "clean_shell" in race(5).end())
        assertFalse("clean_shell" in battle().apply { cue(Cue.KNOCKOUT, "me", "him") }.end())
        assertTrue("cold_barrels" in both(5).end()); assertFalse("cold_barrels" in both(5).end(used = setOf(gun.kind))); assertFalse("cold_barrels" in battle().end())
    }

    @Test fun leadingAllTheWayOrComingFromBehind() {
        val led = race(10).apply { for (n in 0..9) see(car("me", n), car("him", (n - 1).coerceAtLeast(0))) }.end()
        assertTrue("front_runner" in led); assertFalse("from_behind" in led)
        val back = race(10).apply { for (n in 0..7) see(car("me", (n - 1).coerceAtLeast(0)), car("him", n)); see(car("me", 9), car("him", 8)) }.end()
        assertTrue("from_behind" in back); assertFalse("front_runner" in back)
        assertFalse("front_runner" in race(9).end())
    }

    @Test fun knockouts() {
        assertTrue("straight_back" in battle().apply { cue(Cue.KNOCKOUT, "me", "him"); cue(Cue.KNOCKOUT, "him", "me", 4_500) }.end(false))
        assertFalse("too late", "straight_back" in battle().apply { cue(Cue.KNOCKOUT, "me", "him"); cue(Cue.KNOCKOUT, "him", "me", 5_500) }.end())
        assertFalse("somebody else did it", "straight_back" in battle().apply { cue(Cue.KNOCKOUT, "me", "her"); cue(Cue.KNOCKOUT, "him", "me", 2_000) }.end())
        assertTrue("double" in battle().apply { cue(Cue.KNOCKOUT, "him", "me"); cue(Cue.KNOCKOUT, "him", "me", 4_500) }.end())
        assertFalse("double" in battle().apply { cue(Cue.KNOCKOUT, "him", "me"); cue(Cue.KNOCKOUT, "him", "me", 5_500) }.end())
        assertFalse("not your work", "double" in battle().apply { cue(Cue.KNOCKOUT, "him", "her"); cue(Cue.KNOCKOUT, "him", "her", 1_000) }.end())
        assertTrue("last_volt" in battle().apply { see(car("me", energy = 0.2f)); cue(Cue.KNOCKOUT, "him", "me") }.end())
        assertFalse("last_volt" in battle().apply { see(car("me", energy = 0.3f)); cue(Cue.KNOCKOUT, "him", "me") }.end())
    }

    @Test fun strip() {
        fun hits(n: Int, late: Long = 1) = both(9).apply { repeat(n) { cue(Cue.KNOCKOUT, "him", "me", 15_000); cue(Cue.STRIP, "me", null, late) } }.end()
        assertTrue("live_wire" in hits(5)); assertFalse("live_wire" in hits(4)); assertFalse("a shot, and then the strip", "live_wire" in hits(5, 500))
        assertFalse("live_wire" in both(9).apply { repeat(6) { cue(Cue.STRIP, "me", null, 9_000) } }.end())
    }

    @Test fun evenLapsAndManyLanes() {
        assertTrue("metronome" in race(5).apply { for (t in listOf(5_000L, 6_000, 6_200, 6_100, 6_000, 6_300)) cue(Cue.LAP, "me", null, t) }.end())
        assertFalse("metronome" in race(5).apply { for (t in listOf(5_000L, 6_000, 6_200, 6_100, 6_000, 6_400)) cue(Cue.LAP, "me", null, t) }.end())
        assertFalse("four are not five", "metronome" in race(5).apply { for (t in listOf(5_000L, 6_000, 6_000, 6_000, 6_000)) cue(Cue.LAP, "me", null, t) }.end())
        fun weave(n: Int) = race(5).apply { for (i in 0..n) see(car("me", lane = i % 2)) }.end()
        assertTrue("lane_dancer" in weave(20)); assertFalse("lane_dancer" in weave(19))
    }

    @Test fun streaksAndASecondCar() {
        val m = SPEC.matches[0]
        var p = Progress()
        fun play(won: Boolean, c: com.trackrivals.game.CarModel = truck) = CARS.after(m, Result(won, Campaign.setup(m, 1.0), 200_000, null, c, listOf(muscle), emptySet()), p, Random(1), setOf("finish")).also { p = it.first }.second
        assertEquals(listOf("finish"), play(true).marks.map { it.id })
        assertTrue("only once", play(true).marks.isEmpty())
        play(false); assertEquals(0, p.streak)
        play(true); play(true)
        assertEquals(listOf("two_cars", "hot_streak"), play(true, muscle).marks.map { it.id })
        assertEquals(Met(5, 1, true), p.met["rival_1"])
    }

    /** The campaign has to stay as hard as the spec says. */
    @Test fun aMarkBringsNothingButAPage() {
        val m = SPEC.matches[2]
        val r = Result(true, Campaign.setup(m, 1.0), 200_000, null, truck, listOf(muscle), emptySet())
        val (p, a) = CARS.after(m, r, Progress(), Random(5))
        val (q, b) = CARS.after(m, r, Progress(), Random(5), STORY.walls.map { it.id }.toSet())
        assertEquals(15, b.marks.size); assertEquals(a.total, b.total); assertEquals(a.xp, b.xp)
        assertEquals(p, q.copy(marks = emptySet()))
    }

    /** With the real rules and real message bytes, over the strip. */
    @Test fun aRealMatchIsWatchedWithoutTouchingIt() {
        for (s in listOf(Setup(Mode.RACE, 5, 1), Setup(Mode.BATTLE_RACE, 5, 2), Setup(Mode.BATTLE, 3, 1))) {
            val r = Rig(SimCar.trackFor("SLLSLL", strip = true), seed = 3)
            assertTrue(r.scan())
            val v = r.play(s, 400_000)
            val got = r.feats.done(v.result!!, v, r.now)
            println("${s.mode} won=${v.result!!.won} marks=$got")
            assertTrue("finish" in got && got.all { id -> STORY.walls.any { it.id == id } })
        }
    }
}

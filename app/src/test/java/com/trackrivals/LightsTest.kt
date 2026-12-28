package com.trackrivals

import com.trackrivals.game.Engine
import com.trackrivals.game.LampFx
import com.trackrivals.game.LightFx
import com.trackrivals.game.Lights
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Setup
import com.trackrivals.link.Cmd
import com.trackrivals.link.Outbox
import com.trackrivals.link.SimCar
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LightsTest {
    private val shape = SPEC.shapes.first { it.id == "layout_2" }
    private fun track() = SimCar.trackFor(shape.shape, true, shape.strip)
    private fun rig(models: List<Int> = listOf(18, 19), seed: Int = 1) = Rig(track(), seed = seed, models = models).also { it.engine.setTrack(it.track) }
    private fun Rig.lampsOf(car: String) = lamps.filter { it.second == car }.map { it.third }
    private fun Rig.topsOf(car: String) = tops.filter { it.second == car }.map { it.third }

    /** What a car makes of a light message: for each channel its effect, two values and the rate. */
    private fun read(b: ByteArray) = (0 until b[2]).associate { i -> b[3 + i * 5].toInt() to b.slice(4 + i * 5..7 + i * 5).map { it.toInt() } }

    private val glow: Map<String, Int> by lazy {
        val a = JSONObject(File(ROOT, "data/car_art.json").readText()).getJSONArray("cars")
        fun hex(s: String) = s.drop(1).toInt(16)
        (0 until a.length()).map { a.getJSONObject(it) }.associate { it.getString("id") to if (it.has("light_colour")) hex(it.getString("light_colour")) else Lights.colourOf(hex(it.getString("main_colour")), hex(it.getString("accent_colour"))) }
    }

    @Test fun `every light message is allowed, whole and never blinks faster than three times a second`() {
        val all = LightFx.entries.flatMap { fx -> glow.values.map { "$fx" to Lights.top(fx, it) } } + LampFx.entries.map { "$it" to Lights.lamps(it) }
        for ((name, b) in all) {
            assertTrue(name, Cmd.mayBeSent(b))
            assertEquals(name, 18, b.size)
            assertEquals("$name uses three different lights", 3, read(b).size)
            read(b).values.forEach { (fx, from, to, rate) ->
                assertTrue(name, fx in 0..4 && from in 0..14 && to in 0..14 && rate in 0..30)
                if (fx == Cmd.FX_FLASH) assertTrue("$name: a round has twelve moments", from <= to && to <= 11)
            }
        }
        LightFx.entries.forEach { fx -> assertEquals("$fx", setOf(0, 2, 3), read(Lights.top(fx, 0xff0000)).keys) }
        LampFx.entries.forEach { fx -> assertEquals("$fx", setOf(1, 4, 5), read(Lights.lamps(fx)).keys) }
    }

    @Test fun `every car glows at full strength, also the two with dark paint`() {
        glow.forEach { (id, rgb) -> assertEquals(id, 14, read(Lights.top(LightFx.TEAM, rgb)).values.maxOf { it[1] }) }
        val mine = listOf("car_truck", "car_muscle", "car_model_08", "car_model_09").map { Lights.bright(glow.getValue(it)) }
        for (i in mine.indices) for (k in 0 until i) assertTrue("cars that race together must not look the same: $mine", mine[i].zip(mine[k]).sumOf { (a, b) -> kotlin.math.abs(a - b) } >= 8)
    }

    @Test fun `headlights and tail light are on from the countdown to the finish and off afterwards`() {
        val r = rig()
        r.run(500)
        assertTrue("nothing before the first race: on the charger the light belongs to the car", r.tops.isEmpty() && r.lamps.isEmpty())
        r.play(Setup(Mode.RACE, 3, 1), 300_000)
        assertEquals(Phase.FINISHED, r.engine.currentPhase)
        for (c in listOf("c0", "c1")) {
            assertEquals(LampFx.READY, r.lampsOf(c).first()); assertEquals(LampFx.DRIVE, r.lampsOf(c)[1])
            assertFalse("dark in the middle of a race", LampFx.OFF in r.lampsOf(c))
            assertEquals(LightFx.READY, r.topsOf(c).first())
            val laps = r.view.cars.first { it.id == c }.laps
            assertEquals("the last lap shows, and $c drove $laps", laps >= 2, LightFx.LAST in r.topsOf(c))
        }
        r.run(60_000)
        assertFalse(r.engine.homing)
        for (c in listOf("c0", "c1")) { assertEquals(LampFx.OFF, r.lampsOf(c).last()); assertEquals(LightFx.TEAM, r.topsOf(c).last()) }
    }

    @Test fun `only the winner celebrates, from the line on, and not for ever`() {
        val r = rig(listOf(18, 19, 9, 8))
        r.play(Setup(Mode.RACE, 3, 1), 300_000)
        val first = r.view.cars.first { it.place == 1 }.id; val other = r.view.cars.first { it.place == 2 }.id
        val from = r.lamps.first { it.third == LampFx.WIN }
        assertEquals(first, from.second)
        assertTrue("it starts while the other one is still driving", r.speeds.getValue(other).any { it.first > from.first && it.second > 0 })
        r.run(Engine.SHOW_MS + 1_000)
        assertFalse(LampFx.WIN in r.lampsOf(other)); assertFalse(LightFx.WIN in r.topsOf(other))
        assertTrue(r.lampsOf(first).last() != LampFx.WIN && r.topsOf(first).last() != LightFx.WIN)
    }

    @Test fun `the tail light turns bright when a car slows down, and only then`() {
        val r = rig()
        r.begin(Setup(Mode.RACE, 10, 1))
        r.engine.setThrottle(1.0); r.run(4_000)
        assertFalse("steady speed", LampFx.BRAKE in r.lampsOf("c0"))
        val at = r.now
        r.engine.setThrottle(0.0); r.run(250)
        assertEquals(LampFx.BRAKE, r.lampsOf("c0").last())
        assertTrue("within a quarter of a second", r.lamps.last { it.second == "c0" }.first - at <= 250)
        r.run(3_000)
        assertEquals("standing still is not braking", LampFx.DRIVE, r.lampsOf("c0").last())
    }

    @Test fun `shots, hits, knockouts and the strip can be seen on the cars`() {
        val seen = HashSet<LampFx>(); val top = HashSet<LightFx>()
        for (seed in 1..6) {
            val r = rig(seed = seed)
            r.play(Setup(Mode.BATTLE, 3, 2), 240_000)
            seen += r.lamps.map { it.third }; top += r.tops.map { it.third }
            // Every knockout is seen at once on the car it happened to.
            r.log.filter { it.startsWith("event=knockout") }.forEach { l -> assertTrue(l, LightFx.OUT in r.topsOf(l.substringAfter("car=").substringBefore(' '))) }
        }
        assertTrue("$seen", seen.containsAll(setOf(LampFx.SHOT, LampFx.HIT, LampFx.OUT, LampFx.WIN)))
        assertTrue("$top", top.containsAll(setOf(LightFx.HIT, LightFx.OUT, LightFx.STRIP, LightFx.WIN)))
    }

    @Test fun `lights leave the link free for driving`() {
        val r = rig(listOf(18, 19, 9, 8))
        r.play(Setup(Mode.BATTLE_RACE, 5, 3), 300_000)
        for (c in r.sims.map { it.id }) {
            val at = r.lamps.filter { it.second == c }.map { it.first }
            assertTrue("never two within ${Engine.LAMPS_GAP_MS} ms", at.zipWithNext().all { (a, b) -> b - a >= Engine.LAMPS_GAP_MS })
            val s = (at.last() - at.first()) / 1000.0
            assertTrue("$c: ${at.size + r.tops.count { it.second == c }} light messages in $s s", (at.size + r.tops.count { it.second == c }) / s < 3)
        }
    }

    @Test fun `the switch in the garage keeps every light dark, also in the middle of a race`() {
        val r = rig()
        r.engine.lightsOn = false
        r.begin(Setup(Mode.RACE, 10, 1)); r.engine.setThrottle(1.0); r.run(5_000)
        assertEquals(setOf(LightFx.DARK), r.tops.map { it.third }.toSet()); assertEquals(setOf(LampFx.OFF), r.lamps.map { it.third }.toSet())
        r.engine.lightsOn = true; r.run(500)
        assertEquals(LampFx.DRIVE, r.lampsOf("c0").last()); assertEquals(LightFx.TEAM, r.topsOf("c0").last())
        r.engine.lightsOn = false; r.run(500)
        assertEquals(LampFx.OFF, r.lampsOf("c0").last()); assertEquals(LightFx.DARK, r.topsOf("c0").last())
    }

    @Test fun `a car that drops out gets its lights back`() {
        val r = rig()
        r.begin(Setup(Mode.RACE, 10, 1)); r.engine.setThrottle(1.0); r.run(3_000)
        r.sims[0].dropOut(1_500); r.run(1_000)
        val before = r.lamps.size
        r.run(2_000)
        assertTrue(r.lamps.drop(before).any { it.second == "c0" && it.third == LampFx.DRIVE })
    }

    @Test fun `lights wait for everything else, and only the newest counts`() {
        fun b(n: Int) = byteArrayOf(n.toByte())
        val o = Outbox(room = 6)
        assertNull(o.next())
        o.add("lights", b(1)); o.add("lamps", b(2)); o.add("ping", b(3)); o.add("speed", b(4)); o.add("lane", b(5)); o.add("speed", b(6)); o.add("lamps", b(7))
        assertEquals(listOf("ping" to 3, "lane" to 5, "speed" to 6, "lights" to 1, "lamps" to 7), generateSequence { o.next() }.map { it.first to it.second[0].toInt() }.toList())
        // What the phone would not take comes back in its place, unless there is a newer one.
        o.add("lights", b(1)); o.add("lane", b(2))
        o.back("speed" to b(3)); o.back("lights" to b(4)); o.back("ping" to b(5))
        assertEquals(listOf("speed" to 3, "lane" to 2, "lights" to 1), generateSequence { o.next() }.map { it.first to it.second[0].toInt() }.toList())
        repeat(20) { o.add("ping", b(it)) }
        assertEquals(6, o.size)
        o.clear(); assertEquals(0, o.size)
    }
}

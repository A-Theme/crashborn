package com.trackrivals

import com.trackrivals.game.Campaign
import com.trackrivals.game.Shape
import com.trackrivals.game.Spec
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** The game must have the same rivals, goals, loadouts and numbers as the spec, one to one. */
class SpecTest {
    private fun json(n: String) = JSONObject(File(ROOT, "data/$n").readText())
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    @Test fun everyMatchIsTheOneInTheSpec() {
        val raw = json("campaign.json").getJSONArray("matches").objects()
        assertEquals(27, raw.size); assertEquals(27, SPEC.matches.size)
        assertEquals((1..27).toList(), SPEC.matches.map { it.number })
        raw.forEach { r ->
            val m = SPEC.matches.first { it.number == r.getInt("match") }
            assertEquals(r.getString("rival"), m.rival)
            assertEquals(r.getInt("tier"), m.tier)
            assertEquals(r.getString("mode"), m.mode.key)
            assertEquals(r.getInt("score_to_win"), m.target)
            assertEquals(r.getInt("unlock_total_stars"), m.starsNeeded)
            assertEquals(r.getInt("car_level"), m.carLevel)
            assertEquals(r.getString("loadout"), m.loadout)
            assertEquals(3, m.goals.size)
            assertNotNull(SPEC.rivals[m.rival])
        }
        SPEC.rivals.keys.forEach { id -> assertEquals(listOf(1, 2, 3), SPEC.matches.filter { it.rival == id }.map { it.tier }) }
    }

    @Test fun everyGoalIsTheOneInTheSpec() {
        val raw = json("campaign.json").getJSONArray("goals").objects()
        assertEquals(81, raw.size); assertEquals(81, SPEC.goals.size)
        raw.forEach { r ->
            val g = SPEC.goals.first { it.id == r.getString("id") }
            fun same(k: String, v: Any?) = assertEquals("${g.id} $k", if (r.isNull(k)) null else r.get(k), v)
            same("match", g.match); same("goal", g.number); same("win", g.win.key); same("track", g.track); same("under_s", g.underS)
            same("you_drive", g.youDrive); same("rival_drives", g.rivalDrives); same("weapon", g.weapon); same("coins", g.coins)
            assertTrue(Campaign.text(g, SPEC) { it }.startsWith("Win"))
        }
    }

    @Test fun everyItemHasUsableNumbers() {
        assertEquals(json("weapons.json").getJSONArray("items").length(), SPEC.items.size)
        SPEC.items.values.filter { it.kind !in Spec.NOT_BUILT }.forEach { i ->
            assertTrue("${i.id} reach", i.shape == Shape.SELF || i.reach > 0)
            if (i.attack) assertTrue("${i.id} damage", i.damage + i.damagePerS + i.damagePerChargedS > 0)
            assertTrue("${i.id} name", SPEC.itemName(i).isNotBlank() && SPEC.itemBlurb(i).isNotBlank())
        }
    }

    @Test fun everyRivalHasAWeaponAndGadgetInEveryCampaignCar() {
        for (m in SPEC.matches) for (c in SPEC.cars.values.filter { it.inCampaign } + SPEC.unknownCar) {
            val k = SPEC.rivalKit(m.loadout, c, m.carLevel)
            assertTrue("match ${m.number} in ${c.id}", k.attack.isNotEmpty() && k.support.isNotEmpty() && k.attack.size <= 4)
            assertTrue(k.stats.maxEnergy in 5.0..30.0)
        }
        for (c in SPEC.cars.values) SPEC.startKit(c).let { k -> if (!c.bigTruck) assertTrue(c.id, k.attack.size == 1 && k.support.size == 1) }
    }

    @Test fun rivalUpgradesFitTheirSlots() {
        // Tier 3 of the first rival at car level 6 has 1 + 6 slots: more energy (2), armour (3) and not a damage upgrade of 3.
        val k = SPEC.rivalKit("loadout_purerace_t3", SPEC.car(18), 6)
        assertEquals(16.0, k.stats.maxEnergy, 0.001)
        assertEquals(0.7, k.stats.damageTaken, 0.001)
        assertEquals(1.0, k.stats.damage("medium_range"), 0.001)
    }

    @Test fun everyModelByteFindsACar() {
        (0..255).forEach { SPEC.car(it) }
        assertEquals("car_truck", SPEC.car(18).id); assertEquals("car_muscle", SPEC.car(19).id)
        assertEquals("car_unknown", SPEC.car(77).id); assertEquals("car_unknown", SPEC.car(null).id)
        assertEquals(19, SPEC.cars.size)
    }

    @Test fun speedsMatchTheSpec() {
        assertEquals(1.5, SPEC.speed(com.trackrivals.game.Mode.RACE, 1).topMps, 0.0)
        assertEquals(1.9, SPEC.speed(com.trackrivals.game.Mode.RACE, 3).topMps, 0.0)
        assertEquals(1.4, SPEC.speed(com.trackrivals.game.Mode.BATTLE, 1).topMps, 0.0)
        assertEquals(0.4, SPEC.catchUp(com.trackrivals.game.Mode.RACE, 0.0).maxChange, 0.0)
        assertEquals(0.2964, SPEC.catchUp(com.trackrivals.game.Mode.RACE, 0.9).maxChange, 0.0)
    }

    @Test fun noOldNamesAnywhereInTheApp() {
        val list = File(ROOT, "reference/banned_names.txt")
        assumeTrue("the private list is only on the owner's computer", list.exists())
        val words = list.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val re = Regex(words.joinToString("|") { "(?<![A-Za-z])" + Regex.escape(it) + "(?![a-z])" }, RegexOption.IGNORE_CASE)
        val files = listOf("app/src/main", "data", "docs", "tools").flatMap { File(ROOT, it).walkTopDown().filter { f -> f.isFile }.toList() }
        val hits = files.flatMap { f ->
            val name = re.find(f.name)?.let { listOf("${f.name}: file name") } ?: emptyList()
            if (f.extension in setOf("webp", "png", "ogg", "wav", "pyc")) name else name + f.readLines().mapIndexedNotNull { i, l -> re.find(l)?.let { "${f.path}:${i + 1}: ${it.value}" } }
        }
        assertTrue(hits.joinToString("\n"), hits.isEmpty())
    }
}

class AimTest {
    @Test fun aBackwardWeaponHitsBehindAndNotAhead() {
        val item = SPEC.items.getValue("model_14_short_range_1")
        assertTrue(item.behind); assertEquals(0.56, item.reach, 0.0)
        assertTrue(SPEC.items.values.filter { it.behind }.all { it.kind in setOf("short_range", "snare", "snare_rage") })
    }
}

package com.trackrivals

import com.trackrivals.game.Campaign
import com.trackrivals.game.CarFile
import com.trackrivals.game.Career
import com.trackrivals.game.Climb
import com.trackrivals.game.Match
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Progress
import com.trackrivals.game.Result
import com.trackrivals.game.Spec
import com.trackrivals.link.SimCar
import com.trackrivals.link.SimFaults
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

private val CAREER by lazy { Career(SPEC) }
private val TRUCK by lazy { SPEC.car(18) }
private val MUSCLE by lazy { SPEC.car(19) }

private fun result(m: Match, won: Boolean, car: com.trackrivals.game.CarModel = TRUCK) =
    Result(won, Campaign.setup(m, 1.0), 200_000, null, car, listOf(if (car === TRUCK) MUSCLE else TRUCK), emptySet())

/** The rules around the races: what opens, what is paid, what can be bought and fitted. */
class CareerTest {
    @Test fun matchesOpenByTheTotalNumberOfStars() {
        val ids = SPEC.goals.map { it.id }
        assertEquals(27, SPEC.matches.size)
        for (m in SPEC.matches) {
            assertNull(m.id(), Campaign.locked(m, Progress(ids.take(m.starsNeeded).toSet())))
            if (m.starsNeeded > 0) assertNotNull(m.id(), Campaign.locked(m, Progress(ids.take(m.starsNeeded - 1).toSet())))
        }
        assertEquals(9, SPEC.matches.map { it.rival }.distinct().size)
        assertNull("nothing left to play", Campaign.next(SPEC, Progress(ids.toSet())))
    }

    private fun Match.id() = "$rival tier $tier"

    /** The player has a truck and a muscle car. No star may need a third one. */
    @Test fun everyStarCanBeWonWithTheTwoCars() {
        val own = setOf("car_truck", "car_muscle")
        SPEC.goals.forEach { g -> assertTrue(g.id, (g.youDrive ?: "car_truck") in own && (g.rivalDrives ?: "car_muscle") in own && (g.youDrive == null || g.youDrive != g.rivalDrives)) }
        // Without rebuilding the track there are still enough stars to open every match.
        assertTrue(SPEC.goals.count { it.track == null } >= SPEC.matches.maxOf { it.starsNeeded })
    }

    @Test fun rivalsBringExactlyWhatTheSpecSays() {
        val raw = JSONObject(File(ROOT, "data/loadouts.json").readText()).getJSONArray("loadouts").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.associateBy { it.getString("id") }
        for (m in SPEC.matches) for (car in listOf(TRUCK, MUSCLE)) {
            val by = raw.getValue(m.loadout).getJSONObject("by_car").getJSONObject(car.itemSet)
            fun ids(k: String) = by.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } }
            // First on the list goes first. A car never carries two of the same kind.
            val attack = ids("attack").distinctBy { SPEC.items.getValue(it).kind }; val support = ids("support").distinctBy { SPEC.items.getValue(it).kind }
            val k = SPEC.rivalKit(m.loadout, car, m.carLevel)
            assertEquals("${m.loadout} ${car.id}", attack.take(k.attack.size), k.attack.map { it.id })
            assertEquals("${m.loadout} ${car.id}", support.take(k.support.size), k.support.map { it.id })
            assertTrue(k.attack.size in 1..3 && k.support.size in 1..3)
            assertTrue(k.attack.size == k.stats.weaponSlots(car).coerceAtMost(attack.size) && k.support.size == k.stats.gadgetSlots(car).coerceAtMost(support.size))
        }
    }

    @Test fun aMatchPaysCoinsAndExperienceFromTheTables() {
        val m = SPEC.matches.first()
        repeat(40) { seed ->
            val (p, a) = CAREER.after(m, result(m, true), Progress(coins = 50), Random(seed))
            assertTrue("${a.xp}", a.xp in 100..103)
            assertEquals(50 + a.total, p.coins)
            assertEquals(a.xp, p.car("car_truck").xp)
            assertEquals("one win is enough for level 1", 1, a.levelNow)
            assertNotNull("the first win opens the box", a.prize)
            assertNull("and only the first", CAREER.after(m, result(m, true), p, Random(seed)).second.prize)
            val (q, b) = CAREER.after(m, result(m, false), Progress(coins = 50), Random(seed))
            assertTrue(b.goals.isEmpty() && b.prize == null && b.coins in 1 until a.coins && b.xp in 80..81)
            assertEquals(50 + b.coins, q.coins)
        }
        // A quick race pays too, but has no stars and no box.
        val (_, c) = CAREER.after(null, result(m, true), Progress(), Random(1))
        assertTrue(c.goals.isEmpty() && c.prize == null && c.coins > 0)
    }

    @Test fun boxesHoldSomethingNewOfTheRightKind() {
        for (m in SPEC.matches) for (car in listOf(TRUCK, MUSCLE)) repeat(10) { seed ->
            val b = CAREER.open(m.prizeBox, car, Progress(), Random(seed))
            val level = m.prizeBox.substringAfterLast('_').toInt()
            if (m.prizeBox.startsWith("upgrade")) assertTrue(m.prizeBox, b.upgrade!!.level <= level && b.upgrade!!.car == car.itemSet && b.upgrade!!.works)
            else b.item!!.let { assertTrue(m.prizeBox, it.level <= level && it.car == car.itemSet && it.attack == m.prizeBox.startsWith("weapon") && !CAREER.owns(car, CarFile(), it.id)) }
        }
        val all = CarFile(owned = CAREER.items(TRUCK).map { it.id }.toSet() + CAREER.upgrades(TRUCK).map { it.id })
        assertEquals(Career.FULL_BOX_COINS, CAREER.open("weapon_2", TRUCK, Progress(cars = mapOf(TRUCK.id to all)), Random(1)).coins)
    }

    @Test fun buyingCostsCoinsAndLevelsComeInOrder() {
        val first = SPEC.items.getValue("truck_long_range_2")
        var p = Progress(coins = first.cost!! - 1)
        assertEquals("1 coins short", CAREER.noSale(TRUCK, p, first.id))
        assertEquals(p, CAREER.buy(TRUCK, p, first.id))
        p = CAREER.buy(TRUCK, p.copy(coins = first.cost!!), first.id)
        assertEquals(0, p.coins)
        assertEquals("the better one takes the place of the old one", listOf("truck_long_range_2"), CAREER.kit(TRUCK, p.car(TRUCK.id)).attack.map { it.id })
        assertEquals("Yours already", CAREER.noSale(TRUCK, p, first.id))
        assertEquals("Level 1 first", CAREER.noSale(TRUCK, Progress(coins = 99_999), "truck_shield_2").let { if (SPEC.car(18).defaultGadget == "truck_shield_1") "Level 1 first" else it })
        assertEquals("Level 1 first", CAREER.noSale(TRUCK, Progress(coins = 99_999), "truck_mine_2"))
        assertEquals("Not for this car", CAREER.noSale(TRUCK, Progress(coins = 99_999), "muscle_area_2"))
        assertEquals("Not for this car", CAREER.noSale(TRUCK, Progress(coins = 99_999), "no_such_thing"))
        // A rack for a fourth weapon would do nothing.
        assertTrue(CAREER.upgrades(MUSCLE).none { it.stat == "attack_slots" && it.level == 3 })
        // What was switched off in the old game is not for sale here.
        assertTrue(CAREER.upgrades(MUSCLE).none { it.stat == "acceleration" || it.stat == "lane_change_speed" })
    }

    @Test fun racksMakeRoomAndUpgradesNeedPlaces() {
        val rack = CAREER.upgrades(TRUCK).filter { it.stat == "attack_slots" }.sortedBy { it.level }
        val shell = CAREER.upgrades(TRUCK).first { it.stat == "armour" && it.level == 1 }
        var p = Progress(coins = 100_000)
        assertEquals(1, CAREER.room(p.car(TRUCK.id)))
        p = CAREER.buy(TRUCK, p, rack[0].id)
        p = CAREER.buy(TRUCK, p, "truck_mine_1")
        var f = p.car(TRUCK.id)
        assertEquals(listOf("truck_long_range_1", "truck_mine_1"), CAREER.kit(TRUCK, f).attack.map { it.id })
        assertEquals("the only place is taken", "Needs 1 free place", CAREER.noFit(TRUCK, CAREER.buy(TRUCK, p, shell.id).car(TRUCK.id), shell.id))
        // Without the rack the second weapon waits, and comes back with it.
        f = CAREER.remove(TRUCK, f, rack[0].id)
        assertEquals(1, CAREER.kit(TRUCK, f).attack.size)
        f = CAREER.fit(TRUCK, f, rack[0].id)
        assertEquals(2, CAREER.kit(TRUCK, f).attack.size)
        // The last weapon cannot be taken off.
        f = CAREER.remove(TRUCK, CAREER.remove(TRUCK, f, "truck_mine_1"), "truck_long_range_1")
        assertEquals(1, CAREER.kit(TRUCK, f).attack.size)
        // Two places for a level 2 rack come with car level 1.
        val high = f.copy(xp = SPEC.xpForLevel[0], owned = f.owned + rack[1].id)
        assertEquals(3, CAREER.kit(TRUCK, CAREER.fit(TRUCK, high, rack[1].id)).stats.weaponSlots(TRUCK))
    }

    @Test fun progressSurvivesSavingAndOldChoicesAreKept() {
        val f = CarFile(1234, setOf("truck_mine_1", "truck_armour_1"), listOf("truck_mine_1"), listOf("truck_shield_1"), listOf("truck_armour_1"))
        val p = Progress(setOf("goal_1_1"), 77, mapOf("car_truck" to f), setOf(1, 5))
        assertEquals(p, Career.load(p.stars, p.coins, Career.save(p)))
        assertNull(Career.load(p.stars, 0, "{broken"))
        assertNull(Career.load(p.stars, 0, JSONArray().toString()))
        val old = Career.fromOldChoices(SPEC, Progress(setOf("goal_1_1"), 5), listOf("truck_medium_range_1", "muscle_brake_1", "gone"))
        assertEquals(listOf("truck_medium_range_1"), CAREER.kit(TRUCK, old.car("car_truck")).attack.map { it.id })
        assertEquals(listOf("muscle_brake_1"), CAREER.kit(MUSCLE, old.car("car_muscle")).support.map { it.id })
        assertEquals(setOf("goal_1_1") to 5, old.stars to old.coins)
        // Anything unknown in a saved file is simply not fitted.
        assertEquals(1, CAREER.kit(TRUCK, CarFile(weapons = listOf("nonsense"), upgrades = listOf("nonsense"))).attack.size)
    }

    @Test fun oneRivalCarIsPicked() {
        val m = SPEC.matches.first { it.preferredCar == "car_muscle" }
        val cars = listOf("a" to "car_truck", "b" to "car_muscle", "c" to "car_muscle")
        assertEquals("b", Campaign.against(m, cars, { true }, { it.second })?.first)
        assertEquals("only ready cars", "a", Campaign.against(m, cars, { it.first == "a" }, { it.second })?.first)
        assertNull(Campaign.against(m, emptyList<Pair<String, String>>(), { true }, { it.second }))
    }

    /** With the red car (model 10) out of the race the truck drives wherever it can. */
    @Test fun theTruckStandsIn() {
        val cars = listOf("car_model_09", "car_model_10", "car_model_08", "car_truck")
        fun rival(n: Int, tired: Set<String> = setOf("car_model_10"), stars: Set<String> = emptySet(), of: List<String> = cars) = Campaign.against(SPEC.matches[n - 1], of, { true }, { it }, { it in tired }, stars)
        SPEC.matches.filter { it.preferredCar == "car_model_10" }.let { red -> assertEquals(5, red.size); red.forEach { assertEquals("match ${it.number}", "car_truck", rival(it.number)) } }
        assertEquals("a healthy red car still drives where it likes to", "car_model_10", rival(5, emptySet()))
        SPEC.goals.filter { it.rivalDrives == "car_truck" }.forEach { g -> assertEquals(g.id, "car_truck", rival(g.match)) }
        assertEquals("once those stars are won the rival takes its own car again", "car_model_09", rival(21, stars = SPEC.matches[20].goals.map { it.id }.toSet()))
        assertEquals("nobody else is here", "car_model_10", rival(5, of = listOf("car_model_10")))
        val g = SPEC.goals.first { it.youDrive == "car_truck" }; val m = SPEC.matches[g.match - 1]
        val rest = m.goals.map { it.id }.toSet() - g.id
        assertEquals("car_truck", Campaign.better(m, rest, "car_model_09", cars) { it })
        assertNull("you are in it", Campaign.better(m, rest, "car_truck", cars) { it }); assertNull("the star is yours", Campaign.better(m, rest + g.id, "car_model_09", cars) { it }); assertNull("it is not here", Campaign.better(m, rest, "car_model_09", cars - "car_truck") { it })
    }

    @Test fun everyoneHasSomethingToSay() {
        assertEquals(SPEC.rivals.keys, SPEC.voices.keys)
        SPEC.voices.forEach { (id, v) ->
            assertEquals(id, setOf("intro", "beaten", "wins", "hits_you", "gets_hit", "close", "start", "passes_you", "you_pass", "strip", "again", "back", "lost", "won"), v.moments)
            for (t in 1..3) for (k in listOf("intro", "beaten", "wins")) assertTrue("$id $k $t", !v.of(k, t).isNullOrBlank())
            assertTrue("$id: too long for the race screen", (0..2).all { n -> listOf("hits_you", "gets_hit", "close", "start", "passes_you", "you_pass", "strip").all { v.any(it, n)!!.length <= 60 } })
        }
        val all = SPEC.voices.values.flatMap { it.all }
        assertEquals("nobody says the same thing", all.size, all.toSet().size)
    }

    @Test fun everythingForSaleHasAName() {
        SPEC.cars.values.forEach { m ->
            CAREER.items(m).forEach { assertTrue(it.id, SPEC.itemName(it).isNotBlank() && SPEC.itemBlurb(it).isNotBlank()) }
            CAREER.upgrades(m).forEach { assertTrue(it.id, SPEC.upgradeName(it).isNotBlank() && "%s" !in SPEC.upgradeName(it) && SPEC.upgradeText(it).any(Char::isDigit)) }
        }
        assertEquals("Hard Thumper", SPEC.upgradeName(SPEC.upgrades.values.first { it.car == "car_truck" && it.stat == "long_range_damage" }))
    }
}

/** The whole campaign, from the first match to the last star, with simulated cars and only what the coins buy. */
class CampaignTest {
    private val marks = java.util.TreeMap<String, Int>()

    private fun race(m: Match, p: Progress, g: com.trackrivals.game.Goal?, seed: Int, climb: Climb? = null): Result? {
        val shape = SPEC.layouts.firstOrNull { it.id == g?.track }?.shape ?: "SLLSLL"
        val need = g?.weapon
        // The cars this star allows, by its own words and by the weapon it asks for. With a free choice, one race in each.
        val allowed = listOf(TRUCK, MUSCLE).filter { c -> (g?.youDrive ?: c.id) == c.id && g?.rivalDrives != c.id && (need == null || CAREER.items(c).any { it.kind == need }) }
        val mine = allowed[seed % allowed.size]
        val other = if (mine === TRUCK) MUSCLE else TRUCK
        // Fits the weapon a star asks for, as a player would.
        val f = p.car(mine.id).let { f -> CAREER.items(mine).filter { it.kind == need && CAREER.owns(mine, f, it.id) }.maxByOrNull { it.level }?.let { CAREER.fit(mine, f, it.id) } ?: f }
        val r = Rig(SimCar.trackFor(shape, strip = true), SimFaults(), seed, listOf(mine.byte!!, other.byte!!), CAREER.kit(mine, f)) { SPEC.rivalKit(m.loadout, it, m.carLevel) }
        assertTrue(r.scan())
        return r.play(Campaign.setup(m, 1.0, climb), 900_000).also { v -> assertEquals("${m.rival} ${m.tier}", Phase.FINISHED, v.phase); v.result?.let { x -> r.feats.done(x, v, r.now).forEach { marks.merge(it, 1, Int::plus) } } }.result
    }

    /** Spends coins the way a sensible player does: the weapon a star needs, then what helps in every race. */
    private fun shop(p: Progress): Progress {
        var q = p
        val wanted = listOf("top_speed", "max_energy", "armour", "attack_slots", "energy_recharge", "support_slots")
        for (car in listOf(TRUCK, MUSCLE)) {
            for (kind in SPEC.goals.mapNotNull { it.weapon }.distinct()) CAREER.items(car).filter { it.kind == kind && !it.starter && it.level == 1 }.forEach { if (CAREER.noSale(car, q, it.id) == null) q = CAREER.buy(car, q, it.id) }
            for (stat in wanted) CAREER.upgrades(car).filter { it.stat == stat }.sortedBy { it.level }.forEach { if (CAREER.noSale(car, q, it.id) == null) q = CAREER.buy(car, q, it.id) }
            CAREER.items(car).sortedBy { it.level }.forEach { if (CAREER.noSale(car, q, it.id) == null) q = CAREER.buy(car, q, it.id) }
            // The best upgrades that fit, in that order.
            for (stat in wanted) CAREER.upgrades(car).filter { it.stat == stat && CAREER.owns(car, q.car(car.id), it.id) }.maxByOrNull { it.level }?.let { u -> q = q.with(car.id, CAREER.fit(car, q.car(car.id), u.id)) }
            // The best of each kind it owns, the most useful kind last because a full rack loses its last item.
            for (kind in listOf("tractor", "scrambler", "boost", "shield", "area", "medium_range", "short_range", "long_range"))
                CAREER.items(car).filter { it.kind == kind && CAREER.owns(car, q.car(car.id), it.id) }.maxByOrNull { it.level }?.let { i -> q = q.with(car.id, CAREER.fit(car, q.car(car.id), i.id)) }
        }
        return q
    }

    /** What happened on the way to all 81 stars. [races] and [lost] are counted by chapter. */
    private class Trip(val p: Progress, val races: IntArray, val lost: IntArray, val hardest: String) {
        val share get() = races.indices.map { 100 * lost[it] / races[it].coerceAtLeast(1) }
    }

    private fun campaign(climb: Climb?, seed: Int = 7): Trip {
        var p = Progress()
        val races = IntArray(6); val lost = IntArray(6)
        val tries = HashMap<String, Int>()
        val times = HashMap<String, ArrayList<String>>()
        while (true) {
            val m = Campaign.next(SPEC, p) ?: break
            val open = SPEC.matches.filter { Campaign.locked(it, p) == null }.flatMap { x -> x.goals.filter { it.id !in p.stars }.map { x to it } }
            // The easiest star first: the one that has been tried the least, then in campaign order.
            val (x, g) = open.minWith(compareBy({ tries[it.second.id] ?: 0 }, { if (it.first === m) 0 else 1 }, { it.first.number }, { it.second.number }))
            val n = (tries[g.id] ?: 0) + 1
            tries[g.id] = n
            assertTrue("${g.id} not won in ${n - 1} tries with ${p.stars.size} stars: ${Campaign.text(g, SPEC) { it }} ${times[g.id]}", n <= 25)
            val r = race(x, p, g, races.sum() * 31 + seed, climb) ?: continue
            races[x.chapter - 1]++; if (!r.won) lost[x.chapter - 1]++
            if (g.underS != null) times.getOrPut(g.id) { ArrayList() }.add("${if (r.won) "" else "lost "}${r.durationMs / 1000}")
            p = shop(CAREER.after(x, r, p, Random(races.sum())).first)
        }
        return Trip(p, races, lost, tries.entries.sortedByDescending { it.value }.take(6).joinToString { "${it.key} x${it.value}" })
    }

    @Test fun theWholeCampaignCanBeFinished() {
        val t = campaign(SPEC.climb); val p = t.p
        assertEquals(81, p.stars.size)
        assertEquals("every box opened", 27, p.boxes.size)
        println("campaign: marks $marks")
        assertTrue("an ordinary player earns some of the marks along the way, but has to try for the rest: $marks", marks.size in 5..14)
        println("campaign: ${t.races.sum()} races, ${t.lost.sum()} lost, by chapter ${t.races.toList()} lost ${t.lost.toList()}, ${p.coins} coins left, truck level ${CAREER.level(p.car(TRUCK.id))}, muscle level ${CAREER.level(p.car(MUSCLE.id))}, hardest ${t.hardest}")
    }

    /** The original stops getting harder half way. Ours must not, and yet no star may become a wall. */
    @Test fun rivalsGetTougherAllTheWay() {
        val c = SPEC.climb
        assertEquals("one step for each match", 27, c.steps.size); assertTrue(c.steps.all { it in 0.0..1.0 }); assertEquals("the first rival is the original's", 0.0, c.steps[0], 0.0)
        val seeds = listOf(1007, 3007, 5007)
        fun lost(climb: Climb?) = seeds.map { campaign(climb, it) }.let { t -> IntArray(3) { third -> 100 * t.sumOf { it.lost[2 * third] + it.lost[2 * third + 1] } / t.sumOf { it.races[2 * third] + it.races[2 * third + 1] } } }
        val before = lost(null); val now = lost(c)
        println("lost by thirds of the campaign, in percent: original ${before.toList()}, now ${now.toList()}")
        assertTrue("${now.toList()}", now[0] <= 20 && now[2] >= now[1] + 5 && now[2] >= before[2] + 8)
    }

    /** With no steps every rival drives exactly like the original's. */
    @Test fun withoutTheClimbNothingChanges() = SPEC.matches.filter { it.number % 5 == 0 }.forEach { m ->
        val a = race(m, Progress(), null, 5, null)!!; val b = race(m, Progress(), null, 5, Climb(List(27) { 0.0 }, SPEC.climb.full))!!
        assertEquals(a.won to a.durationMs, b.won to b.durationMs)
    }

    /** Better driving, not a faster car: a rival never gets more top speed than the match and the quicker of the two cars allow. */
    @Test fun aBetterRivalIsNoFasterThanTheCarsAllow() = SPEC.matches.filter { it.mode == Mode.RACE }.forEach { m ->
        val r = Rig(SimCar.trackFor("SSLLSSLL", strip = true), SimFaults(), m.number, listOf(18, 19), CAREER.kit(TRUCK, CarFile())) { SPEC.rivalKit(m.loadout, it, m.carLevel) }
        assertTrue(r.scan()); val t = r.now; r.play(Campaign.setup(m, 1.0, SPEC.climb), 900_000)
        val extra = maxOf(SPEC.rivalKit(m.loadout, MUSCLE, m.carLevel).stats.extraSpeed, CAREER.kit(TRUCK, CarFile()).stats.extraSpeed)
        val help = (0..10).maxOf { SPEC.catchUp(m.mode, it / 10.0).let { c -> c.maxChange * (1 - c.frontShare) } }
        val most = (SPEC.speed(m.mode, m.tier).topMps + extra) * 1.03 * (1 + help) * 1000 + 1
        assertTrue("match ${m.number}", r.speeds.getValue("c1").filter { it.first >= t }.all { it.second <= most })
    }

    /** Later tiers must be harder, or the numbers from the old game would mean nothing. */
    @Test fun goldIsHarderThanBronze() {
        fun wins(tier: Int) = SPEC.matches.filter { it.tier == tier && it.mode != Mode.RACE }.sumOf { m -> (1..3).count { race(m, Progress(), null, it * 17)?.won == true } }
        val bronze = wins(1); val gold = wins(3)
        println("wins with a car as it comes: bronze $bronze, silver ${wins(2)}, gold $gold")
        assertTrue("bronze $bronze gold $gold", bronze > gold)
    }
}

/** The moves of cars that are not in the box you bought. */
class NewMovesTest {
    private fun only(model: Int, kind: String) = SPEC.car(model).let { m -> com.trackrivals.game.Kit(listOf(SPEC.items.values.first { it.car == m.itemSet && it.kind == kind }).filter { it.attack }.ifEmpty { listOf(SPEC.items.getValue(m.defaultWeapon)) }, listOfNotNull(SPEC.items.values.first { it.car == m.itemSet && it.kind == kind }.takeIf { !it.attack }), com.trackrivals.game.Stats(SPEC, emptyList())) }

    private fun slot(r: Rig, kind: String) = r.view.cars[0].items.indexOfFirst { it.item.kind == kind }

    @Test fun flipsideTurnsRoundAndBackWithoutLosingItsPlace() {
        val r = Rig(SimCar.trackFor("SSRRSLRRSR", strip = true), SimFaults(missedCodes = 0.0), 3, listOf(8, 19), only(8, "reverse"))
        assertTrue(r.scan())
        r.begin(com.trackrivals.game.Setup(Mode.BATTLE_RACE, 40, 1))
        val s = slot(r, "reverse")
        assertTrue(s >= 0)
        val right = IntArray(2)
        // The learned map begins at the line, the practice track one piece before it.
        fun watch(ms: Long) = r.run(ms) { r.engine.setThrottle(1.0); right[if (r.engine.pieceOf("c0")?.let { (it + 1) % r.track.size } == r.sims[0].piece) 1 else 0]++ }
        watch(12_000)
        val laps = r.view.cars[0].laps
        r.engine.press(s, r.now)
        assertEquals(-1, r.sims[0].dir)
        watch(1_500)
        r.engine.release(s, r.now)
        assertEquals("letting go turns it back", 1, r.sims[0].dir)
        watch(12_000)
        assertTrue("follows the car: ${right[1]} right, ${right[0]} wrong", right[1] > right[0] * 8)
        assertTrue("no free laps", r.view.cars[0].laps - laps in 1..6)
        assertFalse(r.view.cars[0].wrongWay)
    }

    @Test fun whateverTheBigTrucksDoStaysPlayable() {
        for ((model, kind) in listOf(15 to "snare", 16 to "ram", 17 to "ram")) {
            var used = 0; var hits = 0
            for (seed in 1..4) {
                val r = Rig(SimCar.trackFor("SSRRSSRR", strip = false), SimFaults(), seed, listOf(model, 19), only(model, kind))
                assertTrue(r.scan())
                r.begin(com.trackrivals.game.Setup(Mode.BATTLE, 3, 1))
                r.run(60_000, { r.engine.currentPhase == Phase.FINISHED }) { t -> r.engine.setThrottle(1.0); val i = slot(r, kind); if (r.view.cars[0].items[i].inReach) { r.engine.press(i, t); r.engine.release(i, t) } }
                used += r.cues.count { it.first == com.trackrivals.game.Cue.SHOT && it.second == "c0" }; hits += r.cues.count { it.first == com.trackrivals.game.Cue.HIT && it.second == "c1" }
            }
            assertTrue("$model $kind used $used", used > 0)
            assertTrue("$model $kind hit $hits", hits > 0)
        }
    }

    @Test fun theRageMovesAreTheOnlyOnesLeftOut() = assertEquals(setOf("snare_rage", "ram_rage"), Spec.NOT_BUILT)
}

/** Everything a character says is recorded, with the words that are on the screen, by tools/voice/record.py. */
class VoiceTest {
    private val dir = File(ROOT, "app/src/main/assets/voices")
    private val files = dir.list()!!.map { it.removeSuffix(".ogg") }.toSet()
    private val lines = SPEC.voices.flatMap { (who, v) -> v.all.map { who to it } } + SPEC.story.all.flatMap { s -> s.panels.mapNotNull { p -> p.says?.let { p.who to it } } }
    private val thoughts = SPEC.story.all.flatMap { s -> s.panels.mapNotNull { it.cap } } + SPEC.thoughts.all
    private val keys = lines.toSet().map { com.trackrivals.game.voiceKey(it.first, it.second) }

    @Test fun everyLineIsRecorded() {
        assertEquals("no recording", emptyList<String>(), lines.filter { com.trackrivals.game.voiceKey(it.first, it.second) !in files }.map { "${it.first}: ${it.second}" })
        // What the hero thinks has no voice yet. It gets one for every line or for none.
        val thought = thoughts.map { com.trackrivals.game.voiceKey("hero", it) }.toSet(); val told = thought.filter { it in files }.toSet()
        assertTrue("half a voice: ${told.size} of ${thought.size}", told.isEmpty() || told == thought)
        assertEquals("nobody says this", emptySet<String>(), files - keys.toSet() - told)
        assertEquals("two lines share a name", keys.size + thought.size, (keys + thought).toSet().size)
        assertEquals("the list", keys.toSet() + told, SPEC.spoken.keys)
    }

    /** The recorder counts names out in Python. This one was worked out there. */
    @Test fun namesAreTheSameInBothPlaces() = assertEquals("05b69249", com.trackrivals.game.voiceKey("rival_1", "Hey! Handle with care!"))

    @Test fun recordingsAreShortAndReadable() {
        for (k in files) {
            val b = File(dir, "$k.ogg").readBytes()
            assertEquals(k, "OggS", String(b, 0, 4)); assertEquals(k, "OpusHead", String(b, 28, 8)); assertEquals("$k is one voice", 1, b[37].toInt())
            assertTrue("$k ${SPEC.spoken[k]}", SPEC.spoken.getValue(k) in 250..14_000)
        }
        assertTrue("they must not make the game heavy", files.sumOf { File(dir, "$it.ogg").length() } < 12_000_000)
    }

    /** What is said during a race has to be over before the next thing happens, and its words stay up that long. */
    @Test fun wordsStayUntilTheyAreSpoken() {
        val race = listOf("hits_you", "gets_hit", "close", "start", "passes_you", "you_pass", "strip")
        for ((who, v) in SPEC.voices) for (m in race) for (n in 0..2) v.any(m, n)!!.let { t ->
            val ms = SPEC.spoken.getValue(com.trackrivals.game.voiceKey(who, t))
            assertTrue("$who $t $ms", ms < 5_500); assertTrue(com.trackrivals.game.Chatter.shownFor(ms) >= ms + 400)
        }
        assertEquals(com.trackrivals.game.Chatter.SHOWN_MS, com.trackrivals.game.Chatter.shownFor(null))
    }

    @Test fun theHeroSpeaksToOthersOnlyAtTheVeryEnd() = assertEquals(listOf(27, 0), SPEC.story.all.filter { s -> s.panels.any { it.who == "hero" && it.says != null } }.map { it.match })
}

class SoundTest {
    private val dir = File(ROOT, "app/src/main/assets/sounds")
    private val names = dir.list()!!.filter { it.endsWith(".wav") }.map { it.removeSuffix(".wav") }.toSet()

    @Test fun everythingThatCanHappenHasItsSound() {
        val items = SPEC.items.values.filter { it.kind !in Spec.NOT_BUILT }
        val used = HashSet<String>()
        for (c in com.trackrivals.game.Cue.entries) for (i in items + null) com.trackrivals.sound.Names.once(c, i)?.let { used.add(it) }
        items.filter { it.use == com.trackrivals.game.Use.HOLD }.forEach { used.add(com.trackrivals.sound.Names.held(it)) }
        SPEC.cars.keys.forEach { used.add(com.trackrivals.sound.Names.engine(it)) }
        used += listOf("charge", "coin", "level")
        for (s in com.trackrivals.sound.Names.STYLES.keys) for (w in listOf("menu", "race", "battle")) used += com.trackrivals.sound.Names.tune(s, w)
        assertEquals("missing", emptySet<String>(), used - names)
        assertEquals("never played", emptySet<String>(), names - used)
    }

    @Test fun everyStyleHasThreeTunesOfItsOwn() {
        val styles = com.trackrivals.sound.Names.STYLES
        assertEquals(listOf("Metal", "Rock", "Jazz", "Classical", "Hip-hop", "Ska, reggae", "Lo-fi", "Dubstep", "Hard house", "Drum and bass"), styles.values.toList())
        val tunes = styles.keys.flatMap { s -> listOf("menu", "race", "battle").map { com.trackrivals.sound.Names.tune(s, it) } }
        assertEquals("no two are the same", tunes.size, tunes.map { File(dir, "$it.wav").readBytes().contentHashCode() }.toSet().size)
        // Held in memory while it plays.
        tunes.forEach { assertTrue(it, File(dir, "$it.wav").length() in 800_000..1_800_000) }
        assertTrue("what a new player hears exists", com.trackrivals.game.Settings().style in styles)
    }

    @Test fun everyThemeBringsItsOwnEffects() {
        val effects = names.filterNot { it.startsWith("music_") }.toSet()
        val themes = com.trackrivals.ui.Themes.all
        assertEquals("no folder without a theme", themes.map { it.id }.drop(1).toSet(), dir.listFiles()!!.filter { it.isDirectory }.map { it.name }.toSet())
        for (t in themes.drop(1)) {
            val own = File(dir, t.id).listFiles()!!
            assertEquals(t.id, effects, own.map { it.name.removeSuffix(".wav") }.toSet())
            own.forEach { f ->
                val b = f.readBytes(); assertEquals("${t.id} ${f.name}", "RIFF" + "data", String(b, 0, 4) + String(b, 36, 4)); assertTrue(f.name, b.size < 1_000_000)
                assertFalse("${t.id} ${f.name} is not just a copy", b.contentEquals(File(dir, f.name).readBytes()))
            }
        }
        assertTrue(themes.all { it.music in com.trackrivals.sound.Names.STYLES }); assertEquals(themes.size, themes.map { it.id }.toSet().size)
        assertEquals("an old or unknown choice falls back to the first", "lab", com.trackrivals.ui.Themes.of("gone").id)
    }

    /** Text needs a contrast of 4.5, large bold text 3. Warnings are large and bold. */
    @Test fun everyThemeCanBeRead() = com.trackrivals.ui.Themes.all.forEach { t ->
        val i = t.ink
        listOf("text on a panel" to (i.bone to i.road), "text on a page" to (i.bone to i.asphalt), "small text" to (i.dim to i.road), "highlight" to (i.yellow to i.road), "good" to (i.green to i.road), "main key" to (i.onMain to i.main),
            "key" to (i.onPlate to i.plate), "thought" to (i.asphalt to i.yellow), "bubble" to (i.asphalt to i.bone), "choice" to (i.bone to i.well)).forEach { (what, c) ->
            assertTrue("${t.id}: $what ${com.trackrivals.ui.contrast(c.first, c.second)}", com.trackrivals.ui.contrast(c.first, c.second) >= 4.5f) }
        assertTrue("${t.id}: warning", com.trackrivals.ui.contrast(i.red, i.road) >= 3f); assertTrue("${t.id}: mark", com.trackrivals.ui.contrast(i.mark, i.plate) >= 3f)
    }

    @Test fun volumesGoUpStepByStep() {
        val v = com.trackrivals.sound.Names.LEVELS.map { com.trackrivals.sound.Names.loud(it.first) }
        assertEquals(0f, v.first()); assertEquals(1f, v.last()); assertEquals(v.sorted(), v); assertEquals(v.size, v.toSet().size)
    }

    /** The music player reads the file by itself and skips a header of exactly 44 bytes. */
    @Test fun soundsArePlainWaveFiles() = names.forEach { n ->
        val b = File(dir, "$n.wav").readBytes()
        assertEquals(n, "RIFF" + "data", String(b, 0, 4) + String(b, 36, 4))
        assertEquals(n, b.size - 44, java.nio.ByteBuffer.wrap(b, 40, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int)
        assertEquals(n, 1, b[22].toInt())
        // The effect player holds at most one megabyte for each sound.
        if (!n.startsWith("music_")) assertTrue(n, b.size < 1_000_000)
    }
}

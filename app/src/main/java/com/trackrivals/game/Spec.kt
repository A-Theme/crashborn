package com.trackrivals.game

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class Mode(val key: String, val label: String, val weapons: Boolean, val byLaps: Boolean, val blurb: String) {
    RACE("race", "Race", false, true, "First to finish the laps wins. No weapons."),
    BATTLE_RACE("battle_race", "Battle Race", true, true, "First to finish the laps wins. Weapons are on."),
    BATTLE("battle", "Battle", true, false, "First to the set number of knockouts wins."),
    /** Not from the old game, so the campaign never asks for it. Its numbers are in data/derby.json. */
    DERBY("derby", "Derby", false, false, "Ram the others until their cars break. The last one running wins.");

    companion object { fun of(key: String) = entries.first { it.key == key } }
}

enum class Shape { SELF, BOX, CONE, CIRCLE, TRACK_AHEAD }
enum class Use { TAP, HOLD, CHARGE }

/** One weapon or gadget. Distances in metres, times in seconds, energy in points. */
class Item(
    val id: String, val car: String, val kind: String, val starter: Boolean, val attack: Boolean, val level: Int, val use: Use,
    val shape: Shape, val reach: Double, val halfWidth: Double, val coneRad: Double, val behind: Boolean, val minReach: Double, val singleTarget: Boolean,
    val damage: Double, val damagePerS: Double, val damagePerChargedS: Double, val splashDamage: Double, val splashRadius: Double, val farFactor: Double,
    val energyCost: Double, val energyPerS: Double, val chargeEnergyPerS: Double, val rechargeDelayS: Double,
    val cooldownS: Double, val cooldownMaxS: Double, val chargeLimitS: Double, val heatUp: Double, val coolDown: Double, val overheatCool: Double,
    val disabledS: Double, val disabledSpeed: Double, val pull: Double, val boost: Double, val brake: Double,
    val shieldBlocks: Double, val shieldReflects: Double, val cost: Int?,
) {
    /** The name key in characters.json: starter items have their own names. */
    val nameKey get() = if (!starter) kind else if (attack) "starter" else "starter_gadget"
}

/** @param works false: listed in the old game's data but switched off there, so this game does not sell it either */
class Upgrade(val id: String, val car: String, val stat: String, val level: Int, val percent: Boolean, val value: Double, val slots: Int, val works: Boolean, val cost: Int?)

class CarModel(
    val id: String, val byte: Int?, val bigTruck: Boolean, val inCampaign: Boolean, val itemSet: String, val lengthM: Double, val widthM: Double,
    val defaultWeapon: String, val defaultGadget: String, val starterWeapon: String, val starterGadget: String,
    val weaponSlots: IntRange = 1..3, val gadgetSlots: IntRange = 1..3,
)

class Loadout(val id: String, val attack: Map<String, List<String>>, val support: Map<String, List<String>>, val upgrades: Map<String, List<String>>)

class Traits(val aggressive: String, val evasive: String, val skilled: String, val speedy: String, val weapons: String, val gadgets: String, val strip: String = "never_use")

/** How a rival handles one kind of item. [aimScale] above 1: it thinks the item reaches further than it does, and wastes shots. */
class ItemStyle(val pauseS: Double, val pauseVariesS: Double, val minUseS: Double, val aimScale: Double, val reactS: Pair<Double, Double>) {
    /** The same habits, but quicker and with fewer wasted shots. */
    fun sharper(e: Edge): ItemStyle {
        val k = 1 - e.weapons
        return ItemStyle(pauseS * k, pauseVariesS * k, minUseS, if (aimScale > 1) 1 + (aimScale - 1) * (1 - e.aim) else aimScale, reactS.first * k to reactS.second * k)
    }
}
/** How much better than in the original a rival drives in one match. Everything 0 is exactly the original's rival. See data/climb.json for each. */
class Edge(
    val pace: Double = 0.0, val reaction: Double = 0.0, val weapons: Double = 0.0, val aim: Double = 0.0, val firstShot: Double = 0.0, val evade: Double = 0.0, val line: Double = 0.0, val noWaiting: Double = 0.0,
    val speed: Double = 0.0, val power: Double = 0.0,
) {
    operator fun times(k: Double) = Edge(pace * k, reaction * k, weapons * k, aim * k, firstShot * k, evade * k, line * k, noWaiting * k, speed * k, power * k)
    companion object { val NONE = Edge() }
}
/** How rivals get better as the campaign goes on. My own design, kept apart from the original's values. @param steps for each match, how much of [full] its rival has */
class Climb(val steps: List<Double>, val full: Edge) {
    fun at(match: Int) = full * steps.getOrElse(match - 1) { 0.0 }
}
/** Chances per ten seconds that a rival goes for the strip or keeps away. [timesIt]: it also crosses on purpose when you are beside it. */
class StripStyle(val goForIt: Double, val keepAway: Double, val timesIt: Boolean)
class Range(val min: Int, val max: Int)

/** What a rival says, by moment. Before the start and after the end there is one line for each tier. */
class Voice(private val lines: Map<String, List<String>>) {
    fun of(moment: String, tier: Int) = lines[moment]?.let { it.getOrNull(tier - 1) ?: it.lastOrNull() }
    fun any(moment: String, n: Int) = lines[moment]?.let { it[n % it.size] }
    val moments get() = lines.keys
    val all get() = lines.values.flatten()
}

class Match(
    val number: Int, val rival: String, val tier: Int, val mode: Mode, val target: Int, val starsNeeded: Int, val chapter: Int,
    val carLevel: Int, val loadout: String, val traits: Traits, val goals: List<Goal>, val preferredCar: String, val prizeBox: String,
)

class Goal(
    val id: String, val match: Int, val number: Int, val win: Mode, val track: String?, val underS: Int?,
    val youDrive: String?, val rivalDrives: String?, val weapon: String?, val coins: Int,
)

class Layout(val id: String, val name: String, val shape: String, val curves: Int, val straights: Int)
/** A track to build. Numbers in [raised], [strip] and [rails] count the letters of [shape], which begins at the start piece. */
class Blueprint(val id: String, val name: String, val shape: String, val curves: Int, val straights: Int, val raised: Set<Int>, val strip: Int, val rails: Set<Int>, val risers: Int, val long: Double, val wide: Double, val bothBoxes: Boolean, val campaign: Boolean)
/** @param file what you learn by winning in each tier @param face where the face is, once there is a painted picture */
class Rival(val id: String, val name: String, val who: String, val line: String, val colour: String, val file: List<String>, val face: Crop?)
class SpeedRule(val topMps: Double, val accel: Double, val curve: List<Pair<Double, Double>>)
class CatchUp(val on: Boolean, val maxChange: Double, val frontShare: Double, val fullAtM: Double, val noneAtM: Double)
class StripRule(val lengthM: Double, val halfWidthM: Double, val cooldownMs: Long, val protectedMs: Long, val countsAsKnockout: Boolean, val name: String)

/** Every rule and number in the game, read from the same files that docs/SPEC.md is built from. */
class Spec(read: (String) -> String) {
    private val load = { n: String -> JSONObject(read(n)) }
    private val rulesJson = load("rules.json")
    private val people = load("characters.json")
    private val carsJson = load("cars.json")

    val items: Map<String, Item> = load("weapons.json").getJSONArray("items").objects().map(::item).associateBy { it.id }
    val upgrades: Map<String, Upgrade> = load("upgrades.json").getJSONArray("upgrades").objects().map {
        Upgrade(it.getString("id"), it.getString("car"), it.getString("stat"), it.getInt("level"), it.getString("how") == "percent", it.getDouble("value"), it.optInt("slots", 1), it.optBoolean("worked_in_old_app", true),
            if (it.isNull("cost")) null else it.getInt("cost"))
    }.associateBy { it.id }

    val cars: Map<String, CarModel> = carsJson.getJSONArray("cars").objects().map {
        val d = it.getJSONObject("dimensions_m")
        fun room(k: String) = it.getJSONObject("slots").getJSONObject(k).let { s -> s.getInt("start")..s.getInt("max") }
        CarModel(it.getString("id"), it.getInt("model_byte"), it.getString("class") == "big_truck", it.getBoolean("in_campaign"), it.getString("item_set"), d.getDouble("length"), d.getDouble("width"),
            it.getString("default_weapon"), it.getString("default_gadget"), it.getString("starter_weapon"), it.getString("starter_gadget"), room("attack"), room("support"))
    }.associateBy { it.id }

    /** A car that answers with a number nobody knows still races, with the first-generation weapons. */
    val unknownCar: CarModel = cars.getValue("car_model_01").let {
        CarModel("car_unknown", null, false, true, it.itemSet, it.lengthM, it.widthM, it.defaultWeapon, it.defaultGadget, it.starterWeapon, it.starterGadget)
    }
    private val byByte = cars.values.associateBy { it.byte }
    fun car(byte: Int?): CarModel = byByte[byte] ?: unknownCar

    private val shared = carsJson.getJSONObject("shared")
    val maxEnergy = shared.getDouble("max_energy")
    val rechargePerS = shared.getDouble("energy_recharge_per_s")
    val minEnergyToFire = shared.getDouble("min_energy_to_fire")
    val knockedOutMs = (shared.getDouble("knocked_out_s") * 1000).toLong()
    val minSpeedMps = shared.getDouble("min_speed_mps")
    private val slotsAtStart = shared.getInt("upgrade_slots_at_start")
    private val slotsPerLevel = shared.getInt("extra_upgrade_slots_per_level")
    /** Room for upgrades: a level 3 upgrade takes three of these. */
    fun upgradeRoom(carLevel: Int) = slotsAtStart + slotsPerLevel * carLevel
    /** Experience needed for level 1, 2, 3 and so on. */
    val xpForLevel: List<Int> = carsJson.getJSONObject("xp_for_level").let { o -> (1..o.length()).map { o.getInt("$it") } }
    fun levelOf(xp: Int) = xpForLevel.count { xp >= it }

    private fun byLevel(key: String) = rulesJson.getJSONObject(key).let { o -> listOf("win", "lose").associateWith { k -> o.getJSONArray(k).objects().map { it.getInt("up_to_car_level") to Range(it.getInt("min"), it.getInt("max")) } } }
    private val coinTable = byLevel("match_coins_one_opponent")
    private val xpTable = byLevel("match_xp_one_opponent")
    fun matchCoins(won: Boolean, carLevel: Int) = coinTable.getValue(if (won) "win" else "lose").first { carLevel <= it.first }.second
    fun matchXp(won: Boolean, carLevel: Int) = xpTable.getValue(if (won) "win" else "lose").first { carLevel <= it.first }.second

    val loadouts: Map<String, Loadout> = load("loadouts.json").getJSONArray("loadouts").objects().map { l ->
        val by = l.getJSONObject("by_car")
        fun part(k: String) = by.keys().asSequence().associateWith { c -> by.getJSONObject(c).getJSONArray(k).strings() }
        Loadout(l.getString("id"), part("attack"), part("support"), part("upgrades"))
    }.associateBy { it.id }

    private val layoutNames = people.getJSONObject("layouts")
    val layouts: List<Layout> = load("tracks.json").getJSONArray("layouts").objects().map {
        Layout(it.getString("id"), layoutNames.getString(it.getString("id")), it.getString("shape"), it.getInt("curves"), it.getInt("straights_besides_start"))
    }

    val shapes: List<Blueprint> = load("shapes.json").getJSONArray("shapes").objects().map {
        fun ints(k: String) = it.getJSONArray(k).let { a -> (0 until a.length()).map(a::getInt).toSet() }
        val size = it.getJSONArray("size_m")
        Blueprint(it.getString("id"), it.getString("name"), it.getString("shape"), it.getInt("curves"), it.getInt("straights"), ints("raised"), it.getInt("strip"), ints("rails"), it.getInt("risers"),
            size.getDouble(0), size.getDouble(1), it.getString("boxes") == "both", it.getBoolean("campaign"))
    }

    val goals: List<Goal>
    val matches: List<Match>

    init {
        val c = load("campaign.json")
        goals = c.getJSONArray("goals").objects().map {
            Goal(it.getString("id"), it.getInt("match"), it.getInt("goal"), Mode.of(it.getString("win")), it.text("track"), if (it.isNull("under_s")) null else it.getInt("under_s"),
                it.text("you_drive"), it.text("rival_drives"), it.text("weapon"), it.getInt("coins"))
        }
        val byMatch = goals.groupBy { it.match }
        matches = c.getJSONArray("matches").objects().map {
            val t = it.getJSONObject("traits")
            Match(it.getInt("match"), it.getString("rival"), it.getInt("tier"), Mode.of(it.getString("mode")), it.getInt("score_to_win"), it.getInt("unlock_total_stars"), it.getInt("chapter"),
                it.getInt("car_level"), it.getString("loadout"),
                Traits(t.getString("aggressive"), t.getString("evasive"), t.getString("skilled"), t.getString("speedy"), it.getString("weapon_style"), it.getString("gadget_style"), it.getString("strip_style")),
                byMatch.getValue(it.getInt("match")).sortedBy { g -> g.number }, it.getString("preferred_car"), it.getString("prize_box"))
        }.sortedBy { it.number }
    }

    val rivals: Map<String, Rival> = people.getJSONArray("rivals").objects()
        .map { Rival(it.getString("id"), it.getString("name"), it.getString("who"), it.getString("line"), it.getString("colour"), it.getJSONArray("file").strings(), if (it.has("face")) crop(it) else null) }.associateBy { it.id }

    val story: Story = load("story.json").let { o ->
        fun panels(s: JSONObject, at: String) = s.getJSONArray("panels").objects().map { p -> Frame(p.optString("at", at), p.getString("who"), p.optString("cut") == "face", p.optString("prop").ifEmpty { null }, p.optString("cap").ifEmpty { null }, p.optString("says").ifEmpty { null }, p.optString("car").ifEmpty { null }) }
        fun wall(n: Int, w: JSONObject) = Wall(n, w.optString("id", "sixteen"), w.getString("name"), w.getString("how"), w.getString("page"))
        Story(people.getJSONObject("hero").let { Hero(it.getString("name"), it.getString("who"), crop(it)) },
            o.getJSONArray("chapters").objects().map { Scene(it.getString("id"), it.getString("title"), panels(it, "home"), chapter = it.getInt("chapter")) },
            o.getJSONArray("scenes").objects().map { val n = it.getInt("match"); Scene("match_$n", it.getString("title"), panels(it, matches[n - 1].rival), match = n) },
            o.getJSONArray("rides").objects().map {
                Scene(it.getString("id"), it.getString("title"), panels(it, "home"), car = it.getString("car"), needs = Needs.valueOf(it.optString("needs", "driven").uppercase()), after = it.optInt("after"), newcomer = it.optInt("place"))
            },
            o.getJSONObject("epilogue").let { Scene(it.getString("id"), it.getString("title"), panels(it, "victory")) },
            o.getJSONArray("walls").objects().mapIndexed { i, w -> wall(i + 1, w) }, wall(16, o.getJSONObject("sixteen")))
    }

    val suggestedNames: Map<String, String> = people.getJSONArray("cars").objects().associate { it.getString("id") to it.getString("suggested_name") }
    /** Who a car belongs to in the story. It changes nothing about who may drive it. */
    val whose: Map<String, String> = people.getJSONArray("cars").objects().associate { it.getString("id") to it.getString("whose") }

    private val itemNames = people.getJSONObject("weapons")
    fun itemName(i: Item): String = derby.nameOf(i) ?: (itemNames.optJSONObject(i.car) ?: itemNames.getJSONObject("any_other_car")).optJSONArray(i.nameKey)?.optString(0)
        ?: itemNames.getJSONObject("any_other_car").optJSONArray(i.nameKey)?.optString(0) ?: i.kind.replace('_', ' ').replaceFirstChar { it.uppercase() }
    fun itemBlurb(i: Item): String = (itemNames.optJSONObject(i.car) ?: itemNames.getJSONObject("any_other_car")).optJSONArray(i.nameKey)?.optString(1)
        ?: itemNames.getJSONObject("any_other_car").optJSONArray(i.nameKey)?.optString(1) ?: ""

    private val upgradeNames = people.getJSONObject("upgrades")
    private fun kindOf(stat: String) = when (stat) {
        "weaponclass_aoe_energy_use" -> "area"; "weaponclass_deployed_energy_use" -> "mine"; "weaponclass_longrange_energy_use" -> "long_range"
        "weaponclass_mediumrange_energy_use" -> "medium_range"; "weaponclass_shortrange_energy_use" -> "short_range"
        else -> stat.substringBeforeLast('_')
    }
    private fun upgradeWords(u: Upgrade) = upgradeNames.optJSONArray(u.stat) ?: upgradeNames.getJSONArray(if (u.stat.endsWith("_energy_use")) "energy_use" else u.stat.substringAfterLast('_'))
    fun upgradeName(u: Upgrade): String = upgradeWords(u).getString(0).let { n ->
        if ("%s" !in n) n else n.format((itemNames.optJSONObject(u.car) ?: itemNames.getJSONObject("any_other_car")).optJSONArray(kindOf(u.stat))?.optString(0) ?: itemNames.getJSONObject("any_other_car").getJSONArray(kindOf(u.stat)).getString(0))
    }
    /** What it does, with the number from the spec. */
    fun upgradeText(u: Upgrade): String {
        fun n(v: Double) = if (v % 1.0 == 0.0) "%d".format(v.toInt()) else "%.2f".format(java.util.Locale.ROOT, v).trimEnd('0')
        val a = abs(u.value)
        val much = when {
            u.percent -> "${n(a)} %"
            u.stat == "top_speed" -> "${n(a * 100)} cm a second"
            u.stat.endsWith("_range") -> "${n(a * 100)} cm"
            u.stat == "energy_recharge" -> "${n(a)} a second"
            else -> n(a)
        }
        return "${upgradeWords(u).getString(1).replaceFirstChar { it.uppercase() }}: ${if (u.value < 0) "-" else "+"}$much"
    }
    /** What an item can do, in a few words and numbers. */
    fun itemFacts(i: Item): String {
        fun n(v: Double) = "%.2f".format(java.util.Locale.ROOT, v).trimEnd('0').trimEnd('.')
        return listOfNotNull(
            if (i.damage > 0) "${n(i.damage)} damage" else null,
            if (i.damagePerS > 0) "${n(i.damagePerS)} damage a second" else null,
            if (i.damagePerChargedS > 0) "${n(i.damagePerChargedS)} damage for each second charged" else null,
            if (i.splashDamage > 0) "${n(i.splashDamage)} to cars beside it" else null,
            if (i.boost > 0) "+${n(i.boost)} m a second" else null,
            if (i.shieldReflects > 0) "throws ${n(i.shieldReflects * 100)} % back" else null,
            if (i.shape != Shape.SELF && i.reach > 0) "reach ${n(i.reach)} m" else null,
        ).joinToString(", ")
    }

    val strip: StripRule = load("strip.json").getJSONObject("strip").let {
        val r = it.getJSONObject("reach")
        StripRule(r.getDouble("length_m"), r.getDouble("half_width_m"), (it.getDouble("cooldown_s") * 1000).toLong(), (it.getDouble("protected_after_hit_s") * 1000).toLong(),
            it.getBoolean("counts_as_knockout_in_battle"), people.getJSONObject("strip").getString("name"))
    }

    private val curves = rulesJson.getJSONObject("speed_curves").let { o ->
        o.keys().asSequence().associateWith { k -> o.getJSONObject(k).getJSONArray("nodes").objects().map { it.getDouble("x") to it.getDouble("y") } }
    }

    val derby = DerbyRule(load("derby.json")) { curves.getValue(it) }

    fun speed(mode: Mode, tier: Int): SpeedRule = if (mode == Mode.DERBY) derby.speeds.getValue(tier.coerceIn(1, 3)) else rulesJson.getJSONObject("speeds").getJSONObject(mode.key).getJSONObject("tier_$tier").let {
        SpeedRule(it.getDouble("top_speed_mps"), it.getDouble("accel_mps2"), curves.getValue(it.getString("curve")))
    }

    private class Step(val from: Double, val set: Map<String, Any>)
    private val catchUp = Mode.entries.filter { it != Mode.DERBY }.associateWith { m ->
        val c = rulesJson.getJSONObject("catch_up").getJSONObject(m.key)
        val d = c.getJSONObject("default")
        val steps = c.getJSONArray("by_race_progress").objects().map { s ->
            Step(if (s.has("laps_percent")) s.getDouble("laps_percent") else s.getDouble("kills_percent"), s.getJSONArray("adjustments").objects().associate { it.getString("variable") to it.get("value") })
        }
        d to steps
    }

    /** How strongly cars are held together, which loosens or tightens as the match goes on. */
    fun catchUp(mode: Mode, progress: Double): CatchUp {
        val (d, steps) = catchUp.getValue(mode)
        val now = HashMap<String, Any>()
        d.keys().forEach { now[it] = d.get(it) }
        steps.filter { progress >= it.from }.forEach { now.putAll(it.set) }
        fun num(k: String) = (now[k] as Number).toDouble()
        return CatchUp(now["positive_enabled"] == true, num("max_rel_speed_change"), num("speed_change_to_front_percent"), num("dist_at_max_speed_change"), num("dist_at_min_speed_change"))
    }

    val minReactionS: Map<String, Double> = rulesJson.getJSONObject("rival_traits").getJSONObject("skilled").let { o -> o.keys().asSequence().associateWith { o.getJSONObject(it).getDouble("min_reaction_time") } }
    val firstShotS: Map<String, Pair<Double, Double>> = rulesJson.getJSONObject("rival_traits").getJSONObject("aggressive").let { o ->
        o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { it.getDouble("min_item_use_cooldown_at_game_start") to it.getDouble("max_item_use_cooldown_at_game_start") } }
    }

    /** How fast a rival drives when it is not chasing anyone, or null for as fast as the match allows. */
    val cruiseMps: Map<String, Double> = rulesJson.getJSONObject("cruise_mps").let { o -> o.keys().asSequence().filter { !o.isNull(it) }.associateWith { o.getDouble(it) } }
    private fun trait(group: String, field: String) = rulesJson.getJSONObject("rival_traits").getJSONObject(group).let { o -> o.keys().asSequence().associateWith { o.getJSONObject(it).get(field) } }
    /** How close a rival gets in a battle, as a share of its longest reach. */
    val followShare = trait("aggressive", "range_to_follow_distance_factor").mapValues { (it.value as Number).toDouble() }
    val evade = trait("evasive", "evasion_penalty").mapValues { (it.value as Number).toDouble() }
    val brakes = trait("skilled", "planner_can_use_pedal_brake").mapValues { it.value == true }
    /** Turning round costs a clumsy driver so much that it never does. */
    val turnsRound = trait("skilled", "planner_one_eighty_flat_cost").mapValues { (it.value as Number).toDouble() < 100 }

    private val styles: Map<String, Map<String, ItemStyle>> = rulesJson.getJSONObject("item_styles").let { o ->
        o.keys().asSequence().associateWith { s ->
            val by = o.getJSONObject(s)
            by.keys().asSequence().associateWith { k -> by.getJSONObject(k).let { ItemStyle(it.getDouble("pause_s"), it.getDouble("pause_varies_s"), it.getDouble("min_use_s"), it.getDouble("aim_scale"), it.getJSONArray("react_s").let { r -> r.getDouble(0) to r.getDouble(1) }) } }
        }
    }

    /** The timing for this kind of item, or null if the style never uses it or the spec has no record for the kind. */
    fun style(name: String, i: Item): ItemStyle? = styles[name]?.get(when (i.kind) {
        "long_range" -> if (i.use == Use.CHARGE) "long_range_charged" else "long_range"
        "snare", "ram" -> "short_range"                     // estimated: big trucks were never rivals, so nothing is recorded for them
        else -> i.kind
    })

    val climb: Climb = load("climb.json").let { o ->
        val f = o.getJSONObject("full")
        Climb(o.getJSONArray("steps").let { a -> (0 until a.length()).map { a.getDouble(it) } }, Edge(f.getDouble("pace"), f.getDouble("reaction"), f.getDouble("weapons"), f.getDouble("aim"), f.getDouble("first_shot"), f.getDouble("evade"), f.getDouble("line"), f.getDouble("no_waiting"), f.getDouble("speed"), f.getDouble("power")))
    }

    val stripStyles: Map<String, StripStyle> = rulesJson.getJSONObject("strip_styles").let { o ->
        o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { StripStyle(it.getDouble("go_for_it"), it.getDouble("keep_away"), it.getBoolean("times_it")) } }
    }

    val voices: Map<String, Voice> = load("dialogue.json").getJSONObject("rivals").let { o ->
        o.keys().asSequence().associateWith { r -> o.getJSONObject(r).let { v -> Voice(v.keys().asSequence().associateWith { k -> v.getJSONArray(k).strings() }) } }
    }

    /** What the hero thinks about a race. Only the player sees it. */
    val thoughts: Voice = load("dialogue.json").getJSONObject("hero").let { o -> Voice(o.keys().asSequence().associateWith { o.getJSONArray(it).strings() }) }

    /** How long each recorded line is, in milliseconds, by its [voiceKey]. */
    val spoken: Map<String, Int> = load("voices.json").getJSONObject("lines").let { o -> o.keys().asSequence().associateWith { o.getInt(it) } }

    fun itemsFor(car: CarModel, attack: Boolean) = items.values.filter { it.car == car.itemSet && it.attack == attack && it.kind !in NOT_BUILT }

    /** What the player starts with: the car's own default weapon and gadget. */
    fun startKit(car: CarModel) = Kit(listOfNotNull(usable(car.defaultWeapon) ?: usable(car.starterWeapon)), listOfNotNull(usable(car.defaultGadget) ?: usable(car.starterGadget)), Stats(this, emptyList()))

    private fun usable(id: String) = items[id]?.takeIf { it.kind !in NOT_BUILT }

    /** A rival's weapons and upgrades for a car, filled in the order the spec lists them until the slots run out. */
    fun rivalKit(loadoutId: String, car: CarModel, level: Int): Kit {
        val l = loadouts.getValue(loadoutId)
        val key = if (car.id in l.attack) car.id else "car_model_01"
        var free = upgradeRoom(level)
        val fitted = l.upgrades.getValue(key).mapNotNull { upgrades[it] }.filter { it.works }.filter { u -> (u.slots <= free).also { if (it) free -= u.slots } }
        val stats = Stats(this, fitted)
        fun pick(ids: List<String>, n: Int) = ids.mapNotNull { usable(it) }.distinctBy { it.kind }.take(n)
        return Kit(pick(l.attack.getValue(key), stats.weaponSlots(car)), pick(l.support.getValue(key), stats.gadgetSlots(car)), stats)
    }

    companion object {
        /** The two rage moves of the big trucks. They run on a rage meter whose rules are not in the spec, and big trucks are not part of the campaign. */
        val NOT_BUILT = setOf("snare_rage", "ram_rage")

        private fun item(o: JSONObject): Item {
            val t = o.getJSONObject("targeter")
            val s = o.optJSONObject("splash_targeter")
            val c = o.optJSONObject("cooldown_data") ?: JSONObject()
            val d = o.optJSONObject("disables") ?: JSONObject()
            val shape = when (t.getString("type")) {
                "rectangle" -> Shape.BOX
                "cone" -> Shape.CONE
                "proximity" -> Shape.CIRCLE
                "forward_track_distance" -> Shape.TRACK_AHEAD
                else -> Shape.SELF
            }
            return Item(
                id = o.getString("id"), car = o.getString("car"), kind = o.getString("kind"), starter = o.optBoolean("starter"), attack = o.getString("bay") == "attack", level = o.getInt("level"),
                use = when (o.getString("interaction_style")) { "hold" -> Use.HOLD; "charge" -> Use.CHARGE; else -> Use.TAP },
                shape = shape, // A negative length points backwards.
                reach = abs(t.num(if (shape == Shape.CIRCLE) "radius" else if (shape == Shape.TRACK_AHEAD) "max_distance" else "length")), behind = t.num("length") < 0,
                halfWidth = t.num("half_width"), coneRad = t.num("theta"),
                minReach = t.num("reevaluation_min_distance", t.num("min_distance")), singleTarget = t.optBoolean("single_target"),
                damage = o.num("damage_per_target"), damagePerS = o.num("damage_per_target_per_s"), damagePerChargedS = o.num("damage_per_target_per_second_charged"),
                splashDamage = o.num("splash_damage_per_target"), splashRadius = s?.num("radius") ?: 0.0, farFactor = o.num("damage_multiplier_at_max_distance", 1.0),
                energyCost = o.num("base_energy_cost"), energyPerS = o.num("energy_use_per_s"), chargeEnergyPerS = o.num("energy_use_in_charge_mode_per_s"), rechargeDelayS = o.num("recharge_time_s"),
                cooldownS = if (c.has("recharge_time_s")) c.num("recharge_time_s") else c.num("cooldown_time_min_s"), cooldownMaxS = c.num("cooldown_time_max_s"), chargeLimitS = c.num("charge_limit_s", 3.0),
                heatUp = c.num("heatup_rate_pct"), coolDown = c.num("cooldown_rate_pct", 0.2), overheatCool = c.num("overheat_rate_pct", 0.15),
                disabledS = d.num("disabled_duration_s"), disabledSpeed = d.num("disabled_speed_max"), pull = o.num("tractor_beam_ratio"), boost = o.num("boost_speed_addition"), brake = o.num("deceleration"),
                shieldBlocks = o.num("shield_blocked_damage_percent"), shieldReflects = o.num("shield_reflected_damage_percent"),
                cost = if (o.isNull("cost")) null else o.getInt("cost"),
            )
        }

        private fun JSONObject.num(k: String, or: Double = 0.0) = if (has(k) && !isNull(k)) getDouble(k) else or
        private fun crop(o: JSONObject) = o.getJSONArray("face").let { Crop(it.getInt(0), it.getInt(1), it.getInt(2)) }
        private fun JSONObject.text(k: String) = if (isNull(k)) null else getString(k)
        private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
        private fun JSONArray.strings() = (0 until length()).map { getString(it) }
    }
}

/** What fitted upgrades add up to. */
class Stats(spec: Spec, fitted: List<Upgrade>) {
    private val best = fitted.groupBy { it.stat }.mapValues { (_, u) -> u.maxBy { it.level } }
    private fun plus(stat: String) = best[stat]?.takeIf { !it.percent }?.value ?: 0.0
    private fun times(stat: String) = 1 + (best[stat]?.takeIf { it.percent }?.value ?: 0.0) / 100

    val maxEnergy = (spec.maxEnergy + plus("max_energy") + plus("rival_energy_handicap")).coerceAtLeast(1.0)
    val rechargePerS = spec.rechargePerS + plus("energy_recharge")
    val damageTaken = times("armour").coerceIn(0.1, 1.0)
    val extraSpeed = plus("top_speed")
    fun weaponSlots(car: CarModel) = (car.weaponSlots.first + plus("attack_slots").toInt()).coerceAtMost(car.weaponSlots.last)
    fun gadgetSlots(car: CarModel) = (car.gadgetSlots.first + plus("support_slots").toInt()).coerceAtMost(car.gadgetSlots.last)
    fun damage(kind: String) = times("${kind}_damage")
    fun extraReach(kind: String) = plus("${kind}_range")
    fun cooldown(kind: String) = times("${kind}_cooldown").coerceAtLeast(0.01)
    /** Less energy per shot or second for one weapon class; the upgrade values are negative. */
    fun energyUse(kind: String) = plus(when (kind) {
        "area" -> "weaponclass_aoe_energy_use"
        "mine" -> "weaponclass_deployed_energy_use"
        else -> "weaponclass_${kind.replace("_", "")}_energy_use"
    })
}

class Kit(val attack: List<Item>, val support: List<Item>, val stats: Stats) { val items = attack + support }

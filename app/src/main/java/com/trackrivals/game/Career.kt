package com.trackrivals.game

import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/**
 * What one car model has earned and what is fitted to it. It belongs to the model and not to one car, so what you win with a
 * practice car is there for the real one too.
 * @param weapons,gadgets the fitted ones, in the order of their buttons
 */
data class CarFile(val xp: Int = 0, val owned: Set<String> = emptySet(), val weapons: List<String> = emptyList(), val gadgets: List<String> = emptyList(), val upgrades: List<String> = emptyList())

/**
 * Everything the player has earned.
 * @param boxes matches whose prize box is already open
 * @param seen parts of the story already told
 * @param marks the marks on the hero's chest: ids of walls
 * @param streak wins in a row
 * @param wonIn car models you have won with
 */
data class Progress(
    val stars: Set<String> = emptySet(), val coins: Int = 0, val cars: Map<String, CarFile> = emptyMap(), val boxes: Set<Int> = emptySet(),
    val seen: Set<String> = emptySet(), val marks: Set<String> = emptySet(), val met: Map<String, Met> = emptyMap(), val streak: Int = 0, val wonIn: Set<String> = emptySet(),
    /** Models of the real cars that have connected, in the order they came. */
    val here: List<String> = emptyList(),
) {
    fun car(model: String) = cars[model] ?: CarFile()
    fun with(model: String, f: CarFile) = copy(cars = cars + (model to f))
}

/** What was in a prize box: a weapon, gadget or upgrade, or coins if the car already has everything. */
class Prize(val item: Item? = null, val upgrade: Upgrade? = null, val coins: Int = 0)

/** Everything one match brought. */
class Award(val car: CarModel, val goals: List<Goal>, val coins: Int, val xp: Int, val levelBefore: Int, val levelNow: Int, val prize: Prize?, val opened: List<Match>, val marks: List<Wall> = emptyList()) {
    val total get() = coins + goals.sumOf { it.coins } + (prize?.coins ?: 0)
}

/** Coins, car levels, the workshop and prize boxes. Prices, levels and slots are the spec's; what is estimated says so. */
class Career(private val spec: Spec) {
    fun level(f: CarFile) = spec.levelOf(f.xp)

    /** A new car comes with a default and a starter item of each kind. */
    fun startItems(m: CarModel): List<Item> = listOf(m.defaultWeapon, m.starterWeapon, m.defaultGadget, m.starterGadget).mapNotNull { spec.items[it] }.filter { it.kind !in Spec.NOT_BUILT }.distinctBy { it.id }
    fun items(m: CarModel): List<Item> = spec.items.values.filter { it.car == m.itemSet && it.kind !in Spec.NOT_BUILT }
    fun upgrades(m: CarModel): List<Upgrade> = spec.upgrades.values.filter { sells(m, it) }
    private fun sells(m: CarModel, u: Upgrade) = u.car == m.itemSet && u.works && u.cost != null && !pointless(m, u)
    /** The old game also sold a rack for a fourth weapon, though no car can carry more than three. */
    private fun pointless(m: CarModel, u: Upgrade) = u.stat == "attack_slots" && u.value > m.weaponSlots.last - m.weaponSlots.first || u.stat == "support_slots" && u.value > m.gadgetSlots.last - m.gadgetSlots.first

    fun owns(m: CarModel, f: CarFile, id: String) = id in f.owned || startItems(m).any { it.id == id }

    fun room(f: CarFile) = spec.upgradeRoom(level(f))
    fun fitted(m: CarModel, f: CarFile): List<Upgrade> {
        var free = room(f)
        return f.upgrades.mapNotNull { spec.upgrades[it] }.filter { it.car == m.itemSet && it.works && it.id in f.owned }.distinctBy { it.stat }.filter { u -> (u.slots <= free).also { if (it) free -= u.slots } }
    }

    /** What the car drives with. The buttons follow the order in which you fitted things. */
    fun kit(m: CarModel, f: CarFile): Kit {
        val stats = Stats(spec, fitted(m, f))
        fun pick(ids: List<String>, attack: Boolean, n: Int) = ids.mapNotNull { spec.items[it] }.filter { it.car == m.itemSet && it.attack == attack && it.kind !in Spec.NOT_BUILT && owns(m, f, it.id) }.distinctBy { it.kind }.take(n)
            .ifEmpty { startItems(m).filter { it.attack == attack }.take(1) }
        return Kit(pick(f.weapons, true, stats.weaponSlots(m)), pick(f.gadgets, false, stats.gadgetSlots(m)), stats)
    }

    // ---- the workshop ----

    private fun lowerItem(i: Item) = if (i.starter || i.level <= 1) null else spec.items.values.firstOrNull { it.car == i.car && it.kind == i.kind && !it.starter && it.level == i.level - 1 }
    private fun lowerUpgrade(u: Upgrade) = if (u.level <= 1) null else spec.upgrades.values.firstOrNull { it.car == u.car && it.stat == u.stat && it.level == u.level - 1 }

    /** Why this cannot be bought, or null if it can. That level 2 comes after level 1 is estimated. */
    fun noSale(m: CarModel, p: Progress, id: String): String? {
        val f = p.car(m.id)
        val i = spec.items[id]; val u = spec.upgrades[id]
        val cost = i?.cost ?: u?.cost
        val before = i?.let { lowerItem(it) }?.id ?: u?.let { lowerUpgrade(it) }?.id
        return when {
            owns(m, f, id) -> "Yours already"
            cost == null || (i ?: u) == null || (i?.car ?: u?.car) != m.itemSet || i != null && i.kind in Spec.NOT_BUILT || u != null && !sells(m, u) -> "Not for this car"
            before != null && !owns(m, f, before) -> "Level ${(i?.level ?: u!!.level) - 1} first"
            p.coins < cost -> "${cost - p.coins} coins short"
            else -> null
        }
    }

    /** Buys it and fits it if there is room, or in place of the level below it. */
    fun buy(m: CarModel, p: Progress, id: String): Progress {
        if (noSale(m, p, id) != null) return p
        val cost = spec.items[id]?.cost ?: spec.upgrades.getValue(id).cost!!
        val had = p.car(m.id)
        // Written down first, so that a new item does not push out the one the car came with.
        val k = kit(m, had)
        val f = had.copy(owned = had.owned + id, weapons = k.attack.map { it.id }, gadgets = k.support.map { it.id })
        return p.copy(coins = p.coins - cost).with(m.id, fitIfRoom(m, f, id))
    }

    private fun fitIfRoom(m: CarModel, f: CarFile, id: String): CarFile {
        val u = spec.upgrades[id]
        if (u != null) {
            val now = fitted(m, f)
            val used = now.filter { it.stat != u.stat }.sumOf { it.slots }
            return if (used + u.slots <= room(f)) fit(m, f, id) else f
        }
        val i = spec.items.getValue(id)
        val k = kit(m, f)
        val mine = if (i.attack) k.attack else k.support
        val slots = if (i.attack) k.stats.weaponSlots(m) else k.stats.gadgetSlots(m)
        return if (mine.any { it.kind == i.kind && it.level < i.level } || mine.size < slots) fit(m, f, id) else f
    }

    /** Why this cannot be fitted, or null if it can. */
    fun noFit(m: CarModel, f: CarFile, id: String): String? {
        if (!owns(m, f, id)) return "Not yours yet"
        val u = spec.upgrades[id] ?: return null
        val used = fitted(m, f).filter { it.stat != u.stat }.sumOf { it.slots }
        return if (used + u.slots > room(f)) "Needs ${u.slots} free ${if (u.slots == 1) "place" else "places"}" else null
    }

    /** Fits something you own. A full rack loses its last item. */
    fun fit(m: CarModel, f: CarFile, id: String): CarFile {
        if (noFit(m, f, id) != null) return f
        val u = spec.upgrades[id]
        if (u != null) return f.copy(upgrades = fitted(m, f).filter { it.stat != u.stat }.map { it.id } + id)
        val i = spec.items.getValue(id)
        val k = kit(m, f)
        val slots = if (i.attack) k.stats.weaponSlots(m) else k.stats.gadgetSlots(m)
        val now = if (i.attack) k.attack else k.support
        val at = now.indexOfFirst { it.kind == i.kind }
        val next = if (at >= 0) now.map { if (it.kind == i.kind) i else it } else (now.take(slots - 1) + i)
        return if (i.attack) f.copy(weapons = next.map { it.id }) else f.copy(gadgets = next.map { it.id })
    }

    /** Takes something off. The last weapon and the last gadget stay on. */
    fun remove(m: CarModel, f: CarFile, id: String): CarFile {
        if (id in spec.upgrades) {
            val less = f.copy(upgrades = fitted(m, f).map { it.id } - id)
            return less                                                    // items without a slot simply wait until there is one again
        }
        val k = kit(m, f)
        val w = k.attack.map { it.id }; val g = k.support.map { it.id }
        return if (id in w && w.size > 1) f.copy(weapons = w - id) else if (id in g && g.size > 1) f.copy(gadgets = g - id) else f
    }

    // ---- after a match ----

    /**
     * @param feats what [Feats] saw
     * @param rivals who drove against you, also in a quick race, and whether you beat them
     */
    fun after(m: Match?, r: Result, p: Progress, rng: Random, feats: Set<String> = emptySet(), rivals: Map<String, Boolean> = m?.let { mapOf(it.rival to r.won) } ?: r.beaten): Pair<Progress, Award> {
        val f = p.car(r.myCar.id)
        val before = level(f)
        val coins = spec.matchCoins(r.won, before).let { rng.nextInt(it.min, it.max + 1) }
        val xp = spec.matchXp(r.won, before).let { rng.nextInt(it.min, it.max + 1) }
        val goals = m?.let { Campaign.earned(it, r, p) } ?: emptyList()
        var next = p.copy(stars = p.stars + goals.map { it.id }, coins = p.coins + coins + goals.sumOf { it.coins }).with(r.myCar.id, f.copy(xp = f.xp + xp))
        var prize: Prize? = null
        // One box for each match, the first time you win it. When the old game gave one is not in its data, so this is estimated.
        if (m != null && r.won && m.number !in p.boxes && r.setup.target == m.target) {
            prize = open(m.prizeBox, r.myCar, next, rng)
            next = next.copy(boxes = next.boxes + m.number, coins = next.coins + prize.coins)
            val id = prize.item?.id ?: prize.upgrade?.id
            if (id != null) {
                val now = next.car(r.myCar.id); val k = kit(r.myCar, now)
                next = next.with(r.myCar.id, fitIfRoom(r.myCar, now.copy(owned = now.owned + id, weapons = k.attack.map { it.id }, gadgets = k.support.map { it.id }), id))
            }
        }
        val opened = spec.matches.filter { p.stars.size < it.starsNeeded && next.stars.size >= it.starsNeeded }
        next = next.copy(streak = if (r.won) p.streak + 1 else 0, wonIn = if (r.won) p.wonIn + r.myCar.id else p.wonIn)
        next = next.copy(met = p.met + rivals.map { (id, beaten) -> id to (p.met[id] ?: Met()).let { Met(it.won + if (beaten) 1 else 0, it.lost + if (beaten) 0 else 1, beaten) } })
        val earned = feats + setOfNotNull("hot_streak".takeIf { next.streak >= 3 }, "two_cars".takeIf { next.wonIn.size >= 2 })
        val marks = spec.story.walls.filter { it.id in earned && it.id !in p.marks }
        next = next.copy(marks = p.marks + marks.map { it.id })
        return next to Award(r.myCar, goals, coins, xp, before, level(next.car(r.myCar.id)), prize, opened, marks)
    }

    /**
     * One thing of the box's kind and level that this car can use and you do not have, or else of the nearest lower level. The old
     * game's boxes held nothing for your two cars, so this rule is mine.
     */
    fun open(box: String, m: CarModel, p: Progress, rng: Random): Prize {
        val f = p.car(m.id)
        val top = box.substringAfterLast('_').toInt()
        for (level in top downTo 1) when (box.substringBeforeLast('_')) {
            "upgrade" -> upgrades(m).filter { it.level == level && it.id !in f.owned }.randomOrNull(rng)?.let { return Prize(upgrade = it) }
            else -> items(m).filter { it.attack == box.startsWith("weapon") && it.level == level && !it.starter && !owns(m, f, it.id) }.randomOrNull(rng)?.let { return Prize(item = it) }
        }
        return Prize(coins = FULL_BOX_COINS)
    }

    companion object {
        /** Estimated: what a box holds when the car already has everything it could give. About one win. */
        const val FULL_BOX_COINS = 500

        /** Version 0.2 let you fit any level 1 item for free. What was fitted then stays yours. */
        fun fromOldChoices(spec: Spec, from: Progress, ids: List<String>): Progress = ids.mapNotNull { spec.items[it] }.filter { it.kind !in Spec.NOT_BUILT }.fold(from) { p, i ->
            spec.cars.values.filter { it.itemSet == i.car }.fold(p) { q, m ->
                val f = q.car(m.id).let { it.copy(owned = it.owned + i.id) }
                q.with(m.id, if (i.attack) f.copy(weapons = listOf(i.id)) else f.copy(gadgets = listOf(i.id)))
            }
        }

        fun save(p: Progress): String = JSONObject().put("boxes", JSONArray(p.boxes.sorted())).put("cars", JSONObject().apply {
            p.cars.forEach { (id, f) -> put(id, JSONObject().put("xp", f.xp).put("owned", JSONArray(f.owned.sorted())).put("weapons", JSONArray(f.weapons)).put("gadgets", JSONArray(f.gadgets)).put("upgrades", JSONArray(f.upgrades))) }
        }).put("story", JSONObject().put("seen", JSONArray(p.seen.sorted())).put("marks", JSONArray(p.marks.sorted())).put("streak", p.streak).put("won_in", JSONArray(p.wonIn.sorted())).put("here", JSONArray(p.here))
            .put("met", JSONObject().apply { p.met.forEach { (id, m) -> put(id, JSONArray(listOf(m.won, m.lost, if (m.wonLast) 1 else 0))) } })).toString()

        /** @return null if [s] cannot be read */
        fun load(stars: Set<String>, coins: Int, s: String): Progress? = try {
            fun JSONArray.strings() = (0 until length()).map { getString(it) }
            val o = JSONObject(s); val c = o.getJSONObject("cars")
            val before = Progress(stars, coins, c.keys().asSequence().toList().associateWith { k -> c.getJSONObject(k).let { CarFile(it.getInt("xp"), it.getJSONArray("owned").strings().toSet(), it.getJSONArray("weapons").strings(), it.getJSONArray("gadgets").strings(), it.getJSONArray("upgrades").strings()) } },
                o.getJSONArray("boxes").let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() })
            // Saved before there was a story: matches you had already won are in its list, but do not all play one after the other.
            val t = o.optJSONObject("story")
            if (t == null) before.copy(seen = before.boxes.map { "match_$it" }.toSet())
            else before.copy(seen = t.getJSONArray("seen").strings().toSet(), marks = t.getJSONArray("marks").strings().toSet(), streak = t.getInt("streak"), wonIn = t.getJSONArray("won_in").strings().toSet(), here = t.optJSONArray("here")?.strings() ?: emptyList(),
                met = t.getJSONObject("met").let { m -> m.keys().asSequence().toList().associateWith { k -> m.getJSONArray(k).let { Met(it.getInt(0), it.getInt(1), it.getInt(2) == 1) } } })
        } catch (_: Exception) { null }
    }
}

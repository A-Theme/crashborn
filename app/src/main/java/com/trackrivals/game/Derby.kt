package com.trackrivals.game

import org.json.JSONObject

/** How two cars met. */
enum class Smash { BEHIND, HEAD_ON, SIDE, WRECK, STRIP }

/** A crash for the screen. @param hard 0 to 1 @param by who drove into [car] */
class Bump(val at: Long, val how: Smash, val car: String, val by: String, val pose: Pose, val hard: Float)

/**
 * The numbers of a derby, from data/derby.json: the cars ram each other until only one still runs. The cars have no sensor for a hit,
 * so the game works it out from where they are and how fast they close in. All of it is my own; the old game has no such match.
 */
class DerbyRule(o: JSONObject, curve: (String) -> List<Pair<Double, Double>>) {
    /** Chances, each time a rival thinks. @param grudge how much further than for another rival it will go for you, in metres */
    class Driver(val pace: Double, val rams: Double, val headOn: Double, val turns: Double, val dodges: Double, val grudge: Double)
    class Force(val perMps: Double, val least: Double, val most: Double) { fun at(mps: Double) = (perMps * mps).coerceIn(least, most) }

    private fun ms(o: JSONObject, k: String) = (o.getDouble(k) * 1000).toLong()
    private fun force(o: JSONObject) = Force(o.getDouble("per_mps"), o.getDouble("least"), o.getDouble("most"))
    private val hits = o.getJSONObject("hits")

    val speeds = (1..3).associateWith { t -> o.getJSONObject("speeds").getJSONObject("tier_$t").let { SpeedRule(it.getDouble("top_speed_mps"), it.getDouble("accel_mps2"), curve(it.getString("curve"))) } }
    val drivers = (1..3).associateWith { t -> o.getJSONObject("drivers").getJSONObject("tier_$t").let { Driver(it.getDouble("pace"), it.getDouble("rams"), it.getDouble("head_on"), it.getDouble("turns"), it.getDouble("dodges"), it.getDouble("grudge")) } }
    /** How long the cars last. The target of a derby is one of these, counted from 1. */
    val lasts: List<Pair<String, Double>> = o.getJSONArray("cars_last").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { it.getString("name") to it.getDouble("damage_times") } }
    fun damageTimes(target: Int) = lasts[(target - 1).coerceIn(lasts.indices)].second

    private val ramMove = o.getJSONObject("moves").getJSONObject("ram")
    private val turnMove = o.getJSONObject("moves").getJSONObject("turn")
    val ramAdds = ramMove.getDouble("speed_addition_mps")
    val ramMs = ms(ramMove, "lasts_s")
    val ramTimes = ramMove.getDouble("damage_times")
    val ramOwnTimes = ramMove.getDouble("own_damage_times")
    val turnMps = turnMove.getDouble("speed_mps")
    val brakeMs = ms(turnMove, "brake_s")
    val settleMs = ms(turnMove, "settle_s")
    /** The two buttons of a derby, in place of weapons and gadgets. */
    val moves = listOf(move("ram", ramMove, true), move("turn", turnMove, false))
    fun nameOf(i: Item) = when (i.id) { RAM -> ramMove.getString("name"); TURN -> turnMove.getString("name"); else -> null }

    val calmMs = ms(hits, "calm_at_start_s")
    val pauseMs = ms(hits, "pause_between_hits_s")
    val leastClosing = hits.getDouble("least_closing_mps")
    val behind = force(hits.getJSONObject("from_behind"))
    val behindOwn = hits.getJSONObject("from_behind").getDouble("own_share")
    val headOn = force(hits.getJSONObject("head_on"))
    val side = hits.getJSONObject("side").getDouble("damage")
    val sideOwn = hits.getJSONObject("side").getDouble("own_damage")
    val wreck = force(hits.getJSONObject("wreck"))
    val strip = hits.getDouble("strip")

    val softHeadOn = o.getJSONObject("soft_landing").getDouble("head_on_mps")
    val softClosing = o.getJSONObject("soft_landing").getDouble("from_behind_closing_mps")
    /** Two that meet in neighbouring lanes. */
    val softPassing = o.getJSONObject("soft_landing").getDouble("passing_mps")
    val slowest = o.getJSONObject("wear").getDouble("slowest_share")
    val flickerBelow = o.getJSONObject("wear").getDouble("flicker_below")
    private val truck = o.getJSONObject("weights").getDouble("car_truck")
    private val bigTruck = o.getJSONObject("weights").getDouble("big_truck")
    fun weight(m: CarModel) = if (m.bigTruck) bigTruck else if (m.id == "car_truck") truck else 1.0
    val graceMs = ms(o.getJSONObject("gone"), "grace_s")
    val gonePerS = o.getJSONObject("gone").getDouble("damage_per_s")
    /** Whoever only drives around and hits nobody. */
    val cowardMs = ms(o.getJSONObject("coward"), "after_s")
    val cowardPerS = o.getJSONObject("coward").getDouble("damage_per_s")
    val watchMs = ms(o, "watch_on_s")

    private fun move(id: String, m: JSONObject, attack: Boolean) = Item(
        id = "derby_$id", car = "any", kind = "derby_$id", starter = false, attack = attack, level = 1, use = Use.TAP, shape = Shape.SELF, reach = 0.0, halfWidth = 0.0, coneRad = 0.0,
        behind = false, minReach = 0.0, singleTarget = true, damage = 0.0, damagePerS = 0.0, damagePerChargedS = 0.0, splashDamage = 0.0, splashRadius = 0.0, farFactor = 1.0,
        energyCost = 0.0, energyPerS = 0.0, chargeEnergyPerS = 0.0, rechargeDelayS = 0.0, cooldownS = m.getDouble("wait_s"), cooldownMaxS = 0.0, chargeLimitS = 1.0, heatUp = 0.0, coolDown = 0.0,
        overheatCool = 0.0, disabledS = 0.0, disabledSpeed = 0.0, pull = 0.0, boost = 0.0, brake = 0.0, shieldBlocks = 0.0, shieldReflects = 0.0, cost = null,
    )

    companion object { const val RAM = "derby_ram"; const val TURN = "derby_turn" }
}

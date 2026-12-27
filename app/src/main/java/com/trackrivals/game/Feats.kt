package com.trackrivals.game

import kotlin.math.cos
import kotlin.math.hypot

/**
 * Watches a match for driving that is worth a mark on the hero's chest. It only looks: nothing in here reaches a car, and a mark
 * brings no coins, stars or experience, so the campaign stays exactly as hard as the spec says. The marks themselves are my own idea.
 */
class Feats {
    private var me = ""
    private val found = LinkedHashSet<String>()
    private val knockouts = ArrayList<Pair<String, Long>>()                          // whom you knocked out, and when
    private var hitBy: Pair<String, Long>? = null
    private var timesOut = 0
    private var strips = 0
    private val laps = ArrayList<Long>()
    private var lanes = 0
    private var lane: Int? = null
    private var led = true
    private var behindAtHalf: Boolean? = null
    private var last: GameView? = null
    private val lapAt = HashMap<String, Pair<Int, Long>>()

    /** What has already been earned in this match. */
    val sofar: Set<String> get() = found

    fun start(human: String?) {
        me = human ?: ""
        found.clear(); knockouts.clear(); laps.clear(); lapAt.clear()
        hitBy = null; timesOut = 0; strips = 0; lanes = 0; lane = null; led = true; behindAtHalf = null; last = null
    }

    fun cue(what: Cue, car: String, by: String?, now: Long) {
        when (what) {
            Cue.KNOCKOUT -> if (car == me) { timesOut++; hitBy = (by ?: "") to now } else if (by == me) {
                if (knockouts.any { now - it.second <= SOON_MS }) found += "double"
                hitBy?.let { if (it.first == car && now - it.second <= SOON_MS) found += "straight_back" }
                val v = last?.cars?.firstOrNull { it.id == me }
                if (last?.setup?.mode?.weapons == true && v != null && !v.out && v.energy < 0.25f) found += "last_volt"
                knockouts.add(car to now)
            }
            // The engine reports whom the strip caught first, and then the crossing itself, at the same moment.
            Cue.STRIP -> if (car == me) { strips += knockouts.count { now - it.second <= TOGETHER_MS }; if (strips >= 5) found += "live_wire" }
            Cue.LAP, Cue.LAST_LAP -> if (car == me) {
                laps.add(now)
                val t = laps.zipWithNext { a, b -> b - a }.takeLast(5)
                if (t.size == 5 && t.max() - t.min() <= EVEN_MS) found += "metronome"
            }
            else -> Unit
        }
    }

    fun look(v: GameView, now: Long) {
        if (v.phase != Phase.RUNNING) return
        last = v
        val s = v.setup ?: return
        val c = v.cars.firstOrNull { it.id == me } ?: return
        val others = v.cars.filter { it.role == Role.RIVAL }
        if (lane != null && lane != c.lane) lanes++
        lane = c.lane
        v.cars.forEach { if (lapAt[it.id]?.first != it.laps) lapAt[it.id] = it.laps to now }
        if (others.any { it.laps > c.laps }) led = false
        if (s.mode.byLaps && behindAtHalf == null && v.cars.maxOf { it.laps } >= (s.target + 1) / 2) behindAtHalf = others.any { it.laps > c.laps }
    }

    /** Called once, when the match is over. */
    fun done(r: Result, v: GameView, now: Long): Set<String> {
        val s = r.setup
        found += "finish"
        if (s.mode.byLaps && s.target >= 25) found += "long_haul"
        if (r.won) {
            if (s.mode.weapons && timesOut == 0) found += "clean_shell"
            if (s.mode.byLaps && s.target >= 10 && led) found += "front_runner"
            if (behindAtHalf == true) found += "from_behind"
            if (lanes >= 20) found += "lane_dancer"
            val c = v.cars.firstOrNull { it.id == me }
            if (s.mode == Mode.BATTLE_RACE && c != null && c.items.none { it.item.attack && it.item.kind in r.weaponsUsed }) found += "cold_barrels"
            if (s.mode.byLaps && c != null) v.cars.filter { it.role == Role.RIVAL }.forEach { o ->
                val a = c.pose; val b = o.pose
                // On its last lap and close by. One that has only just begun that lap is close too, but a whole lap behind; one that faces
                // the other way is on the straight next door.
                if (a != null && b != null && o.laps == s.target - 1 && now - (lapAt[o.id]?.second ?: now) > 1_500 && hypot(a.x - b.x, a.y - b.y) < NEAR_M && cos(a.heading - b.heading) > -0.2) found += "close_call"
            }
        }
        return found.toSet()
    }

    private companion object { const val SOON_MS = 5_000L; const val EVEN_MS = 300L; const val NEAR_M = 0.5; const val TOGETHER_MS = 40L }
}

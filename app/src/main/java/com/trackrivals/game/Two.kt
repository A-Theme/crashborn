package com.trackrivals.game

import com.trackrivals.link.LinkState
import org.json.JSONArray
import org.json.JSONObject

/**
 * What you last chose for a quick race. The page looks the way you left it, also after a race and after the game was closed.
 * @param who the rivals you want to meet
 * @param two a second person drives too, with a controller
 * @param rivals the computer's cars join in when two people race
 * @param equal with two people: every car as it came out of the box, so that nobody wins in the workshop
 * @param friend the car the second person drove last
 */
data class Quick(
    val mode: Mode = Mode.RACE, val laps: Int = 5, val knockouts: Int = 3, val lasts: Int = 2, val tier: Int = 1, val who: List<String> = listOf("rival_1"),
    val two: Boolean = false, val rivals: Boolean = false, val equal: Boolean = false, val friend: String? = null,
) {
    val target get() = if (mode == Mode.DERBY) lasts else if (mode.byLaps) laps else knockouts
    /** Nobody but the two of you. */
    val alone get() = two && !rivals

    fun save(): String = JSONObject().put("mode", mode.name).put("laps", laps).put("knockouts", knockouts).put("lasts", lasts).put("tier", tier).put("who", JSONArray(who))
        .put("two", two).put("rivals", rivals).put("equal", equal).put("friend", friend ?: "").toString()

    companion object {
        /** Whatever cannot be read is as it was on the first day. */
        fun load(s: String?): Quick {
            val first = Quick()
            val o = try { JSONObject(s ?: return first) } catch (e: Exception) { return first }
            return Quick(
                Mode.entries.firstOrNull { it.name == o.optString("mode") } ?: first.mode, o.optInt("laps", first.laps).coerceIn(1, 99), o.optInt("knockouts", first.knockouts).coerceIn(1, 99),
                o.optInt("lasts", first.lasts).coerceIn(1, 3), o.optInt("tier", first.tier).coerceIn(1, 3), o.optJSONArray("who")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: first.who,
                o.optBoolean("two"), o.optBoolean("rivals"), o.optBoolean("equal"), o.optString("friend").ifEmpty { null },
            )
        }
    }
}

/** How often each of two people has beaten the other. */
data class Score(val one: Int = 0, val two: Int = 0) {
    fun after(d: Duel) = when (d.better) { Role.HUMAN -> copy(one = one + 1); Role.FRIEND -> copy(two = two + 1); else -> this }
    override fun toString() = "$one,$two"
    companion object { fun load(s: String?) = s?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 && it.all { n -> n >= 0 } }?.let { Score(it[0], it[1]) } ?: Score() }
}

private val GarageCar.canRace get() = link == LinkState.READY && !silent

/** The cars the second person could drive: every one that is here, except yours. */
fun List<GarageCar>.forFriend(): List<GarageCar> = filter { it.role != Role.HUMAN && it.canRace }

/**
 * Who drives what in the quick race [q]. With two people the second one gets the car they had last, or else the best one that is
 * here. If the computer joins in, it takes no more cars than there are lanes left.
 */
fun List<GarageCar>.seated(q: Quick): List<GarageCar> {
    if (!q.two) return this
    val theirs = forFriend().let { all -> all.firstOrNull { it.id == q.friend } ?: all.sortedWith(compareBy({ it.tired || it.onCharger }, { it.role != Role.RIVAL })).firstOrNull() } ?: return this
    val others = if (q.rivals) filter { it.role == Role.RIVAL && it.id != theirs.id }.sortedBy { !it.canRace }.take(Seats.RACERS - 2).map { it.id } else emptyList()
    return map { c -> val r = when { c.role == Role.HUMAN -> Role.HUMAN; c.id == theirs.id -> Role.FRIEND; c.id in others -> Role.RIVAL; else -> Role.OFF }; if (r == c.role) c else c.copy(role = r) }
}

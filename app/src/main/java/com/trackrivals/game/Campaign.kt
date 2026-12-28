package com.trackrivals.game

object Campaign {
    /** Why a match cannot be played yet, or null if it can: matches open by your total number of stars. */
    fun locked(m: Match, p: Progress): String? = (m.starsNeeded - p.stars.size).let { if (it <= 0) null else "Opens at ${stars(m.starsNeeded)}. You need $it more." }

    fun stars(n: Int) = if (n == 1) "1 star" else "$n stars"

    /** In a campaign match you drive against one rival: in the car it likes best if that is here, or else in the first one that is not yours. */
    fun <T> against(m: Match, rivals: List<T>, ready: (T) -> Boolean, model: (T) -> String): T? = rivals.filter(ready).ifEmpty { rivals }.let { all -> all.firstOrNull { model(it) == m.preferredCar } ?: all.firstOrNull() }

    /** The match to play next: the first open one that still has a star to win, or null when all 81 are yours. */
    fun next(spec: Spec, p: Progress): Match? = spec.matches.filter { m -> locked(m, p) == null }.let { open -> open.filter { m -> m.goals.none { it.id in p.stars } }.minByOrNull { it.number } ?: open.firstOrNull { m -> m.goals.any { it.id !in p.stars } } }

    fun met(g: Goal, r: Result): Boolean = r.won && r.setup.mode == g.win &&
        (g.track == null || g.track == r.layout?.id) &&
        (g.underS == null || r.durationMs < g.underS * 1000L) &&
        (g.youDrive == null || g.youDrive == r.myCar.id) &&
        (g.rivalDrives == null || r.rivalCars.any { it.id == g.rivalDrives }) &&
        (g.weapon == null || g.weapon in r.weaponsUsed)

    /** Every goal of the match that this result meets for the first time. One win can earn several. */
    fun earned(m: Match, r: Result, p: Progress): List<Goal> =
        if (r.setup.target != m.target || r.setup.tier != m.tier) emptyList() else m.goals.filter { it.id !in p.stars && met(it, r) }

    fun add(p: Progress, won: List<Goal>) = p.copy(stars = p.stars + won.map { it.id }, coins = p.coins + won.sumOf { it.coins })

    /** @param climb how rivals get better on the way, or null for exactly the original's */
    fun setup(m: Match, speedLimit: Double, climb: Climb? = null) = Setup(m.mode, m.target, m.tier, speedLimit, m.traits, climb?.at(m.number) ?: Edge.NONE)

    /** A goal in plain words. */
    fun text(g: Goal, spec: Spec, carName: (String) -> String): String = buildString {
        append("Win")
        g.youDrive?.let { append(" driving ${carName(it)}") }
        g.rivalDrives?.let { append(" while the rival drives ${carName(it)}") }
        g.weapon?.let { append(" using ${if (it == "area") "an area" else "a ${it.replace('_', '-')}"} weapon") }
        g.track?.let { id -> append(" on ${spec.layouts.first { it.id == id }.name}") }
        g.underS?.let { append(" in under $it seconds") }
        if (length == 3) append(" the match")
    }

    val TIERS = mapOf(1 to "Bronze", 2 to "Silver", 3 to "Gold")
}

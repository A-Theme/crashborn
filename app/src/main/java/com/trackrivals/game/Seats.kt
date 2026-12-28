package com.trackrivals.game

/** Who takes part. More cars can be connected than can race: the others sit out until you give them a seat. */
object Seats {
    /** Estimated: one car for each lane, so that they can line up side by side. */
    const val RACERS = 4
    /** Estimated: what phones hold at once, with one left over for a controller. */
    const val LINKS = 6

    private fun taken(roles: Map<String, Role>) = roles.values.count { it != Role.OFF }

    /** A car the game has not met since it started takes a free seat, or sits out. */
    fun join(roles: MutableMap<String, Role>, id: String) {
        if (id !in roles) roles[id] = if (taken(roles) < RACERS) Role.RIVAL else Role.OFF
    }

    /**
     * Gives [id] the seat you chose for it.
     * @param here whether a car is connected and answers
     * @return the car that must sit out for it, or null: one that is not here if there is any, else the last one found
     */
    fun take(roles: MutableMap<String, Role>, id: String, role: Role, here: (String) -> Boolean): String? {
        if (role == Role.HUMAN) roles.keys.toList().forEach { if (roles[it] == Role.HUMAN) roles[it] = Role.RIVAL }
        roles[id] = role
        if (taken(roles) <= RACERS) return null
        val others = roles.keys.filter { it != id && roles[it] == Role.RIVAL }
        return (others.lastOrNull { !here(it) } ?: others.last()).also { roles[it] = Role.OFF }
    }

    /** [car] drives instead of [instead], or in a seat that was free. */
    class Move(val car: String, val instead: String?)

    /**
     * Before a race: no seat stays with a car that cannot drive while a good one is watching.
     * @param order the connected cars, in the order the game lists them
     * @param here whether a car is connected and answers
     * @param fit whether a car that sits out could start now
     * @param tired its battery is low or worn, so it only drives if nobody better is there
     */
    fun fill(roles: MutableMap<String, Role>, order: List<String>, here: (String) -> Boolean, fit: (String) -> Boolean, tired: (String) -> Boolean): List<Move> {
        val waiting = ArrayDeque(order.filter { roles[it] == Role.OFF && fit(it) && !tired(it) })
        val rivals = roles.keys.filter { roles[it] == Role.RIVAL }
        val moves = ArrayList<Move>()
        fun swap(out: String?) { val c = waiting.removeFirstOrNull() ?: return; if (out != null) roles[out] = Role.OFF; roles[c] = Role.RIVAL; moves.add(Move(c, out)) }
        rivals.filter { !here(it) }.forEach { swap(it) }
        while (waiting.isNotEmpty() && taken(roles) < RACERS) swap(null)
        rivals.filter { here(it) && tired(it) }.forEach { swap(it) }
        return moves
    }
}

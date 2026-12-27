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
}

package com.trackrivals.game

/** Who you race against in a quick race: one rival for each car that is not yours. */
object Guests {
    /** Everybody you can already meet in the campaign, and always at least as many as there are seats for them. */
    fun open(spec: Spec, p: Progress): List<Rival> {
        val order = spec.matches.sortedBy { it.number }.map { it.rival }.distinct()
        val met = spec.matches.filter { Campaign.locked(it, p) == null }.map { it.rival }.toSet() + order.take(Seats.RACERS - 1)
        return order.filter { it in met }.mapNotNull { spec.rivals[it] }
    }

    /**
     * Those you picked come first, and others you can meet take the seats that are left. Nobody picked means nobody in particular.
     * @param cars the cars they drive, in order
     */
    fun seat(picked: List<String>, cars: List<String>, open: List<String>): Map<String, String> =
        if (picked.isEmpty()) emptyMap() else cars.zip((picked + open).distinct()).toMap()

    /** A tap on a face. With every seat taken, the one you picked first gives way. */
    fun tap(picked: List<String>, id: String, seats: Int): List<String> = if (id in picked) picked - id else (picked + id).takeLast(seats.coerceAtLeast(1))
}

/**
 * With several rivals in a race only one speaks at a time. Whatever is urgent waits until the line before is over, and small talk
 * waits for a pause after that.
 */
class Floor {
    private var talkUntil = 0L
    /** How many lines there have been. */
    var turns = 0
        private set
    fun free(now: Long, urgent: Boolean) = now >= talkUntil + if (urgent) 0 else PAUSE_MS
    /** Nobody has said anything for [ms]. */
    fun quiet(now: Long, ms: Long = 0) = now >= talkUntil + ms
    fun take(now: Long, ms: Long) { talkUntil = now + ms; turns++ }
    companion object { const val PAUSE_MS = 3_500L }
}

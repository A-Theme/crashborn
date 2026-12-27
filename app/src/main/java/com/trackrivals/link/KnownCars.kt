package com.trackrivals.link

/** Real cars this phone has connected to, newest first. Saved as "4ba2:19,bac3:18" (car, then model). */
class KnownCars(saved: String? = null) {
    private val models = LinkedHashMap<String, Int?>()

    init { saved?.split(',')?.forEach { s -> s.substringBefore(':').trim().takeIf { it.isNotEmpty() }?.let { id -> models[id] = s.substringAfter(':', "").trim().toIntOrNull() } } }

    val ids: List<String> get() = models.keys.toList()
    fun model(id: String): Int? = models[id]

    /** @return true if there is something new to save */
    fun met(id: String, model: Int?): Boolean {
        val before = toString()
        val old = models.toMap()
        models.clear()
        models[id] = model ?: old[id]                                       // a car can connect before it has told us its model
        old.filterKeys { it != id }.entries.take(MOST - 1).forEach { models[it.key] = it.value }
        return toString() != before
    }

    /** The newest cars that are not here, but only as many as a race still needs. */
    fun missing(ready: Set<String>): List<String> = ids.filter { it !in ready }.take((SEATS - ready.size).coerceAtLeast(0))

    /** Every known car that is not here. With enough cars for a race this is worth a mention, not a warning. */
    fun absent(here: Set<String>): List<String> = ids.filter { it !in here }

    override fun toString() = models.entries.joinToString(",") { "${it.key}:${it.value ?: ""}" }

    companion object { const val SEATS = 2; private const val MOST = 12 }
}

/**
 * Fewer than two cars have been connected for a while, or a car is [silent]: it connects but never answers.
 * [names] is empty if the phone does not know which car to expect.
 */
data class Missing(val names: List<String>, val ready: Int, val silent: Boolean = false) {
    val title get() = when {
        silent && names.size == 1 -> "${names[0]} connects but does not answer"
        silent && names.size > 1 -> "${names.dropLast(1).joinToString()} and ${names.last()} connect but do not answer"
        names.size == 1 -> "${names[0]} is missing"
        names.size > 1 -> "${names.dropLast(1).joinToString()} and ${names.last()} are missing"
        ready == 0 -> "No cars found"
        else -> "Only one car found"
    }
    /** More than one car needs the restart. */
    val several get() = names.size > 1 || (names.isEmpty() && ready == 0)
}

/** Decides when to say that a car is missing: only after a search, and not for a short dropout. */
class MissingWatch(private val known: KnownCars) {
    private var since = -1L
    private var searched = false

    fun reset() { since = -1; searched = false }
    fun searched() { searched = true }

    /** @return cars to look for, or null if there is nothing to say yet */
    fun look(ready: Set<String>, now: Long): List<String>? {
        if (ready.size >= KnownCars.SEATS) { since = -1; return null }
        if (since < 0) since = now
        return if (searched && now - since >= WAIT_MS) known.missing(ready) else null
    }

    companion object { /** Longer than one search. */ const val WAIT_MS = 10_000L }
}

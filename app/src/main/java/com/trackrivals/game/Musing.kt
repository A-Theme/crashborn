package com.trackrivals.game

/**
 * What the hero thinks during a race. A thought never cuts anybody off: it waits until the others are quiet, and when that takes too
 * long the moment has passed and it is dropped.
 * @param length how long a line stays up, in milliseconds
 */
class Musing(voice: Voice?, seed: Int, private val floor: Floor, private val length: (String) -> Long) {
    private val talk = Chatter(voice, seed, PAUSE_MS)
    private var moment: String? = null
    private var since = 0L
    private var turn = -1

    /** Something happened. What matters more is not pushed out by what matters less. */
    fun notice(what: String, now: Long) {
        val before = moment
        if (before != null && now - since <= KEEP_MS && ORDER.indexOf(what) > ORDER.indexOf(before)) return
        moment = what; since = now
    }

    /** Asked all the time. Returns a line at the moment it starts. */
    fun next(now: Long): String? {
        val m = moment ?: return null
        if (now - since > KEEP_MS) { moment = null; return null }
        if (now - since < FIRST_MS || !floor.quiet(now, BREATH_MS)) return null
        moment = null
        return talk.say(m, now, urgent = m == "close")?.also { floor.take(now, length(it)); turn = floor.turns }
    }

    /** Somebody else began to speak since. */
    val cutOff get() = floor.turns != turn

    companion object {
        /** The most important first. */
        val ORDER = listOf("close", "hit", "knockout", "start", "lead", "behind")
        /** The rival gets to answer first. */
        const val FIRST_MS = 300L
        const val BREATH_MS = 250L
        const val KEEP_MS = 5_000L
        const val PAUSE_MS = 14_000L
    }
}

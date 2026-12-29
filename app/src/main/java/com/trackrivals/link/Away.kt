package com.trackrivals.link

/**
 * How long the game has been off the screen. A race stops at once when you leave, but the cars stay connected for a while, so a look at
 * another app costs nothing. After [LIMIT_MS] they are let go: a phone that sleeps loses and finds them again and again.
 */
class Away {
    private var since: Long? = null
    /** The cars were let go because nobody played. They are wanted again as soon as the game is back on the screen. */
    var rested = false; private set

    fun left(now: Long) { if (since == null) since = now }
    /** @return whether the cars have to be called back */
    fun back(): Boolean { since = null; return rested.also { rested = false } }

    /** @param holding whether any car is connected or still being called. @return true once, when it is time to let go of them */
    fun rest(now: Long, holding: Boolean): Boolean {
        val s = since ?: return false
        if (rested || !holding || now - s < LIMIT_MS) return false
        rested = true
        return true
    }

    companion object { const val LIMIT_MS = 10 * 60_000L }
}

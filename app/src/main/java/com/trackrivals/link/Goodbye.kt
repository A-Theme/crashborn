package com.trackrivals.link

/** After the player swiped the game away: whether it may stop now, has to wait for its cars, or was opened again. */
enum class Leaving { WAIT, GO, STAY }

object Goodbye {
    /** A car lets go within a tenth of a second. One that does not answer must not keep the game running. */
    const val PATIENCE_MS = 3_000L
    const val LOOK_MS = 100L

    fun next(cars: Collection<CarPort>, waitedMs: Long) = when {
        cars.any { it.wanted } -> Leaving.STAY
        waitedMs >= PATIENCE_MS || cars.all { it.state == LinkState.OFF } -> Leaving.GO
        else -> Leaving.WAIT
    }
}

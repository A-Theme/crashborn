package com.trackrivals

import com.trackrivals.link.Away
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AwayTest {
    private val min = 60_000L
    private val away = Away()

    @Test fun `a short look at another app keeps the cars connected`() {
        away.left(0)
        for (t in 0..9 * min step 50) assertFalse(away.rest(t, true))
        assertFalse("nothing to call back", away.back())
        // Coming back starts the wait from the beginning.
        away.left(9 * min)
        assertFalse(away.rest(18 * min, true))
        assertTrue(away.rest(19 * min, true))
    }

    @Test fun `the cars are let go once and called back once`() {
        away.left(0)
        assertEquals(listOf(Away.LIMIT_MS), (0..60 * min step 50).filter { away.rest(it, true) })
        assertTrue(away.rested)
        assertTrue(away.back())
        assertFalse(away.back())
        assertFalse(away.rest(200 * min, true))
    }

    @Test fun `it can happen again the same evening`() {
        repeat(3) { n ->
            val t = n * 100 * min
            away.left(t)
            assertFalse(away.rest(t + Away.LIMIT_MS - 1, true))
            assertTrue(away.rest(t + Away.LIMIT_MS, true))
            assertTrue(away.back())
        }
    }

    @Test fun `as long as the game is on the screen it keeps its cars`() {
        assertFalse(away.rest(500 * min, true))
        away.left(500 * min); away.back()
        assertFalse(away.rest(900 * min, true))
    }

    @Test fun `without cars there is nothing to let go of`() {
        away.left(0)
        assertFalse(away.rest(60 * min, false))
        assertFalse("so nothing is called back either", away.back())
    }

    @Test fun `a phone that slept past the limit lets go at its next chance`() {
        away.left(0)
        assertFalse(away.rest(1 * min, true))
        assertTrue(away.rest(190 * min, true))
    }

    @Test fun `leaving twice counts from the first time`() {
        away.left(0); away.left(8 * min)
        assertTrue(away.rest(Away.LIMIT_MS, true))
    }
}

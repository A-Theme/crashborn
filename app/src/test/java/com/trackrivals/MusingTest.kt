package com.trackrivals

import com.trackrivals.game.Chatter
import com.trackrivals.game.Floor
import com.trackrivals.game.Musing
import com.trackrivals.game.voiceKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the hero thinks during a race, and when. */
class MusingTest {
    private val floor = Floor()
    private fun length(line: String) = Chatter.shownFor(SPEC.spoken[voiceKey("hero", line)])
    private val m = Musing(SPEC.thoughts, 0, floor, ::length)
    /** Asks ten times a second, as the race page does. Returns when a thought came and what it was. */
    private fun ask(from: Long, to: Long, each: (Long) -> Unit = {}): List<Pair<Long, String>> =
        (from..to step 100).mapNotNull { t -> each(t); m.next(t)?.let { t to it } }

    @Test fun `the rival answers first, then you hear the thought`() {
        val t = 100_000L
        m.notice("hit", t); floor.take(t, 2_800)
        val (at, line) = ask(t, t + 10_000).single()
        assertTrue("$at", at in t + 2_800 + Musing.BREATH_MS..t + 3_200)
        assertEquals(SPEC.thoughts.any("hit", 0), line)
    }

    @Test fun `with nobody talking it comes almost at once`() {
        m.notice("start", 50_000)
        assertEquals(50_000 + Musing.FIRST_MS, ask(50_000, 60_000).single().first)
    }

    @Test fun `a moment that has passed is dropped`() {
        m.notice("knockout", 50_000); floor.take(50_000, 6_000)
        assertEquals(emptyList<Any>(), ask(50_000, 70_000))
        assertNull(m.next(90_000))
    }

    @Test fun `it does not chatter, but the end always gets a word`() {
        val lines = ask(100_000, 160_000) { t -> if (t % 2_000 == 0L) m.notice("knockout", t) }
        assertTrue("${lines.size}", lines.size in 3..5)
        lines.zipWithNext { a, b -> assertTrue(b.first - a.first >= Musing.PAUSE_MS) }
        assertEquals("never the same twice in a row", lines.size, lines.map { it.second }.toSet().size)
        val end = lines.last().first + 4_000
        m.notice("close", end)
        assertTrue(ask(end, end + 4_000).single().second in (0..3).map { SPEC.thoughts.any("close", it) })
    }

    @Test fun `what matters more is not pushed out by what matters less`() {
        m.notice("hit", 50_000); m.notice("behind", 50_100)
        assertTrue(ask(50_100, 55_000).single().second in (0..5).map { SPEC.thoughts.any("hit", it) })
        m.notice("behind", 80_000); m.notice("close", 80_100)
        assertTrue(ask(80_100, 85_000).single().second in (0..3).map { SPEC.thoughts.any("close", it) })
    }

    @Test fun `it notices when a rival cuts in`() {
        m.notice("hit", 50_000); assertNotNull(ask(50_000, 50_300).single())
        assertFalse(m.cutOff)
        assertFalse("small talk waits for the thought", floor.quiet(51_000))
        floor.take(51_000, 2_800)
        assertTrue(m.cutOff)
    }

    @Test fun `there are words for every moment, and they are short`() {
        assertEquals(Musing.ORDER.toSet() + setOf("win", "lose"), SPEC.thoughts.moments.toSet())
        for (k in Musing.ORDER) for (n in 0..5) SPEC.thoughts.any(k, n)!!.let { assertTrue("$it ${SPEC.spoken[voiceKey("hero", it)]}", (SPEC.spoken[voiceKey("hero", it)] ?: 0) < 4_500 && it.length <= 60) }
        for (k in SPEC.thoughts.moments) assertTrue(k, (0..9).map { SPEC.thoughts.any(k, it) }.toSet().size >= 4)
    }
}

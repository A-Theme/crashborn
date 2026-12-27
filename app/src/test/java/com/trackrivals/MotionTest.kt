package com.trackrivals

import com.trackrivals.fx.Chain
import com.trackrivals.fx.HitStop
import com.trackrivals.fx.Particles
import com.trackrivals.fx.Quality
import com.trackrivals.fx.Speck
import com.trackrivals.fx.Spring
import com.trackrivals.fx.Wind
import com.trackrivals.fx.reach
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

class MotionTest {
    @Test fun armsKeepTheirLengthAndReachWhatTheyCan() {
        val r = Random(1)
        repeat(20_000) {
            val tx = r.nextFloat() * 800 - 400; val ty = r.nextFloat() * 800 - 400
            val a = reach(0f, 0f, tx, ty, 130f, 120f, if (it % 2 == 0) 1f else -1f)
            assertEquals(130f, hypot(a.elbowX, a.elbowY), 0.1f)
            assertEquals(120f, hypot(a.handX - a.elbowX, a.handY - a.elbowY), 0.5f)
            val d = hypot(tx, ty)
            if (d in 15f..245f) assertTrue(hypot(a.handX - tx, a.handY - ty) < 0.5f)
        }
        reach(5f, 5f, 5f, 5f, 130f, 120f, 1f).let { assertTrue(it.handX.isFinite() && it.elbowY.isFinite()) }
    }

    @Test fun hairAndStrapsNeverStretchOrExplode() {
        val c = Chain(7, 12f)
        val r = Random(2)
        repeat(5_000) {
            c.step(100f + r.nextFloat() * 40, 100f, Wind.at(it * 0.016f) * 900, 1400f, if (it % 50 == 0) 0.4f else 0.016f)
            for (i in 1 until c.size) assertTrue("link $i", hypot(c.x[i] - c.x[i - 1], c.y[i] - c.y[i - 1]) in 6f..20f)
        }
        c.step(5000f, 0f, 0f, 1400f, 0.016f)
        assertTrue(c.x.all { it > 4000f })
    }

    @Test fun springsSettleEvenOnSlowFrames() {
        for (dt in listOf(0.004f, 0.016f, 0.1f, 0.5f)) {
            val s = Spring()
            s.kick(30f)
            repeat(400) { s.step(1f, dt); assertTrue(s.value.isFinite() && s.value in -10f..10f) }
            assertEquals(1f, s.value, 0.02f)
        }
    }

    @Test fun windStaysInRangeAndTravels() {
        for (i in 0..20_000) assertTrue(Wind.at(i * 0.05f, i % 7f) in 0f..1f)
        // What the left feels now, the right feels later (checked on the main gust).
        assertTrue((0..200).any { Wind.at(it * 0.1f, 0f) - Wind.at(it * 0.1f, 2f) > 0.2f })
    }

    @Test fun particlesNeverGrowPastTheirLimit() {
        val p = Particles(200)
        repeat(300) { p.emit(90, Speck.entries[it % 5], 0f, 0f, 0, 300f, 4f, 1f); p.step(0.016f, 500f, 100f); assertTrue(p.alive <= 200) }
        repeat(200) { p.step(0.016f, 500f, 100f) }
        assertEquals(0, p.alive)
        assertTrue(p.x.all { it.isFinite() })
    }

    @Test fun hitStopIsShortAndRare() {
        val h = HitStop()
        var held = 0
        for (t in 0L..10_000L) { h.hit(t, 5_000); if (h.holds(t)) held++ }
        assertTrue("held $held ms of 10 s", held <= 1_800)
        val one = HitStop(); one.hit(1_000, 90)
        assertTrue(one.holds(1_050)); assertFalse(one.holds(1_091))
    }

    @Test fun slowPhonesGetFewerEffects() {
        val q = Quality(); repeat(40) { q.frame(1 / 10f) }; assertEquals("a slow start doesn't count", 2, q.level)
        repeat(1_000) { q.frame(1 / 120f) }; assertEquals(2, q.level)
        repeat(1_000) { q.frame(1 / 25f) }; assertEquals("slower light, but still moving", 1, q.level)
        repeat(6_000) { q.frame(1 / 120f) }; assertEquals("tries again when it runs easily", 2, q.level)
        repeat(20) { repeat(200) { q.frame(1 / 25f) }; repeat(6_000) { q.frame(1 / 120f) } }; assertEquals("then stops trying", 1, q.level)
        val away = Quality(); repeat(200) { away.frame(3f) }; assertEquals(2, away.level)
    }
}

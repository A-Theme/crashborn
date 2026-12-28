package com.trackrivals.game

import com.trackrivals.link.Cmd
import kotlin.math.roundToInt

/** What the coloured light on top of a car shows. */
enum class LightFx { DARK, TEAM, READY, LAST, HIT, SHIELD, BOOST, STRIP, OUT, WIN }

/** What the headlights and the tail light show. */
enum class LampFx { OFF, READY, DRIVE, BRAKE, BOOST, SHOT, HIT, HURT, OUT, WIN }

/**
 * Turns what happens in a race into light messages. The cars move the light by themselves once they are told how, so one message
 * is enough for a whole effect.
 *
 * The public notes disagree about the two front lights: left and right on some cars, red and green on others. Every pattern here
 * makes sense either way. All strengths and rates are my own (estimated). Nothing blinks more than three times a second, which is
 * the usual limit for people who are sensitive to flashing.
 */
object Lights {
    const val FULL = 14
    /** Blinks in ten seconds. */
    const val FASTEST = 28

    private fun steady(c: Int, l: Int) = Cmd.Channel(c, Cmd.FX_STEADY, l, l, 0)
    private fun throb(c: Int, from: Int, to: Int, rate: Int) = Cmd.Channel(c, Cmd.FX_THROB, from, to, rate)
    /** On from one moment to another; a round has twelve of them, 0 to 11. */
    private fun flash(c: Int, on: Int, off: Int, rate: Int) = Cmd.Channel(c, Cmd.FX_FLASH, on, off, rate)

    /** The brightest version of a colour: red, green and blue, each 0 to 14. */
    fun bright(rgb: Int): List<Int> {
        val c = listOf(rgb shr 16 and 0xff, rgb shr 8 and 0xff, rgb and 0xff)
        val most = c.max().coerceAtLeast(1)
        return c.map { (it * FULL / most.toDouble()).roundToInt() }
    }

    private fun colourful(rgb: Int) = listOf(rgb shr 16 and 0xff, rgb shr 8 and 0xff, rgb and 0xff).let { it.max() - it.min() >= 60 }
    private fun light(rgb: Int) = listOf(rgb shr 16 and 0xff, rgb shr 8 and 0xff, rgb and 0xff).max() >= 120

    /** The colour a car glows in: its paint, or its second colour if the paint is dark or grey. */
    fun colourOf(main: Int, accent: Int): Int = when { colourful(main) && light(main) -> main; colourful(accent) && light(accent) -> accent; light(main) -> main; else -> 0xffffff }

    fun top(fx: LightFx, rgb: Int): ByteArray {
        val c = listOf(Cmd.CH_RED, Cmd.CH_GREEN, Cmd.CH_BLUE).zip(bright(rgb))
        fun only(ch: Int, rate: Int) = c.map { (k, _) -> if (k == ch) throb(k, 0, FULL, rate) else steady(k, 0) }
        return Cmd.lightsPattern(when (fx) {
            LightFx.DARK, LightFx.OUT -> c.map { (k, _) -> steady(k, 0) }
            LightFx.TEAM -> c.map { (k, l) -> steady(k, l) }
            LightFx.READY -> c.map { (k, l) -> throb(k, l / 5, l, 10) }                 // once for every number of the countdown
            LightFx.LAST -> c.map { (k, l) -> throb(k, l / 4, l, 16) }
            LightFx.HIT -> only(Cmd.CH_RED, FASTEST)
            LightFx.SHIELD -> only(Cmd.CH_BLUE, 15)
            LightFx.BOOST -> only(Cmd.CH_GREEN, 22)
            LightFx.STRIP -> c.map { (k, _) -> flash(k, 0, 5, FASTEST) }
            // Three colours that come and go at different speeds make every colour there is.
            LightFx.WIN -> c.zip(listOf(7, 11, 16)) { (k, _), rate -> throb(k, 0, FULL, rate) }
        })
    }

    fun lamps(fx: LampFx): ByteArray {
        val tail = Cmd.CH_TAIL; val a = Cmd.CH_FRONT_A; val b = Cmd.CH_FRONT_B
        return Cmd.lightsPattern(when (fx) {
            LampFx.OFF -> listOf(steady(tail, 0), steady(a, 0), steady(b, 0))
            LampFx.READY -> listOf(steady(tail, FULL), throb(a, 2, FULL, 10), throb(b, 2, FULL, 10))
            LampFx.DRIVE -> listOf(steady(tail, 4), steady(a, 9), steady(b, 9))
            LampFx.BRAKE -> listOf(steady(tail, FULL), steady(a, 9), steady(b, 9))
            LampFx.BOOST -> listOf(throb(tail, 3, FULL, 22), steady(a, FULL), steady(b, FULL))
            LampFx.SHOT -> listOf(steady(tail, 4), flash(a, 0, 4, FASTEST), flash(b, 0, 4, FASTEST))
            LampFx.HIT -> listOf(tail, a, b).map { Cmd.Channel(it, Cmd.FX_RANDOM, 0, FULL, 20) }
            // A loose wire: the headlights come and go while the tail light stays on.
            LampFx.HURT -> listOf(steady(tail, 4), Cmd.Channel(a, Cmd.FX_RANDOM, 0, 9, 8), Cmd.Channel(b, Cmd.FX_RANDOM, 0, 9, 11))
            LampFx.OUT -> listOf(flash(tail, 0, 5, 12), flash(a, 0, 5, 12), steady(b, 0))
            LampFx.WIN -> listOf(throb(tail, 0, FULL, 10), flash(a, 0, 5, 18), flash(b, 6, 11, 18))
        })
    }
}

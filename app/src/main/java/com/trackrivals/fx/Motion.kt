package com.trackrivals.fx

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Motion for the art. It only moves pictures: nothing here can reach the race engine or a car.
 * No Android classes, so all of it runs in ordinary tests.
 */

/** Procedural wind. Gusts travel from left to right, so a flag on the left moves before one on the right. */
object Wind {
    /** @return 0 (still) to 1 (gust) */
    fun at(t: Float, x: Float = 0f): Float = 0.5f + 0.25f * sin(t * 0.53f - x * 0.9f) + 0.15f * sin(t * 1.31f - x * 1.7f + 1.1f) + 0.1f * sin(t * 2.9f - x * 3.1f + 4f)
}

/** Splits a frame into short steps so slow frames cannot make a spring explode. */
private inline fun steps(dt: Float, f: (Float) -> Unit) {
    val d = dt.coerceIn(0f, 0.1f)
    if (d <= 0f) return
    val n = ceil(d * 120).toInt()
    repeat(n) { f(d / n) }
}

/** A value that chases a target and overshoots a little: follow-through, squash and stretch. */
class Spring(var value: Float = 0f, private val stiffness: Float = 180f, private val damping: Float = 12f) {
    var speed = 0f
    fun step(target: Float, dt: Float) = steps(dt) { d -> speed += ((target - value) * stiffness - speed * damping) * d; value += speed * d }
    fun kick(v: Float) { speed += v }
}

/** Two bones that reach for a point: shoulder, elbow, hand. */
class Reach(val elbowX: Float, val elbowY: Float, val handX: Float, val handY: Float)

/** @param bend +1 or -1: which way the elbow points. In between, the arm swings through on its way to the other side. */
fun reach(sx: Float, sy: Float, tx: Float, ty: Float, upper: Float, fore: Float, bend: Float): Reach {
    val dx = tx - sx
    val dy = ty - sy
    val far = hypot(dx, dy)
    // Never fully straight and never folded flat: both look broken.
    val d = far.coerceIn(kotlin.math.abs(upper - fore) + 1f, (upper + fore) * 0.995f)
    val aim = if (far < 0.001f) PI.toFloat() / 2 else atan2(dy, dx)
    val corner = acos(((upper * upper + d * d - fore * fore) / (2 * upper * d)).coerceIn(-1f, 1f))
    val a = aim + corner * bend
    return Reach(sx + upper * cos(a), sy + upper * sin(a), sx + d * cos(aim), sy + d * sin(aim))
}

/** A string of points hanging from one that is held: hair, straps, flags, coat tails. */
class Chain(val size: Int, private val link: Float, private val stiff: Float = 0f) {
    val x = FloatArray(size)
    val y = FloatArray(size)
    private val px = FloatArray(size)
    private val py = FloatArray(size)
    private var placed = false

    /** @param windX sideways push, @param fall downward pull, both in units per second squared; [restX], [restY] is the direction it is styled to lie in */
    fun step(holdX: Float, holdY: Float, windX: Float, fall: Float, dt: Float, restX: Float = 0f, restY: Float = 1f) {
        if (!placed || hypot(holdX - x[0], holdY - y[0]) > link * size * 3) {
            for (i in 0 until size) { x[i] = holdX + restX * link * i; y[i] = holdY + restY * link * i; px[i] = x[i]; py[i] = y[i] }
            placed = true
        }
        steps(dt) { d ->
            for (i in 1 until size) {
                val vx = (x[i] - px[i]) * 0.985f
                val vy = (y[i] - py[i]) * 0.985f
                px[i] = x[i]; py[i] = y[i]
                x[i] += vx + windX * d * d
                y[i] += vy + fall * d * d
                if (stiff > 0) { x[i] += (holdX + restX * link * i - x[i]) * stiff * d; y[i] += (holdY + restY * link * i - y[i]) * stiff * d }
            }
            x[0] = holdX; y[0] = holdY
            repeat(5) {
                for (i in 1 until size) {
                    val ex = x[i] - x[i - 1]
                    val ey = y[i] - y[i - 1]
                    val l = max(hypot(ex, ey), 0.0001f)
                    val off = (l - link) / l
                    val share = if (i == 1) 1f else 0.5f
                    x[i] -= ex * off * share; y[i] -= ey * off * share
                    if (i > 1) { x[i - 1] += ex * off * 0.5f; y[i - 1] += ey * off * 0.5f }
                }
            }
        }
    }
}

enum class Speck { SPARK, SMOKE, DUST, MOTE, PAPER }

/** A fixed number of particles. When all are in use the oldest goes, so a big moment can never slow the game down. */
class Particles(val max: Int, private val rng: Random = Random(7)) {
    val x = FloatArray(max); val y = FloatArray(max); val vx = FloatArray(max); val vy = FloatArray(max)
    val left = FloatArray(max); val life = FloatArray(max) { 1f }; val size = FloatArray(max); val spin = FloatArray(max)
    val colour = IntArray(max); val kind = Array(max) { Speck.SPARK }
    private var next = 0
    val alive get() = left.count { it > 0 }

    fun emit(n: Int, kind: Speck, x: Float, y: Float, colour: Int, speed: Float, size: Float, life: Float, angle: Float = 0f, spread: Float = (2 * PI).toFloat(), around: Float = 0f, pushX: Float = 0f, pushY: Float = 0f) = repeat(min(n, max)) {
        val i = next
        next = (next + 1) % max
        val a = angle + (rng.nextFloat() - 0.5f) * spread
        val v = speed * (0.35f + 0.65f * rng.nextFloat())
        this.x[i] = x + (rng.nextFloat() - 0.5f) * around; this.y[i] = y + (rng.nextFloat() - 0.5f) * around
        vx[i] = cos(a) * v + pushX; vy[i] = sin(a) * v + pushY
        this.life[i] = life * (0.6f + 0.4f * rng.nextFloat()); left[i] = this.life[i]
        this.size[i] = size * (0.6f + 0.7f * rng.nextFloat()); spin[i] = rng.nextFloat() * 6.28f
        this.colour[i] = colour; this.kind[i] = kind
    }

    /** @param fall downward pull and [wind] sideways push, in the same units as the positions, per second squared */
    fun step(dt: Float, fall: Float, wind: Float) {
        val d = dt.coerceIn(0f, 0.1f)
        for (i in 0 until max) {
            if (left[i] <= 0) continue
            left[i] -= d
            val k = kind[i]
            val drag = when (k) { Speck.SPARK -> 2.2f; Speck.SMOKE -> 1.8f; Speck.DUST -> 3f; Speck.MOTE -> 0.6f; Speck.PAPER -> 1.6f }
            val weight = when (k) { Speck.SPARK -> 1f; Speck.SMOKE -> -0.18f; Speck.DUST -> 0.05f; Speck.MOTE -> 0f; Speck.PAPER -> 0.45f }
            val catch = when (k) { Speck.SPARK -> 0.1f; Speck.SMOKE -> 0.8f; Speck.DUST -> 0.6f; Speck.MOTE -> 0.25f; Speck.PAPER -> 0.9f }
            vx[i] += (wind * catch - vx[i] * drag) * d
            vy[i] += (fall * weight - vy[i] * drag) * d
            if (k == Speck.PAPER) { spin[i] += d * 7; vx[i] += sin(spin[i]) * fall * 0.35f * d }
            x[i] += vx[i] * d; y[i] += vy[i] * d
        }
    }

    fun clear() = left.fill(0f)
}

/**
 * Freezes the picture of the race for an instant so a hit feels heavy. It holds the drawing only: the cars, the clock and the
 * controls go on. It can never hold for longer than [LONGEST] or again within [REST], so the map stays true.
 */
class HitStop {
    private var until = 0L
    private var ready = 0L
    fun hit(now: Long, ms: Long) { if (now >= ready) { until = now + ms.coerceIn(0, LONGEST); ready = until + REST } }
    fun holds(now: Long) = now < until
    companion object { const val LONGEST = 110L; const val REST = 600L }
}

/**
 * Turns effects down on a phone that cannot keep up: 2 is everything, 1 has no bloom or light shader. It never stops the motion.
 * The first seconds after a start don't count, because every app is slow then. After half a minute of easy running it tries again,
 * but only a few times, so the picture doesn't keep changing.
 */
class Quality {
    var level = 2; private set
    private var slow = 0f
    private var frames = 0
    private var warm = WARM_UP
    private var good = 0f
    private var tries = 2
    fun frame(dt: Float) {
        if (dt <= 0f) return
        if (dt > 0.5f) { warm = WARM_UP; slow = 0f; frames = 0; return }          // the app was away
        if (warm > 0f) { warm -= dt; return }
        slow += dt; frames++
        if (frames < 90) return
        val mean = slow / frames
        if (mean > 1 / 40f) { level = 1; good = 0f }
        else if (level == 1) { good += slow; if (good > 30f && tries > 0) { tries--; level = 2; good = 0f } }
        slow = 0f; frames = 0
    }
    private companion object { const val WARM_UP = 3f }
}

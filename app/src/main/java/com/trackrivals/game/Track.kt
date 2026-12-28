package com.trackrivals.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

enum class Kind { STRAIGHT, CURVE, START, FINISH, STRIP, UNKNOWN }

object Pieces {
    val CURVES = setOf(17, 18, 20, 23, 24, 27)
    val STRAIGHTS = setOf(36, 39, 40, 48, 51, 10)      // 10 is the crossing piece: driven straight through
    val STRIPS = setOf(53, 54, 57)
    const val START = 34
    const val FINISH = 33
    /** Stand-ins for a piece whose code never came through. The wheels showed what it is. */
    const val UNREAD_CURVE = -1
    const val UNREAD_STRAIGHT = -2

    fun kind(id: Int) = when (id) {
        in CURVES, UNREAD_CURVE -> Kind.CURVE
        in STRAIGHTS, UNREAD_STRAIGHT -> Kind.STRAIGHT
        in STRIPS -> Kind.STRIP
        START -> Kind.START
        FINISH -> Kind.FINISH
        else -> Kind.UNKNOWN                            // driven as a straight and logged, never an error
    }

    /** The strip can answer with any of its three IDs, so they all count as the same piece. */
    fun same(a: Int, b: Int) = a == b || (a in STRIPS && b in STRIPS)
}

/**
 * One piece of a learned track in driving order.
 * @param reversed the car read the piece's code backwards. Steady for one driving direction.
 * @param turn +1 left, -1 right, 0 straight on
 */
data class Piece(val id: Int, val reversed: Boolean, val turn: Int) {
    val kind get() = Pieces.kind(id)
}

/** A place on the table: metres, and radians counter-clockwise from the x axis. */
data class Pose(val x: Double, val y: Double, val heading: Double)

/** Geometry of a closed loop: how long each piece is, where it lies, and where a car on it is. */
class Track(val pieces: List<Piece>) {
    val size = pieces.size
    private val starts: List<Pose>
    /** Distance from the first piece to the start of each piece, along the middle of the road. */
    private val offsets = DoubleArray(size)
    val length: Double
    val closes: Boolean

    init {
        var p = Pose(0.0, 0.0, 0.0)
        var s = 0.0
        starts = pieces.mapIndexed { i, piece ->
            val here = p
            offsets[i] = s
            s += lengthOf(piece)
            p = along(p, piece, 1.0, 0.0)
            here
        }
        length = s
        val turns = pieces.sumOf { it.turn }
        closes = size >= 4 && turns % 4 == 0 && hypot(p.x, p.y) < 0.03
    }

    /** S, L and R from the first piece on; the start and finish pieces together make one S. */
    val shape: String = buildString {
        pieces.forEachIndexed { i, p ->
            when {
                p.turn > 0 -> append('L')
                p.turn < 0 -> append('R')
                p.kind == Kind.FINISH && pieces.any { it.kind == Kind.START } -> Unit
                else -> append('S')
            }
        }
    }

    val hasStrip get() = pieces.any { it.kind == Kind.STRIP }
    val unknownIds get() = pieces.filter { it.kind == Kind.UNKNOWN }.map { it.id }.distinct()

    /** Index of the piece a car enters when it crosses the line, or -1 on a track with no start piece. */
    val line: Int = pieces.indexOfFirst { it.kind == Kind.FINISH }.let { f ->
        if (f < 0) -1 else if (pieces[(f + 1) % size].kind == Kind.START) (f + 1) % size else f
    }

    /** The start pieces say which way round the track is meant to be driven. False if a car read it against that. */
    val rightWayRound get() = pieces.indexOfFirst { it.kind == Kind.FINISH }.let { f -> f < 0 || pieces[(f + 1) % size].kind != Kind.START }

    /** The same track driven the way its start pieces say, beginning at the line. */
    fun rightWay(): Track {
        val way = if (rightWayRound) pieces else pieces.reversed().map { Piece(it.id, !it.reversed, -it.turn) }
        val f = way.indexOfFirst { it.kind == Kind.FINISH }
        return if (f < 0) this else Track(way.drop(f) + way.take(f))
    }

    fun pieceLength(i: Int) = lengthOf(pieces[i])
    fun distance(i: Int, frac: Double) = offsets[i] + frac * pieceLength(i)

    /** @param rightMm sideways distance from the middle of the road, positive to the right */
    fun pose(i: Int, frac: Double, rightMm: Float) = along(starts[i], pieces[i], frac, rightMm / 1000.0)

    /** Distance ahead from a to b in the driving direction, 0 until [length]. */
    fun ahead(a: Double, b: Double) = ((b - a) % length + length) % length

    companion object {
        const val STRAIGHT_M = 0.56
        const val RADIUS_M = 0.28
        const val START_M = 0.34                        // piece 34, observed: the wheels of four real cars counted 34 cm, and 22 cm on 33
        const val FINISH_M = STRAIGHT_M - START_M

        fun lengthOf(p: Piece) = when {
            p.turn != 0 -> RADIUS_M * PI / 2
            p.kind == Kind.START -> START_M
            p.kind == Kind.FINISH -> FINISH_M
            else -> STRAIGHT_M
        }

        private fun along(from: Pose, p: Piece, frac: Double, right: Double): Pose {
            val h = from.heading
            if (p.turn == 0) {
                val d = lengthOf(p) * frac
                return Pose(from.x + d * cos(h) + right * sin(h), from.y + d * sin(h) - right * cos(h), h)
            }
            val t = p.turn
            val cx = from.x - t * RADIUS_M * sin(h)
            val cy = from.y + t * RADIUS_M * cos(h)
            val a = h + t * frac * PI / 2
            val r = RADIUS_M + t * right
            return Pose(cx + t * r * sin(a), cy - t * r * cos(a), a)
        }

        /** True when two shapes are the same track built from any start point, driven either way, or built mirrored. */
        fun sameShape(a: String, b: String): Boolean {
            if (a.length != b.length) return false
            fun mirror(s: String) = s.map { if (it == 'L') 'R' else if (it == 'R') 'L' else it }.joinToString("")
            val doubled = a + a
            return listOf(b, mirror(b), b.reversed(), mirror(b.reversed())).any { it in doubled }
        }
    }
}

/**
 * Learns a track from what one car reports. A segment is the stretch between two transition bars, labelled with the
 * piece code read inside it, or nothing if the car read no code there. Built on Electric Racer's idea (Apache-2.0).
 *
 * Three ways to finish:
 * 1. Closed loop: the wheels tell left curves, right curves and straights apart, so the track is known as soon as it closes on
 *    itself, wherever the car started and even if some codes never came through.
 * 2. One lap: the start piece is seen twice, every piece between was read, and the shape closes on the table. This
 *    matters for cars with worn batteries, which may not have a second lap in them.
 * 3. Several laps: the same place on the lap keeps giving the same piece. A few misread codes are outvoted.
 */
class TrackLearner {
    /** @param broken the car lost the road here or was picked up */
    private class Seg(val id: Int?, val reversed: Boolean, val left: Int, val right: Int, val broken: Boolean) {
        val leftMinusRight get() = left - right
        /** What the wheels say: 1 left, -1 right, 0 straight on, null if they are not clear. In a left curve the right wheels go further. */
        val turn: Int? get() = when {
            broken -> null
            abs(leftMinusRight) in CURVE_CM -> if (left < right) 1 else -1
            abs(leftMinusRight) <= STRAIGHT_CM -> 0
            else -> null
        }
    }

    private val segments = ArrayList<Seg>()
    private var id: Int? = null
    private var reversed = false
    private var started = false
    private var broken = false

    val seen: Int get() = segments.size
    /** The car drove against the start pieces. The track it gave is already turned the right way round. */
    var backwards = false; private set

    fun onPosition(piece: Int, reversed: Boolean) { id = piece; this.reversed = reversed }

    fun onLost() { broken = true }

    /** The strip also announces itself, which helps if its code was missed. */
    fun onStrip() { if (id == null) onPosition(Pieces.STRIPS.last(), false) }

    fun onTransition(leftCm: Int, rightCm: Int): Track? {
        // The stretch before the first bar is only part of a piece, so it does not count.
        if (started) segments.add(Seg(id, reversed, leftCm, rightCm, broken))
        started = true
        id = null
        broken = false
        if (segments.size > MAX_SEGMENTS) segments.removeAt(0)
        val t = closedLoop() ?: oneLap() ?: severalLaps() ?: return null
        backwards = !t.rightWayRound
        return t.rightWay()
    }

    private fun closedLoop(): Track? {
        val n = segments.size
        val lap = ArrayDeque<Piece>()
        var unread = 0
        for (k in n - 1 downTo 0) {
            val s = segments[k]
            val turn = s.turn ?: return null
            val cm = (s.left + s.right) / 2.0
            val id = s.id ?: run {
                unread++
                when {
                    turn != 0 -> if (cm in CURVE_LONG_CM) Pieces.UNREAD_CURVE else return null
                    abs(cm - Track.FINISH_M * 100) <= NEAR_CM -> Pieces.FINISH
                    abs(cm - Track.START_M * 100) <= NEAR_CM -> Pieces.START
                    abs(cm - Track.STRAIGHT_M * 100) <= NEAR_CM -> Pieces.UNREAD_STRAIGHT
                    else -> return null
                }
            }
            if ((Pieces.kind(id) == Kind.CURVE) != (turn != 0)) return null         // code and wheels disagree: wait for more laps
            lap.addFirst(Piece(id, if (s.id == null) turn < 0 else s.reversed, turn))
            if (lap.size < MIN_PIECES || unread * 3 > lap.size) continue
            if (lap.count { it.kind == Kind.START } != 1 || lap.count { it.kind == Kind.FINISH } != 1) continue
            Track(lap.toList()).takeIf { it.closes }?.let { return it }
        }
        return null
    }

    private fun oneLap(): Track? {
        val n = segments.size
        val last = segments.lastOrNull()?.id ?: return null
        if (last != Pieces.START && last != Pieces.FINISH) return null
        val from = (n - 2 downTo 0).firstOrNull { segments[it].id == last } ?: return null
        val lap = segments.subList(from, n - 1)
        if (lap.size < MIN_PIECES || lap.any { it.id == null }) return null
        return build(lap.map { it.id!! to it.reversed }).takeIf { it.closes }
    }

    private fun severalLaps(): Track? {
        val n = segments.size
        for (p in MIN_PIECES..n / 2) {
            val votes = Array(p) { HashMap<Pair<Int, Boolean>, Int>() }
            var reads = 0
            for (i in 0 until n) {
                val s = segments[i]
                val key = Pair(if (s.id in Pieces.STRIPS) Pieces.STRIPS.first() else s.id ?: continue, s.reversed)
                votes[i % p].merge(key, 1, Int::plus)
                reads++
            }
            if (reads < 2 * p || votes.any { it.isEmpty() }) continue
            val agreed = votes.sumOf { it.values.max() }
            if (agreed == reads || (agreed >= reads * AGREE && reads >= 3 * p)) return build(votes.map { v -> v.maxBy { it.value }.key })
        }
        return null
    }

    /**
     * Turns codes into left and right curves. The read direction says which way a curve goes, but which way round that
     * is gets checked against the wheels: in a left curve the right wheels travel further.
     */
    private fun build(lap: List<Pair<Int, Boolean>>): Track {
        var vote = 0
        segments.forEach { s ->
            if (s.id in Pieces.CURVES && abs(s.leftMinusRight) >= 2) vote += if ((s.leftMinusRight > 0) == s.reversed) 1 else -1
        }
        val reversedTurn = if (vote >= 0) -1 else 1
        return Track(lap.map { (id, flipped) -> Piece(id, flipped, if (id in Pieces.CURVES) (if (flipped) reversedTurn else -reversedTurn) else 0) })
    }

    companion object {
        /** A closed loop needs at least 4 curves. */
        const val MIN_PIECES = 4
        private const val MAX_SEGMENTS = 120
        private const val AGREE = 0.85
        /** Observed on 26 December 2026: 107 of 115 real curves gave 4 to 10 cm between the wheels, 178 of 180 straights 2 cm or less. A car turning round gives 12. */
        private val CURVE_CM = 4..10
        /** From the innermost lane to the outermost, observed. */
        private val CURVE_LONG_CM = 30.0..58.0
        private const val STRAIGHT_CM = 2
        private const val NEAR_CM = 3.0
    }
}

/**
 * Where one car is on a known track. Every place is possible at first, and each code read narrows it down. Laps come
 * from counting transition bars, because cars report every bar but miss many codes. From Electric Racer (Apache-2.0),
 * changed: one misread code can no longer move a car or hand it a lap.
 */
class CarTracker(private val track: Track) {
    private val n = track.size
    private val line = track.line
    private var candidates: Set<Int> = (0 until n).toSet()
    private var doubt: Int? = null
    private var blind = false
    private var eitherWay = false
    var transitions = 0; private set
    var offMap = 0; private set
    var wrongWay = 0; private set

    val index: Int? get() = candidates.singleOrNull()
    val hasLine: Boolean get() = line >= 0
    val onLine: Boolean get() = hasLine && index == line

    val crossings: Int get() {
        val i = index ?: return 0
        return if (hasLine) (transitions + behindLine(i)) / n else 0
    }

    /**
     * A first crossing after less than half a lap is the run-up from the grid and starts lap 1. Otherwise it counts, so
     * a car placed past the line is never more than half a lap worse off.
     */
    val laps: Int get() {
        val i = index
        if (!hasLine || i == null) return transitions / n
        val runUp = n - behindLine(i)
        return (crossings - if (runUp * 2 < n) 1 else 0).coerceAtLeast(0)
    }

    /**
     * Rounds driven since the line and pieces past it, or null while the place is unknown. The same for every car wherever it
     * started: one that stands just before the line is at the end of round -1, not a whole round ahead.
     */
    val sinceLine: Pair<Int, Int>? get() {
        val i = index ?: return null
        val base = max(line, 0)
        val start = ((i - transitions - base) % n + n) % n
        val round = Math.floorDiv(transitions + start, n) - if ((n - start) * 2 < n) 1 else 0
        return round to ((i - base) % n + n) % n
    }

    private fun behindLine(i: Int) = ((i - transitions - line) % n + n) % n

    /** The car has turned round and drives against the scan, or back again. Bars then count down, so no lap is won twice. */
    fun turnRound() { dir = -dir; doubt = null }
    var dir = 1; private set

    fun onTransition() {
        transitions += dir
        candidates = candidates.map { (it + dir + n) % n }.toSet()
    }

    /** The car was out of touch, so bars were missed. The next code read decides where it is. */
    fun lostTouch() { blind = true }

    /** The car has just turned, and may have crossed a bar on the way round. The next code read is looked for on both sides. */
    fun unsure() { blind = true; eitherWay = true; wrongWay = 0 }

    fun onPosition(piece: Int, reversed: Boolean) {
        val exact = (0 until n).filter { Pieces.same(track.pieces[it].id, piece) }
        // A piece the scan could not read may turn out to have any code of its kind, also one that another piece has.
        val unread = (0 until n).filter {
            val p = track.pieces[it]
            if (Pieces.kind(piece) == Kind.CURVE) p.id == Pieces.UNREAD_CURVE && p.reversed == (reversed != (dir < 0)) else p.id == Pieces.UNREAD_STRAIGHT
        }
        val matches = exact.ifEmpty { unread }
        if (matches.isEmpty()) {
            if (Pieces.kind(piece) != Kind.UNKNOWN) offMap++      // an unknown code here is a misread, not a new track
            return
        }
        val fits = candidates.filter { it in exact || it in unread }.toSet()
        if (exact.isNotEmpty() && fits.none { it in unread }) { if (matches.none { track.pieces[it].reversed == (reversed != (dir < 0)) }) wrongWay++ else if (wrongWay > 0) wrongWay-- }
        if (fits.isNotEmpty() && !blind) { candidates = fits; doubt = null; return }
        val known = index
        if (known == null) { candidates = (exact + unread).toSet(); blind = false; eitherWay = false; return }
        val steps = matches.map { ((it - known) * dir + n) % n }
        val step = if (eitherWay) steps.minBy { minOf(it, n - it) } else steps.min()
        // One read that disagrees may be wrong. Two that disagree by the same amount mean bars were missed.
        if (!blind && step != doubt) { doubt = step; return }
        if (step <= n / 2) transitions += step * dir
        candidates = setOf((known + step * dir + n) % n)
        doubt = null
        blind = false
        eitherWay = false
    }
}

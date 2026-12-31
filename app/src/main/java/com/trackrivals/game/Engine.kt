package com.trackrivals.game

import com.trackrivals.link.Decode
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Everything the rules need to tell the cars. */
interface CarBus {
    fun speed(car: String, mm: Int, accel: Int)
    fun lane(car: String, offsetMm: Float)
    fun calibrate(car: String)
    fun lights(car: String, fx: LightFx, rgb: Int)
    fun lamps(car: String, fx: LampFx) = Unit
    fun log(line: String)
    /** Turns the car round on the spot. */
    fun turnRound(car: String) = Unit
    /** Something happened that can be heard. @param by the car that did it to [car] */
    fun cue(what: Cue, car: String, by: String? = null, item: Item? = null) = Unit
}

enum class Cue { COUNT, GO, SHOT, HOLD, LET_GO, CHARGE, FIRED, MINE_LAID, MINE_HIT, HIT, KNOCKOUT, STRIP, LAP, LAST_LAP, NOT_READY, OFF_TRACK, WON, LOST, BACK_IN, CRASH }

enum class Phase { IDLE, SCANNING, COUNTDOWN, RUNNING, FINISHED }
/** HUMAN is whoever holds the phone, FRIEND a second person who drives with a controller in the same race. */
enum class Role { HUMAN, FRIEND, RIVAL, OFF; val person get() = this == HUMAN || this == FRIEND }

/**
 * @param speedLimit 1.0 is the original's speed; lower is gentler on worn cars and first runs
 * @param edge how much better than in the original the rival drives. It never drives faster than the match allows.
 */
class Setup(val mode: Mode, val target: Int, val tier: Int, val speedLimit: Double = 1.0, val traits: Traits = QUICK.getValue(1), val edge: Edge = Edge.NONE) {
    companion object {
        /** Rival behaviour outside the campaign: the traits the spec gives the first rival at each tier. */
        val QUICK = mapOf(
            1 to Traits("low", "none", "clumsy", "relaxed", "lazy", "lazy", "never_use"),
            2 to Traits("low", "some", "reckless", "normal", "spammy", "sloppy", "sloppy"),
            3 to Traits("hostile", "some", "mid", "hyper", "seasoned", "hyper", "spammy"),
        )
    }
}

/** @param who the rival at the wheel, or null for you and for nobody in particular */
class Entry(val id: String, val name: String, val model: CarModel, val rgb: Int, val role: Role, val kit: Kit, val who: String? = null)

data class ItemView(val item: Item, val name: String, val held: Boolean, val ready: Boolean, val wait: Float, val heat: Float, val overheated: Boolean, val charge: Float, val inReach: Boolean)

data class CarView(
    val id: String, val name: String, val model: CarModel, val rgb: Int, val role: Role, val laps: Int, val knockouts: Int, val energy: Float, val lane: Int, val speed: Int,
    val items: List<ItemView>, val out: Boolean, val shielded: Boolean, val boosted: Boolean, val slowed: Boolean, val lost: Boolean, val linkDown: Boolean, val wrongWay: Boolean,
    val pose: Pose?, val finishedMs: Long?, val bestLapMs: Long?, val place: Int,
    /** The rival at the wheel, if it is somebody. */
    val who: String? = null,
    /** The car that knocked it out the last time. */
    val outBy: String? = null,
    /** In a derby: when it broke for good, counted from the start, and whether it cannot turn round. */
    val wreckedMs: Long? = null, val stiff: Boolean = false,
    /** In a derby: it has not hit anybody for so long that it is losing health. */
    val coward: Boolean = false,
)

class Result(
    val won: Boolean, val setup: Setup, val durationMs: Long, val layout: Layout?, val myCar: CarModel, val rivalCars: List<CarModel>, val weaponsUsed: Set<String>,
    /** Every rival by name, and whether you beat them. Whoever has as many knockouts as you is not in it, unless one of you won. */
    val beaten: Map<String, Boolean> = emptyMap(),
    /** Set if two people drove. */
    val duel: Duel? = null,
)

/**
 * How a race between two people ended.
 * @param winner who won it all: one of the two, or a RIVAL
 * @param better who of the two did better than the other, or null if neither did
 */
class Duel(val winner: Role, val better: Role?)

data class GameView(
    val phase: Phase = Phase.IDLE, val setup: Setup? = null, val cars: List<CarView> = emptyList(), val track: Track? = null, val layout: Layout? = null,
    val countdown: Int = 0, val clockMs: Long = 0, val scanPieces: Int = 0, val message: String? = null, val news: String? = null, val trackSuspect: Boolean = false,
    val stripAt: Long = 0, val mines: List<Pose> = emptyList(), val result: Result? = null, val homing: Boolean = false,
    /** The crashes of the last moments, oldest first. */
    val bumps: List<Bump> = emptyList(),
)

/**
 * The rules of a match. Not thread-safe: every call must come from one thread. Time is passed in, so tests need no clock.
 * The frame (phases, lap counting, sending only what changed) is from Electric Racer (Apache-2.0); the rules follow docs/SPEC.md.
 */
class Engine(private val bus: CarBus, private val spec: Spec, private val rng: Random = Random.Default) {
    private class Slot(val item: Item) {
        var held = false
        var readyAt = 0L
        var heat = 0.0
        var overheated = false
        var charge = 0.0
        var releaseAt = 0L          // rivals only, as are the next two
        var nextUseAt = 0L
        var actAt = 0L
        // For the test log: how long it was held, how long it reached someone, who, and what that cost them.
        var heldMs = 0.0
        var reachedMs = 0.0
        var reached: String? = null
        var dealt = 0.0
    }

    private class Car(val e: Entry) {
        var slots = e.kit.items.map { Slot(it) }
        var tracker: CarTracker? = null
        var learner = TrackLearner()
        var throttle = 0.0
        var pace = 0.0              // rivals: share of top speed
        var push = 0.0              // catch-up, -1..1 share of speed
        var lane = 1
        var offset = 0f
        var offsetFrom = 0f
        var offsetKnown = false
        /** The last side position the car itself reported, whatever was planned for it. */
        var heardOffset: Float? = null
        var laneFrom = 0L
        var laneUntil = 0L
        var energy = 0.0
        var rechargeAt = 0L
        var outUntil = 0L
        var knockouts = 0
        var disabledUntil = 0L
        var disabledMps = 0.0
        var pulledUntil = 0L
        var pulledBy = 0.0
        var hurtAt = 0L
        var stripSafeUntil = 0L
        var stripReadyAt = 0L
        var lostAt = 0L             // the car says it lost the track; it stops only if that stays true
        var lost = false
        var triedAgain = false
        var linkDown = false
        var batteryMv: Int? = null
        var sentSpeed = -1
        // The lights as the car was told last, and what the next ones depend on.
        var sentFx: LightFx? = null
        var sentLamps: LampFx? = null
        var lampsAt = 0L
        var stripLitAt = 0L
        var shotAt = 0L
        /** The speed it had a moment ago. It sinks towards the real one, so the tail light stays bright longer the harder it brakes. */
        var fast = 0.0
        var outBy: String? = null
        var barAt = 0L
        var pieceSeen = -1
        var finishedAt: Long? = null
        var laps = 0
        var lapStart = 0L
        var lineAt: Long? = null
        var bestLap: Long? = null
        var thinkAt = 0L
        var firstShotAt = 0L
        /** What a rival has in mind for the strip: 1 go for it, -1 keep away. It changes its mind every ten seconds. */
        var stripWish = 0
        var stripWishAt = 0L
        val turned get() = (tracker?.dir ?: 1) < 0
        val used = HashSet<String>()

        /** After a race: on its way back to the starting line, and how far along the track it came to rest. */
        var going = false
        var waits = false
        /** It has passed a bar between two pieces since it set off, so its place is measured and not worked out. */
        var sure = false
        var restsAt: Double? = null
        /** Share of its piece that was behind it when it last stopped. */
        var stoodAt = 0.0

        // The derby only. Cars touch within centimetres there, so the game works out each car's speed and place more closely.
        /** Metres since the last bar, and the speed it should have by now. */
        var run = 0.0
        var mps = 0.0
        /** The speed it came with. It fades slowly, so slowing down just before a crash does not make the crash smaller. */
        var rush = 0.0
        var ramUntil = 0L
        var roars = false
        var screeches = false
        var holdUntil = 0L
        var holdMps = 0.0
        var shovedUntil = 0L
        var turnAt = 0L
        var settleAt = 0L
        /** When it was last told to turn round, and when it still has to be told, because it was too early. */
        var toldToTurn = 0L
        var turnOwed = 0L
        var turnedAt = 0L
        var turnsMissed = 0
        var wreckedAt: Long? = null
        var limpUntil = 0L
        var goneMs = 0.0
        /** How long it has been driving without hitting anybody. */
        var shyMs = 0.0
        var laneBefore = 1
        // Rivals: whom they are after, and whether they stand their ground when somebody comes towards them.
        var prey: Car? = null
        var preyUntil = 0L
        var easeUntil = 0L
        /** Since when it is told to drive and nothing is heard from the track, and how often it tried to free itself. */
        var stuckFrom = 0L
        var struggles = 0
        var brave = false
        var braveUntil = 0L
        val health get() = (energy / stats.maxEnergy).coerceIn(0.0, 1.0)

        val stats get() = e.kit.stats
        fun out(now: Long) = now < outUntil
        fun slot(kind: String) = slots.firstOrNull { it.item.kind == kind }
        fun on(kind: String) = slots.any { it.held && it.item.kind == kind }
    }

    private class Mine(val from: Car, val item: Item, val pose: Pose, val armedAt: Long, val until: Long)

    private val cars = LinkedHashMap<String, Car>()
    private var phase = Phase.IDLE
    private var setup: Setup? = null
    private var rule: SpeedRule? = null
    private var track: Track? = null
    private var layout: Layout? = null
    private var phaseAt = 0L
    private var startedAt = 0L
    private var firstDoneAt: Long? = null
    private var message: String? = null
    private var news: String? = null
    private var newsAt = 0L
    private var stripAt = 0L
    private var lastTick = 0L
    private var counted = 0
    private var result: Result? = null
    private var homeFrom = 0L
    private var homeUntil = 0L
    private var endOrder: List<String>? = null
    private var winner: String? = null
    private var showUntil = 0L
    /** False keeps every light on the cars dark. */
    var lightsOn = true
    private var nextRoster: List<Entry>? = null
    private val mines = ArrayList<Mine>()
    private val bumps = ArrayList<Bump>()
    private val touched = HashMap<Pair<String, String>, Long>()
    /** True while a derby runs: every car's place is worked out from its real speed and lane. */
    private var close = false
    private var lastFree = 0L
    private val loggedPieces = HashSet<Int>()

    val currentPhase get() = phase
    val currentTrack get() = track
    /** True while cars are driving back to the starting line after a race. */
    val homing get() = cars.values.any { it.going }

    fun setRoster(entries: List<Entry>) {
        if (phase != Phase.IDLE && phase != Phase.FINISHED) return
        if (homing) { nextRoster = entries; return }        // the cars still need what the game knows about them
        val old = HashMap(cars)
        cars.clear()
        entries.forEach { e -> cars[e.id] = Car(e).also { c -> old[e.id]?.let { o -> c.linkDown = o.linkDown; c.offsetKnown = o.offsetKnown; c.lane = o.lane; c.offset = o.offset; c.batteryMv = o.batteryMv; if (o.e.rgb == e.rgb) { c.sentFx = o.sentFx; c.sentLamps = o.sentLamps } } } }
    }

    fun setTrack(t: Track?) { track = t; layout = t?.let { k -> spec.layouts.firstOrNull { Track.sameShape(k.shape, it.shape) } } }

    private fun active() = cars.values.filter { it.e.role != Role.OFF }
    private fun human() = driver(Role.HUMAN)
    private fun driver(who: Role) = cars.values.firstOrNull { it.e.role == who }
    private fun tell(text: String, now: Long) { news = text; newsAt = now }

    // ---- learning the track ----

    fun startScan(now: Long) {
        stopHoming(now)
        val who = active().filter { !it.linkDown }
        if (who.isEmpty()) { message = "Connect a car first."; return }
        if (phase != Phase.IDLE && phase != Phase.FINISHED) return
        phase = Phase.SCANNING
        phaseAt = now
        message = null
        result = null
        who.forEach { it.learner = TrackLearner(); it.lost = false; it.lostAt = 0; it.sentSpeed = -1 }
        bus.log("event=scan_start cars=${who.joinToString(",") { it.e.id }}")
        who.forEach { drive(it, SCAN_MM) }
    }

    private fun finishScan(t: Track?, why: String, backwards: Boolean = false) {
        active().forEach { drive(it, 0) }
        phase = Phase.IDLE
        if (t == null) { bus.log("event=scan_failed reason=$why"); message = why; return }
        setTrack(t)
        message = if (backwards) "The car drove the track backwards, so the map has been turned the right way round. In a race, face the cars along its arrow." else null
        bus.log("event=scan_done backwards=$backwards unread=${t.pieces.count { it.id < 0 }} shape=${t.shape} layout=${layout?.id} pieces=${t.pieces.joinToString(",") { it.id.toString() }}")
        if (t.unknownIds.isNotEmpty()) bus.log("event=unknown_pieces ids=${t.unknownIds} treated_as=straight")
    }

    // ---- match life ----

    fun start(s: Setup, now: Long) {
        if (phase != Phase.IDLE && phase != Phase.FINISHED) return
        stopHoming(now)
        val t = track ?: run { message = "Scan the track first."; return }
        val who = active()
        if (human() == null) { message = "Pick the car you want to drive."; return }
        if (who.size < 2) { message = "A match needs a rival car too."; return }
        setup = s
        rule = spec.speed(s.mode, s.tier)
        message = null; news = null; firstDoneAt = null; result = null; stripAt = 0; endOrder = null; winner = null
        mines.clear(); bumps.clear(); touched.clear()
        close = s.mode == Mode.DERBY
        who.forEach { c ->
            c.tracker = CarTracker(t)
            c.slots = (if (s.mode == Mode.DERBY) spec.derby.moves else c.e.kit.items).map { Slot(it) }
            c.run = 0.0; c.mps = 0.0; c.rush = 0.0; c.ramUntil = 0; c.holdUntil = 0; c.shovedUntil = 0; c.turnAt = 0; c.settleAt = 0; c.turnedAt = 0; c.turnsMissed = 0; c.turnOwed = 0
            c.wreckedAt = null; c.limpUntil = 0; c.goneMs = 0.0; c.shyMs = 0.0; c.prey = null; c.preyUntil = 0; c.braveUntil = 0; c.easeUntil = 0; c.stuckFrom = 0; c.struggles = 0
            c.energy = c.stats.maxEnergy
            c.knockouts = 0; c.outUntil = 0; c.disabledUntil = 0; c.pulledUntil = 0; c.hurtAt = 0; c.stripSafeUntil = 0; c.stripReadyAt = 0
            c.finishedAt = null; c.laps = 0; c.lineAt = null; c.bestLap = null; c.lost = false; c.lostAt = 0; c.triedAgain = false; c.rechargeAt = 0
            c.throttle = 0.0; c.pace = 0.0; c.push = 0.0; c.sentSpeed = -1; c.sentFx = null; c.sentLamps = null; c.lampsAt = 0; c.stripLitAt = 0; c.shotAt = 0; c.fast = 0.0; c.outBy = null; c.thinkAt = 0; c.pieceSeen = -1
            c.used.clear()
            c.stripWish = 0; c.stripWishAt = 0
            c.slots.forEach { it.held = false; it.readyAt = 0; it.heat = 0.0; it.overheated = false; it.charge = 0.0; it.nextUseAt = 0; it.actAt = 0 }
        }
        phase = Phase.COUNTDOWN
        phaseAt = now
        lastFree = now
        counted = 0
        bus.log("event=match_setup mode=${s.mode} target=${s.target} tier=${s.tier} limit=${s.speedLimit} layout=${layout?.id}")
        who.forEach { c -> bus.log("event=seat car=${c.e.id} drives=${when (c.e.role) { Role.HUMAN -> "player"; Role.FRIEND -> "player_2"; else -> "game" }} model=${c.e.model.id} items=${c.slots.joinToString(",") { it.item.id }}") }
    }

    private fun go(now: Long) {
        val s = setup ?: return
        phase = Phase.RUNNING
        startedAt = now
        active().forEach { c ->
            c.lapStart = now
            c.barAt = now
            // Until a car has read a code it does not know where the middle of the road is.
            if (!c.offsetKnown) bus.calibrate(c.e.id)
            val (lo, hi) = spec.firstShotS[s.traits.aggressive] ?: (3.0 to 5.0)
            c.firstShotAt = now + ((lo + rng.nextDouble() * (hi - lo)) * 1000 * (1 - s.edge.firstShot)).toLong()
        }
        bus.log("event=match_go")
        human()?.let { bus.cue(Cue.GO, it.e.id) }
    }

    /** @param home the cars drive back to the starting line, as after a race that was finished. Before the start they have not left it yet. */
    fun stop(now: Long, home: Boolean = false) {
        stopHoming(now)
        if (phase == Phase.SCANNING) { finishScan(null, "Scan stopped."); message = null; return }
        val back = home && phase == Phase.RUNNING
        halt(now, back)
        phase = Phase.IDLE
        bus.log("event=match_stopped home=$back")
        if (back) sendHome(now)
    }

    /** Every car lets go of everything and stops. @param settle it will drive on in a moment, so it must know which lane it is in */
    private fun halt(now: Long, settle: Boolean) {
        active().forEach { release(it); if (settle) { settle(it, now); it.outUntil = 0 }; drive(it, 0); it.ramUntil = 0; it.turnAt = 0; it.settleAt = 0; it.turnOwed = 0; hush(it, now) }
        close = false
    }

    private fun finish(now: Long, winner: Car) {
        endOrder = order().map { it.e.id }
        phase = Phase.FINISHED
        phaseAt = now
        halt(now, settle = true)
        this.winner = winner.e.id
        showUntil = now + SHOW_MS
        sendHome(now)
        val me = human() ?: return
        result = Result(winner === me, setup!!, (winner.finishedAt ?: now) - startedAt, layout, me.e.model, active().filter { it !== me }.map { it.e.model }, me.used.toSet(), beaten(me, winner), driver(Role.FRIEND)?.let { Duel(winner.e.role, better(me, it, winner)) })
        bus.cue(if (winner.e.role.person) Cue.WON else Cue.LOST, me.e.id)
        bus.log("event=match_end winner=${winner.e.id} ms=${result!!.durationMs}")
    }

    /** You beat everyone who is behind you at the end. Equal knockouts beat nobody, except that whoever won has beaten all. */
    private fun beaten(me: Car, winner: Car): Map<String, Boolean> {
        val order = order()
        return order.filter { it.e.who != null && (it === winner || me === winner || setup!!.mode.byLaps || setup!!.mode == Mode.DERBY || it.knockouts != me.knockouts) }
            .associate { it.e.who!! to (it !== winner && (me === winner || order.indexOf(me) < order.indexOf(it))) }
    }

    /** Which of the two people did better, by the same rule as [beaten]. */
    private fun better(me: Car, friend: Car, winner: Car): Role? {
        val order = order()
        return when {
            winner === me || winner === friend -> winner.e.role
            setup!!.mode == Mode.BATTLE && me.knockouts == friend.knockouts -> null
            else -> if (order.indexOf(me) < order.indexOf(friend)) Role.HUMAN else Role.FRIEND
        }
    }

    fun dismiss() { if (phase == Phase.FINISHED) { phase = Phase.IDLE; result = null } }

    // ---- back to the starting line ----

    /** After a race every car that is still on the track drives on slowly and lines up behind the starting line, two side by side. */
    private fun sendHome(now: Long) {
        val t = track ?: return
        active().forEach { it.restsAt = null; it.sure = false; it.going = !it.lost && !it.linkDown }
        homeFrom = now + HOME_PAUSE_MS
        homeUntil = homeFrom + (t.length * 1_000_000 / HOME_MM * 1.4).toLong() + 6_000
        if (homing) bus.log("event=home_start cars=${active().filter { it.going }.joinToString(",") { it.e.id }}")
    }

    /**
     * The race is over: forget a lane change that is not finished. A car only moves sideways while it drives, so one that stops
     * in the middle would finish the change when it sets off again, perhaps into a car beside it.
     */
    private fun settle(c: Car, now: Long) {
        if (c.lost || c.linkDown) return
        val at = if (now < c.laneUntil && c.sentSpeed > 0) offset(c, now) else c.heardOffset ?: c.offset
        val lane = nearestLane(at)
        if (lane == c.lane && now >= c.laneUntil && at == c.offset) return
        c.lane = lane
        c.offset = LANES[lane]
        c.laneUntil = 0
        bus.lane(c.e.id, LANES[lane])
    }

    private fun driveHome(now: Long) {
        if (!homing) return
        val t = track ?: return stopHoming(now)
        active().filter { it.going }.forEach { c ->
            checkLost(c, now)
            // Someone picked it up, or it cannot be reached. It must not drive off by itself when it is put down again.
            if (c.lost || c.linkDown) { c.going = false; bus.log("event=home_gave_up car=${c.e.id} lost=${c.lost}") }
        }
        if (now >= homeUntil) return stopHoming(now)
        if (now < homeFrom) return
        val line = t.distance(max(t.line, 0), 0.0)
        val row = active().maxOf { it.e.model.lengthM } + HOME_GAP_M
        val free = active().indices.map { HOME_FIRST_M + it / 2 * row to if (it % 2 == 0) 0 else LANES.lastIndex }.toMutableList()
        active().filter { !it.going && it.restsAt != null }.forEach { c -> free.minByOrNull { (back, lane) -> abs(back - t.ahead(c.restsAt!!, line)) * 10 + abs(lane - c.lane) }?.let { free.remove(it) } }
        // The one that gets there first takes the front row. A car whose place is not known yet comes last.
        val queue = (active().filter { it.going }.map { c -> c to (distance(c, now)?.takeIf { !c.turned }?.let { t.ahead(it, line) } ?: Double.MAX_VALUE) }
            .sortedWith(compareBy({ it.second }, { it.first.e.id })))
        // Cars that stopped side by side leave one after the other, so that each has room to change lanes.
        queue.forEachIndexed { i, (c, _) -> c.waits = c.sentSpeed <= 0 && queue.take(i).any { (o, _) -> place(o, now)?.let { d -> t.ahead(place(c, now) ?: return@let null, d) < longest(o, c) + HOME_GAP_M } == true } }
        val coming = ArrayDeque(queue)
        for ((back, spots) in free.groupBy({ it.first }, { it.second }).toSortedMap()) {
            // Two that come in together keep their sides, so that they never have to cross.
            val pair = spots.mapNotNull { coming.removeFirstOrNull() }
            val lanes = if (pair.size == spots.size) spots.sorted() else spots.sortedBy { lane -> pair.minOfOrNull { abs(it.first.lane - lane) } ?: 0 }
            pair.sortedBy { offset(it.first, now) }.zip(lanes).forEach { (p, lane) -> homeward(p.first, p.second, back, lane, now) }
        }
        if (!homing) stopHoming(now)
    }

    private fun homeward(c: Car, left: Double, back: Double, lane: Int, now: Long) {
        val t = track ?: return
        if (c.waits) return
        if (c.sentSpeed <= 0) {
            c.tracker?.index?.let { c.barAt = now - (c.stoodAt.coerceIn(0.0, 0.95) * t.pieceLength(it) * 1_000_000 / HOME_MM).toLong() }
            drive(c, HOME_MM)
            return
        }
        if (c.turned && now - homeFrom > LANE_MS && now >= c.laneUntil) { turnRound(c, now); c.laneUntil = now + LANE_MS; return }
        if (left < Double.MAX_VALUE && (left <= back + HOME_STOP_M || room(c, offset(c, now), now) { it.restsAt != null } < HOME_STOP_M * 2)) { rest(c, now); return }
        // Close behind another car it drops back. The game's idea of where it is on the piece must not jump with its speed.
        val mm = if (room(c, offset(c, now), now) { it.going } < HOME_GAP_M) HOME_SLOW_MM else HOME_MM
        if (mm != c.sentSpeed) { val f = frac(c, now); drive(c, mm); c.tracker?.index?.let { c.barAt = now - (f * t.pieceLength(it) * 1_000_000 / mm).toLong() } }
        if (left > HOME_SORT_M || c.lane == lane || now < c.laneUntil) return
        val next = if (lane > c.lane) 1 else -1
        val beside = active().any { o -> o !== c && !o.lost && o.tracker?.index != null && abs(offset(o, now) - LANES[c.lane + next]) < ABREAST_MM && place(o, now)?.let { d -> val g = t.ahead(place(c, now) ?: d, d); minOf(g, t.length - g) < longest(o, c) + HOME_GAP_M } == true }
        if (!beside) moveLane(c, next, now)
    }

    private fun place(c: Car, now: Long) = c.restsAt ?: distance(c, now)
    private fun longest(a: Car, b: Car) = max(a.e.model.lengthM, b.e.model.lengthM)

    /** Free road in front of a car, up to the nearest of [which] on its side of the road. */
    private fun room(c: Car, at: Float, now: Long, which: (Car) -> Boolean): Double {
        val t = track ?: return Double.MAX_VALUE
        val me = place(c, now) ?: return Double.MAX_VALUE
        return active().filter { it !== c && which(it) && abs(offset(it, now) - at) < ABREAST_MM }.mapNotNull { o -> place(o, now)?.let { t.ahead(me, it) - longest(o, c) - if (o.restsAt != null && !o.sure) HOME_UNSURE_M else 0.0 } }.minOrNull() ?: Double.MAX_VALUE
    }

    private fun rest(c: Car, now: Long) {
        c.restsAt = distance(c, now)
        c.going = false
        drive(c, 0)
        bus.log("event=home car=${c.e.id} lane=${c.lane}")
    }

    /** Stops cars that are still on their way. */
    fun stopHoming(now: Long) {
        cars.values.filter { it.going }.forEach { it.going = false; drive(it, 0); bus.log("event=home_stopped car=${it.e.id}") }
        nextRoster?.let { nextRoster = null; setRoster(it) }
    }

    // ---- what the cars report ----

    fun onTransition(id: String, leftCm: Int, rightCm: Int, now: Long) {
        val c = cars[id] ?: return
        found(c)
        if (phase == Phase.SCANNING && c.e.role != Role.OFF) { c.learner.onTransition(leftCm, rightCm)?.let { finishScan(it, "", c.learner.backwards) }; return }
        if (phase != Phase.RUNNING && !c.going) return
        c.barAt = now
        c.run = 0.0
        c.stuckFrom = 0; c.struggles = 0
        c.pieceSeen = -1
        val t = c.tracker ?: return
        t.onTransition()
        if (c.sentSpeed > 0) c.sure = true
        c.stoodAt = 0.15                                    // counts only if it is braking: then it stops soon after this bar
        if (phase != Phase.RUNNING) { if (t.onLine && !c.turned && now > homeFrom && c.sentSpeed > 0) rest(c, now); return }
        progress(c, now, atLine = t.onLine)
    }

    fun onPosition(id: String, piece: Int, reversed: Boolean, offsetMm: Float, now: Long) {
        val c = cars[id] ?: return
        found(c)
        onOffset(id, offsetMm, now)
        if (Pieces.kind(piece) == Kind.UNKNOWN && loggedPieces.add(piece)) bus.log("event=unknown_piece id=$piece treated_as=straight")
        if (phase == Phase.SCANNING) { c.learner.onPosition(piece, reversed); return }
        if (phase != Phase.RUNNING) { if (c.going) c.tracker?.onPosition(piece, reversed); return }
        // A strip that is read but sends no message of its own still counts. The cooldown stops a double hit.
        if (piece in Pieces.STRIPS && c.pieceSeen !in Pieces.STRIPS) onStrip(id, now)
        c.pieceSeen = piece
        c.tracker?.onPosition(piece, reversed)
        progress(c, now, atLine = false)
    }

    fun onOffset(id: String, offsetMm: Float, now: Long) {
        val c = cars[id] ?: return
        if (!offsetMm.isFinite() || abs(offsetMm) > Decode.OFFSET_LIMIT) return
        c.offsetKnown = true
        c.heardOffset = offsetMm
        // Trust the car over the plan, except while it is still changing lanes.
        if (now >= c.laneUntil) { c.offset = offsetMm; c.lane = nearestLane(offsetMm) }
    }

    fun onBattery(id: String, mv: Int) { cars[id]?.batteryMv = mv }

    /**
     * The car says it cannot find the track. That is true when it is lifted or flies off, but a strip or a dirty piece can
     * cause it too, so the car only stops if nothing else is heard from the track for a moment.
     */
    fun onDelocalized(id: String, now: Long) {
        val c = cars[id] ?: return
        if (phase == Phase.SCANNING) c.learner.onLost()
        if (c.lost || c.lostAt != 0L || c.e.role == Role.OFF) return
        c.lostAt = now
        bus.log("event=track_unclear car=$id")
    }

    private fun found(c: Car) {
        c.lostAt = 0
        c.triedAgain = false
        if (!c.lost) return
        c.lost = false
        c.sentSpeed = -1
        c.tracker?.lostTouch()
        bus.log("event=back_on_track car=${c.e.id}")
    }

    private fun checkLost(c: Car, now: Long) {
        // The time the car needs for the next track piece at its speed: a slow car may hear nothing for longer.
        val grace = (LOST_AFTER_MM * 1000L / max(c.sentSpeed, 1)).coerceIn(LOST_MIN_MS, LOST_MAX_MS)
        if (c.lost || c.lostAt == 0L || now - c.lostAt < grace) return
        if (!c.triedAgain && nearStrip(c)) {
            // Some cars stop by themselves when they lose the track. On a strip that is harmless, so ask once more for the same speed.
            c.triedAgain = true
            c.lostAt = now
            c.sentSpeed = -1
            bus.log("event=asked_again car=${c.e.id}")
            return
        }
        c.lost = true
        release(c)
        drive(c, 0)
        tell("${c.e.name} is off the track", now)
        bus.cue(Cue.OFF_TRACK, c.e.id)
        bus.log("event=lost car=${c.e.id}")
    }

    private fun nearStrip(c: Car): Boolean {
        val t = track ?: return false
        val i = c.tracker?.index ?: return false
        return (0..1).any { t.pieces[(i + it) % t.size].kind.let { k -> k == Kind.STRIP || k == Kind.UNKNOWN } }
    }

    /** The player has put a car back on the track. */
    fun putBack(id: String, now: Long) {
        val c = cars[id] ?: return
        if (!c.lost) return
        bus.log("event=put_back car=$id")
        found(c)
        c.lostAt = now          // still counts as unsure until the track is heard again
    }

    fun onLink(id: String, up: Boolean, now: Long) {
        val c = cars[id] ?: return
        if (c.linkDown == !up) return
        c.linkDown = !up
        // The car forgot everything it was told, so all of it is sent again on the next tick.
        c.sentSpeed = -1
        c.sentFx = null
        c.sentLamps = null
        c.lostAt = 0
        c.tracker?.lostTouch()
        if (!up) release(c)
        if (phase == Phase.RUNNING && c.e.role != Role.OFF) tell(if (up) "${c.e.name} is back" else "${c.e.name} dropped out. Reconnecting", now)
        bus.log("event=link car=$id up=$up")
    }

    private fun progress(c: Car, now: Long, atLine: Boolean) {
        val t = c.tracker ?: return
        val s = setup ?: return
        while (c.laps < t.laps) {
            c.laps++
            val ms = now - c.lapStart
            c.lapStart = now
            // A lap time is true only from one seen crossing to the next.
            if ((!t.hasLine || (c.lineAt != null && atLine)) && (c.bestLap == null || ms < c.bestLap!!)) c.bestLap = ms
            c.lineAt = if (atLine) now else null
            bus.log("event=lap car=${c.e.id} lap=${c.laps} ms=$ms")
            if (s.mode.byLaps) bus.cue(if (c.laps == s.target - 1) Cue.LAST_LAP else Cue.LAP, c.e.id)
            if (s.mode.byLaps && c.laps >= s.target && c.finishedAt == null) {
                c.finishedAt = now
                release(c)
                if (firstDoneAt == null) firstDoneAt = now
            }
        }
        if (t.hasLine && c.lineAt == null && atLine) { c.lineAt = now; c.lapStart = now }
    }

    // ---- the speed strip ----

    /** The crossing car keeps exactly the speed it had. Every opponent close to it is knocked out. */
    fun onStrip(id: String, now: Long) {
        val c = cars[id] ?: return
        found(c)
        if (phase == Phase.SCANNING) { c.learner.onStrip(); return }
        // A car that has just been knocked out may still roll onto the strip. That does not count, or both would be out at once.
        if (phase != Phase.RUNNING || c.e.role == Role.OFF || c.finishedAt != null || c.out(now) || now < c.stripReadyAt) return
        c.stripReadyAt = now + spec.strip.cooldownMs
        stripAt = now
        c.stripLitAt = now
        val me = pose(c, now)
        val hit = if (me == null) emptyList() else others(c, now).filter { o ->
            val p = pose(o, now) ?: return@filter false
            val (f, r) = relative(me, p)
            now >= o.stripSafeUntil && abs(f) <= spec.strip.lengthM / 2 + HALF_CAR_M && abs(r) <= spec.strip.halfWidthM
        }
        if (setup?.mode == Mode.DERBY) hit.forEach { o -> o.stripSafeUntil = now + spec.strip.protectedMs; pose(o, now)?.let { bump(Smash.STRIP, o, c, it, spec.derby.strip, now) }; bash(o, c, spec.derby.strip, now) }
        else hit.forEach { o ->
            // Counted from the moment it drives again. On a short track the two cars would otherwise knock each other out on every lap.
            o.stripSafeUntil = now + spec.knockedOutMs + spec.strip.protectedMs
            knockOut(o, c, now, spec.strip.countsAsKnockout, spec.strip.name)
        }
        bus.cue(Cue.STRIP, id)
        bus.log("event=strip car=$id hits=${hit.joinToString(",") { it.e.id }}")
    }

    // ---- driving ----

    /** @param who which of the people driving, here and below */
    fun setThrottle(f: Double, who: Role = Role.HUMAN) { driver(who)?.takeIf { who.person }?.throttle = f.coerceIn(0.0, 1.0) }

    /** -1 is one lane to the left, +1 one lane to the right. */
    fun changeLane(dir: Int, now: Long, who: Role = Role.HUMAN) { if (phase == Phase.RUNNING && who.person) driver(who)?.let { moveLane(it, dir, now) } }

    private fun moveLane(c: Car, dir: Int, now: Long) {
        if ((phase != Phase.RUNNING && !c.going) || c.lost || c.linkDown || c.out(now) || c.turnAt != 0L) return
        val next = (c.lane + dir).coerceIn(0, LANES.lastIndex)
        if (next == c.lane) return
        c.offsetFrom = offset(c, now)
        c.laneBefore = c.lane
        c.lane = next
        c.offset = LANES[next]
        c.laneFrom = now
        c.laneUntil = now + LANE_MS
        bus.lane(c.e.id, LANES[next])
    }

    private fun offset(c: Car, now: Long): Float {
        if (now >= c.laneUntil || c.laneUntil == 0L) return c.offset
        val f = ((now - c.laneFrom).toFloat() / LANE_MS).coerceIn(0f, 1f)
        return c.offsetFrom + (c.offset - c.offsetFrom) * f
    }

    private fun frac(c: Car, now: Long): Double {
        val i = c.tracker?.index ?: return 0.0
        if (close) return (c.run / laneLength(c, i, now)).coerceIn(0.0, 0.95)
        return min(0.95, (now - c.barAt) / 1000.0 * max(c.sentSpeed, 0) / 1000.0 / track!!.pieceLength(i))
    }

    /** The way through a curve is shorter on the inside. */
    private fun laneLength(c: Car, i: Int, now: Long): Double = track!!.pieces[i].let { p -> if (p.turn == 0) track!!.pieceLength(i) else (Track.RADIUS_M + p.turn * roadSide(c, now)) * PI / 2 }

    /** Metres to the right of the middle of the road, seen in the direction of the scan, whichever way the car faces. */
    private fun roadSide(c: Car, now: Long) = offset(c, now) / 1000.0 * (if (c.turned) -1 else 1)

    /** How far along its piece the car is, seen in the direction of the scan. */
    private fun along(c: Car, now: Long) = frac(c, now).let { if (c.turned) 1 - it else it }

    private fun pose(c: Car, now: Long): Pose? = c.tracker?.index?.let { i ->
        if (!c.turned) track?.pose(i, frac(c, now), offset(c, now))
        else track?.pose(i, along(c, now), -offset(c, now))?.let { Pose(it.x, it.y, it.heading + PI) }
    }
    /** Which piece the game believes a car is on. For tests. */
    internal fun pieceOf(id: String) = cars[id]?.tracker?.index
    private fun distance(c: Car, now: Long): Double? = c.tracker?.index?.let { track?.distance(it, along(c, now)) }

    /** Metres from a to b the way a is driving, negative if b is behind it. */
    private fun gap(a: Car, b: Car, now: Long): Double? {
        val t = track ?: return null
        val d = t.ahead(distance(a, now) ?: return null, distance(b, now) ?: return null).let { if (it > t.length / 2) it - t.length else it }
        return if (a.turned) -d else d
    }

    /** Laps and position as one number in metres, for deciding who is in front. */
    private fun covered(c: Car, now: Long): Double {
        val t = track ?: return 0.0
        val tr = c.tracker ?: return 0.0
        val (round, past) = tr.sinceLine ?: return tr.transitions * (t.length / t.size)
        val i = tr.index ?: return 0.0
        // Real lengths, not an average: curves and straights differ, and the cars start on different pieces.
        return round * t.length + (1..past).sumOf { t.pieceLength((i - it + t.size) % t.size) } + along(c, now) * t.pieceLength(i)
    }
    internal fun coveredBy(id: String, now: Long) = cars[id]?.takeIf { it.tracker?.index != null }?.let { covered(it, now) }

    private fun others(c: Car, now: Long) = active().filter { it !== c && !it.lost && !it.linkDown && it.finishedAt == null && !it.out(now) }

    /** Where b is as seen from a: metres ahead, metres to the right. */
    private fun relative(a: Pose, b: Pose): Pair<Double, Double> {
        val dx = b.x - a.x
        val dy = b.y - a.y
        return (dx * cos(a.heading) + dy * sin(a.heading)) to (dx * sin(a.heading) - dy * cos(a.heading))
    }

    // ---- weapons and gadgets ----

    fun press(slot: Int, now: Long, who: Role = Role.HUMAN) { if (who.person) driver(who)?.let { c -> c.slots.getOrNull(slot)?.let { press(c, it, now) } } }
    fun release(slot: Int, now: Long, who: Role = Role.HUMAN) { if (who.person) driver(who)?.let { c -> c.slots.getOrNull(slot)?.let { release(c, it, now) } } }

    private fun usable(c: Car, s: Slot, now: Long) = whyNot(c, s, now) == null

    /** Why a weapon or gadget cannot be used right now, or null if it can. */
    private fun whyNot(c: Car, s: Slot, now: Long): String? = when {
        phase != Phase.RUNNING -> "no match running"
        setup?.mode == Mode.DERBY -> when {
            c.wreckedAt != null -> "wrecked"
            c.lost -> "off the track"
            c.linkDown -> "not connected"
            now < s.readyAt -> "still reloading"
            c.turnAt != 0L || c.settleAt != 0L || (s.item.id == DerbyRule.TURN || s.item.kind == "reverse" && c.turnOwed == 0L) && tooSoon(c, now) -> "turning"
            s.item.id == DerbyRule.TURN && c.turnsMissed >= TURNS_MISSED -> "this car does not turn round"
            else -> null
        }
        setup?.mode?.weapons != true -> "no weapons in this mode"
        c.lost -> "off the track"
        c.linkDown -> "not connected"
        c.out(now) -> "knocked out"
        c.finishedAt != null -> "finished"
        now < s.readyAt -> "still reloading"
        s.overheated -> "overheated"
        c.energy < max(spec.minEnergyToFire, cost(c, s.item)) -> "not enough energy"
        else -> null
    }

    private fun cost(c: Car, i: Item) = if (i.energyCost == 0.0) 0.0 else (i.energyCost + c.stats.energyUse(i.kind)).coerceAtLeast(0.0)

    private fun press(c: Car, s: Slot, now: Long): Boolean {
        val i = s.item
        if (setup?.mode == Mode.DERBY) return derbyMove(c, s, now)
        val no = if (s.held) "already held" else whyNot(c, s, now)
        if (no != null) { if (c.e.role.person) { if (!s.held) bus.cue(Cue.NOT_READY, c.e.id, item = i); bus.log("event=not_used car=${c.e.id} item=${i.id} why='$no'") }; return false }
        c.used.add(i.kind)
        c.energy -= cost(c, i)
        c.rechargeAt = max(c.rechargeAt, now + (i.rechargeDelayS * 1000).toLong())
        when (i.use) {
            Use.TAP -> { shoot(c, i, i.damage, now); s.readyAt = now + (i.cooldownS * c.stats.cooldown(i.kind) * 1000).toLong() }
            Use.HOLD -> { if (i.kind == "reverse") { if (c.turnOwed != 0L) c.turnOwed = 0 else turnRound(c, now) }; bus.cue(Cue.HOLD, c.e.id, item = i); s.held = true; s.heldMs = 0.0; s.reachedMs = 0.0; s.reached = null; s.dealt = 0.0; bus.log("event=hold car=${c.e.id} item=${i.id} ${nearest(c, i, now)}") }
            Use.CHARGE -> { s.held = true; s.charge = 0.0; bus.cue(Cue.CHARGE, c.e.id, item = i) }
        }
        return true
    }

    private fun release(c: Car, s: Slot, now: Long) {
        if (!s.held) return
        letGo(c, s)
        if (s.item.use == Use.CHARGE) fireCharge(c, s, now)
    }

    private fun letGo(c: Car, s: Slot) {
        s.held = false
        // A tap on the button would tell it to turn back while it is still turning, and it would not hear that.
        if (s.item.kind == "reverse") { if (tooSoon(c, lastTick)) c.turnOwed = c.toldToTurn + TURN_AGAIN_MS else turnRound(c, lastTick) }
        bus.cue(Cue.LET_GO, c.e.id, item = s.item)
        if (s.item.use == Use.HOLD) bus.log("event=hold_end car=${c.e.id} item=${s.item.id} held_ms=${s.heldMs.roundToInt()} reached=${s.reached ?: "nobody"} reached_ms=${s.reachedMs.roundToInt()} damage=${"%.1f".format(Locale.ROOT, s.dealt)}${if (s.overheated) " overheated=true" else ""}")
    }

    /** Lets go of everything without firing. */
    private fun release(c: Car) = c.slots.forEach { if (it.held) letGo(c, it); it.charge = 0.0 }

    private fun fireCharge(c: Car, s: Slot, now: Long) {
        val i = s.item
        val part = (s.charge / i.chargeLimitS).coerceIn(0.0, 1.0)
        if (i.kind == "mine") pose(c, now)?.let { mines.add(Mine(c, i, it, now + MINE_ARM_MS, now + MINE_LIFE_MS)); bus.cue(Cue.MINE_LAID, c.e.id, item = i); bus.log("event=mine_laid car=${c.e.id} item=${i.id}") }
        else shoot(c, i, i.damage + i.damagePerChargedS * s.charge, now)
        s.readyAt = now + ((i.cooldownS + (i.cooldownMaxS - i.cooldownS).coerceAtLeast(0.0) * part) * c.stats.cooldown(i.kind) * 1000).toLong()
        s.charge = 0.0
        c.rechargeAt = max(c.rechargeAt, now + (i.rechargeDelayS * 1000).toLong())
    }

    /** Runs held and charging items for one tick. */
    private fun work(c: Car, dt: Double, now: Long) {
        var busy = false
        c.slots.forEach { s ->
            val i = s.item
            if (s.held) {
                busy = true
                val perS = if (i.use == Use.CHARGE) i.chargeEnergyPerS else (i.energyPerS + if (i.energyPerS > 0) c.stats.energyUse(i.kind) else 0.0).coerceAtLeast(0.0)
                c.energy -= perS * dt
                if (i.use == Use.CHARGE) s.charge += dt
                else {
                    s.heat += i.heatUp * dt
                    s.heldMs += dt * 1000
                    hold(c, s, dt, now)
                    if (s.heat >= 1) { s.heat = 1.0; s.overheated = true; if (s.held) letGo(c, s) }
                }
                if (c.energy <= 0 || (i.use == Use.CHARGE && s.charge >= i.chargeLimitS)) { c.energy = max(c.energy, 0.0); release(c, s, now) }
            } else if (s.heat > 0) {
                s.heat -= (if (s.overheated) i.overheatCool else i.coolDown) * dt
                if (s.heat <= 0) { s.heat = 0.0; s.overheated = false }
            }
        }
        if (!busy && now >= c.rechargeAt && !c.out(now)) c.energy = min(c.stats.maxEnergy, c.energy + c.stats.rechargePerS * dt)
    }

    private fun hold(c: Car, s: Slot, dt: Double, now: Long) {
        val i = s.item
        val on = if (i.kind == "tractor") targets(c, i, now).take(1) else if (i.damagePerS > 0) targets(c, i, now) else return
        if (on.isEmpty()) return
        s.reachedMs += dt * 1000
        s.reached = on.first().first.e.id
        on.forEach { (o, far) -> if (i.kind == "tractor") { o.pulledUntil = now + 250; o.pulledBy = i.pull } else s.dealt += hurt(o, c, i.damagePerS * dt * far, i, now) }
    }

    /** For the test log: where the closest opponent is, along the track, and how far this item reaches. */
    private fun nearest(c: Car, i: Item, now: Long): String {
        val reach = "reach=${"%.2f".format(Locale.ROOT, i.reach + c.stats.extraReach(i.kind) * (if (i.behind) -1 else 1))}${if (i.behind) " aims=behind" else ""}"
        val t = track ?: return reach
        val me = distance(c, now) ?: return "nearest=unknown why='own place on the track not known yet' $reach"
        val o = others(c, now).mapNotNull { o -> distance(o, now)?.let { d -> o to t.ahead(me, d).let { if (it > t.length / 2) it - t.length else it } } }.minByOrNull { abs(it.second) } ?: return "nearest=nobody $reach"
        return "nearest=${o.first.e.id} metres_${if (o.second < 0) "behind" else "ahead"}=${"%.2f".format(Locale.ROOT, abs(o.second))} lanes_apart=${abs(o.first.lane - c.lane)} $reach"
    }

    private fun shoot(c: Car, i: Item, damage: Double, now: Long) {
        val hit = targets(c, i, now)
        c.shotAt = now
        bus.cue(if (i.use == Use.CHARGE) Cue.FIRED else Cue.SHOT, c.e.id, item = i)
        val where = nearest(c, i, now)
        val cost = hit.map { (o, far) -> "${o.e.id}:${"%.1f".format(Locale.ROOT, hurt(o, c, damage * far, i, now))}" }
        bus.log("event=shot car=${c.e.id} item=${i.id} hit=${if (cost.isEmpty()) "nobody" else cost.joinToString(",")} $where")
        if (i.splashRadius > 0) hit.firstOrNull()?.let { (o, _) ->
            val p = pose(o, now) ?: return@let
            others(c, now).filter { it !== o }.forEach { n -> pose(n, now)?.let { q -> if (hypot(p.x - q.x, p.y - q.y) <= i.splashRadius) hurt(n, c, i.splashDamage, i, now) } }
        }
    }

    /**
     * Opponents this item reaches right now, nearest first, each with its damage share for distance.
     * @param scale how much further than it really does; only for what a rival believes
     */
    private fun targets(c: Car, i: Item, now: Long, scale: Double = 1.0): List<Pair<Car, Double>> {
        val me = pose(c, now) ?: return emptyList()
        val reach = (i.reach + c.stats.extraReach(i.kind) * (if (i.behind) -1 else 1)) * scale
        val found = others(c, now).mapNotNull { o ->
            val p = pose(o, now) ?: return@mapNotNull null
            val (ahead, r) = relative(me, p)
            val f = if (i.behind) -ahead else ahead
            val d = hypot(f, r)
            val hit = when (i.shape) {
                Shape.BOX -> f > 0 && f <= reach + HALF_CAR_M && abs(r) <= i.halfWidth * scale + HALF_WIDTH_M
                Shape.CONE -> f > 0 && d <= reach + HALF_CAR_M && abs(atan2(r, f)) <= i.coneRad / 2 + atan2(HALF_WIDTH_M, d)
                Shape.CIRCLE -> d <= reach + HALF_CAR_M
                Shape.TRACK_AHEAD -> gap(c, o, now)!! in i.minReach..reach && (i.halfWidth == 0.0 || abs(offset(c, now) - offset(o, now)) / 1000 <= i.halfWidth + HALF_WIDTH_M)
                Shape.SELF -> false
            }
            if (hit) o to d else null
        }.sortedBy { it.second }
        return (if (i.singleTarget) found.take(1) else found).map { (o, d) -> o to (1 - (1 - i.farFactor) * (d / reach).coerceIn(0.0, 1.0)) }
    }

    /** @return the energy it cost the car that was hit */
    private fun hurt(o: Car, by: Car, amount: Double, i: Item, now: Long): Double {
        if (o.out(now) || amount <= 0) return 0.0
        val shield = o.slot("shield")?.takeIf { it.held }?.item
        val through = amount * (1 - (shield?.shieldBlocks ?: 0.0))
        if (shield != null && shield.shieldReflects > 0 && !by.on("shield")) lose(by, o, amount * shield.shieldReflects, now, i)
        val more = if (by.e.role == Role.RIVAL && o.e.role.person) 1 + (setup?.edge?.power ?: 0.0) else 1.0
        return lose(o, by, through * by.stats.damage(i.kind) * more, now, i)
    }

    private fun lose(o: Car, by: Car, amount: Double, now: Long, i: Item): Double {
        if (amount <= 0) return 0.0
        val cost = amount * o.stats.damageTaken
        if (now - o.hurtAt > FLASH_MS / 2) bus.cue(Cue.HIT, o.e.id, by.e.id, i)
        o.energy -= cost
        o.hurtAt = now
        if (o.energy <= 0) knockOut(o, by, now, true, spec.itemName(i))
        return cost
    }

    private fun knockOut(o: Car, by: Car, now: Long, counts: Boolean, how: String) {
        if (o.out(now)) return
        o.energy = 0.0
        o.outUntil = now + spec.knockedOutMs
        o.outBy = by.e.id
        release(o)
        if (counts) by.knockouts++
        tell("$how: ${by.e.name} knocked out ${o.e.name}", now)
        bus.cue(Cue.KNOCKOUT, o.e.id, by.e.id)
        bus.log("event=knockout car=${o.e.id} by=${by.e.id} how='$how' total=${by.knockouts}")
    }

    private fun checkMines(now: Long) {
        val spent = ArrayList<Mine>()
        mines.forEach { m ->
            if (now > m.until) { spent.add(m); return@forEach }
            if (now < m.armedAt) return@forEach
            others(m.from, now).forEach { o ->
                val p = pose(o, now) ?: return@forEach
                if (m !in spent && hypot(p.x - m.pose.x, p.y - m.pose.y) <= m.item.reach + m.from.stats.extraReach("mine")) {
                    spent.add(m)
                    bus.cue(Cue.MINE_HIT, o.e.id, m.from.e.id, m.item)
                    if (!o.on("shield")) { o.disabledUntil = now + (m.item.disabledS * 1000).toLong(); o.disabledMps = m.item.disabledSpeed }
                    bus.log("event=mine_hit car=${o.e.id} by=${m.from.e.id} damage=${"%.1f".format(Locale.ROOT, hurt(o, m.from, m.item.damage, m.item, now))}")
                }
            }
        }
        mines.removeAll(spent.toSet())
    }

    // ---- clock ----

    fun tick(now: Long) {
        val dt = if (lastTick == 0L) 0.0 else ((now - lastTick) / 1000.0).coerceIn(0.0, 0.5)
        lastTick = now
        when (phase) {
            Phase.SCANNING -> {
                if (now - phaseAt > SCAN_LIMIT_MS) finishScan(null, "No full lap was read in ${SCAN_LIMIT_MS / 60_000} minutes. Check that every piece is clipped together and wipe the track and the car's sensor, then scan again.")
                else active().forEach { checkLost(it, now); drive(it, if (it.lost) 0 else SCAN_MM) }
            }
            Phase.COUNTDOWN -> {
                val n = ((COUNTDOWN_MS - (now - phaseAt) + 999) / 1000).toInt()
                if (n != counted && n > 0) { counted = n; human()?.let { bus.cue(Cue.COUNT, it.e.id) } }
                if (now - phaseAt >= COUNTDOWN_MS) go(now)
            }
            Phase.RUNNING -> running(now, dt)
            Phase.IDLE, Phase.FINISHED -> driveHome(now)
        }
        if (phase != Phase.SCANNING) cars.values.forEach { if (it.turnOwed != 0L && now >= it.turnOwed) { it.turnOwed = 0; if (!it.linkDown) turnRound(it, now) } }
        if (news != null && now - newsAt > NEWS_MS) news = null
        cars.values.forEach { lights(it, now, dt) }
    }

    private fun running(now: Long, dt: Double) {
        val s = setup ?: return
        val on = active()
        if (s.mode == Mode.DERBY) { on.forEach { checkLost(it, now) }; return derby(on, s, now, dt) }
        on.forEach { c ->
            checkLost(c, now)
            if (c.outUntil != 0L && now >= c.outUntil) { bus.cue(Cue.BACK_IN, c.e.id); c.outUntil = 0; c.energy = c.stats.maxEnergy }
        }
        if (s.mode.weapons) { on.forEach { work(it, dt, now) }; checkMines(now) }
        holdTogether(on, s, now)
        on.forEach { c ->
            if (c.e.role == Role.RIVAL) think(c, s, now)
            drive(c, wantedSpeed(c, s, now))
        }
        if (s.mode.byLaps) {
            val left = on.count { it.finishedAt == null }
            if (firstDoneAt != null && (left <= 1 || now - firstDoneAt!! > FINISH_WAIT_MS)) finish(now, on.filter { it.finishedAt != null }.minBy { it.finishedAt!! })
        } else on.filter { it.knockouts >= s.target }.maxByOrNull { it.knockouts }?.let { finish(now, it) }
    }

    /** The original's catch-up: the car behind gets faster and the car in front slower, by how far apart they are. */
    private fun holdTogether(on: List<Car>, s: Setup, now: Long) {
        val live = on.filter { !it.lost && !it.linkDown && it.finishedAt == null }
        val best = if (s.mode.byLaps) on.maxOf { it.laps } else on.maxOf { it.knockouts }
        val rule = spec.catchUp(s.mode, best.toDouble() / s.target)
        if (!rule.on || live.size < 2) { on.forEach { it.push = 0.0 }; return }
        // Unsure where one of them is: leave things as they are until its next code.
        if (live.any { it.tracker?.index == null }) return
        val place = live.associateWith { covered(it, now) }
        val front = live.maxOf { place.getValue(it) }
        val back = live.minOf { place.getValue(it) }
        live.forEach { c ->
            val gap = if (place.getValue(c) == front) front - back else front - place.getValue(c)
            val share = ((gap - rule.noneAtM) / (rule.fullAtM - rule.noneAtM)).coerceIn(0.0, 1.0) * rule.maxChange
            // Later in the campaign a rival in front is no longer held up for you, and you no longer get faster behind it.
            val inFront = place.getValue(c) == front
            val ease = if ((c.e.role == Role.RIVAL) == inFront) 1 - s.edge.noWaiting else 1.0
            val goal = ease * if (inFront) -share * rule.frontShare else share * (1 - rule.frontShare)
            c.push += (goal - c.push) * CATCH_UP_EASE
        }
    }

    /** Throttle to share of top speed, along the original's curve. */
    private fun curve(nodes: List<Pair<Double, Double>>, x: Double): Double {
        val i = nodes.indexOfLast { it.first <= x }.coerceIn(0, nodes.size - 2)
        val (x0, y0) = nodes[i]
        val (x1, y1) = nodes[i + 1]
        return y0 + (y1 - y0) * ((x - x0) / (x1 - x0)).coerceIn(0.0, 1.0)
    }

    /** A car's top speed in this match. A rival that has learnt to may use as much as yours has, so nothing goes faster than you already do. */
    private fun topOf(c: Car, r: SpeedRule, s: Setup): Double {
        val own = c.stats.extraSpeed
        val yours = if (c.e.role == Role.RIVAL) human()?.stats?.extraSpeed ?: 0.0 else 0.0
        return r.topMps + own + max(0.0, yours - own) * s.edge.speed
    }

    private fun wantedSpeed(c: Car, s: Setup, now: Long): Int {
        val r = rule ?: return 0
        if (c.lost || c.finishedAt != null || c.out(now)) return 0
        val top = topOf(c, r, s)
        var v = if (c.e.role.person) (if (c.throttle <= 0.03) return 0 else max(curve(r.curve, c.throttle) * top, spec.minSpeedMps)) else c.pace * top
        if (c.push != 0.0) v *= 1 + c.push
        c.slots.forEach { if (it.held && it.item.kind == "boost") v += it.item.boost }
        if (now < c.pulledUntil) v *= 1 - c.pulledBy
        if (c.on("brake")) v = min(v, spec.minSpeedMps)
        if (now < c.disabledUntil) v = min(v, c.disabledMps)
        return (v * s.speedLimit * 1000).roundToInt().coerceIn(0, MAX_MM)
    }

    private fun drive(c: Car, mm: Int) {
        if (c.linkDown) return
        if (c.sentSpeed >= 0 && (c.sentSpeed == mm || (mm != 0 && abs(c.sentSpeed - mm) < SPEED_STEP_MM))) return
        // Where it comes to rest on its piece: it rolls on while it brakes.
        if (mm == 0 && c.sentSpeed > 0) c.stoodAt = c.tracker?.index?.let { frac(c, lastTick) + (c.sentSpeed / 1000.0).let { v -> v * v / (2 * BRAKE / 1000.0) } / track!!.pieceLength(it) } ?: 0.0
        c.sentSpeed = mm
        // Hard acceleration makes a worn battery's voltage collapse and the car switch itself off.
        val weak = (c.batteryMv ?: 5000) < WEAK_MV
        bus.speed(c.e.id, mm, if (mm == 0) BRAKE else if (weak || phase == Phase.SCANNING || c.going) GENTLE_ACCEL else ((rule?.accel ?: 1.5) * 1000).toInt())
    }

    // ---- lights ----

    private fun just(at: Long, ms: Long, now: Long) = at != 0L && now - at < ms

    /** The first one over the line starts celebrating at once, while the others are still driving. */
    private fun celebrates(c: Car, now: Long) = when (phase) {
        Phase.RUNNING -> c.finishedAt != null && c.finishedAt == firstDoneAt
        Phase.FINISHED -> c.e.id == winner && now < showUntil
        else -> false
    }

    /** One more lap, or one more knockout, and it has won. */
    private fun nearlyThere(c: Car) = setup?.let { it.target > 1 && it.mode != Mode.DERBY && (if (it.mode.byLaps) c.laps else c.knockouts) == it.target - 1 } == true

    private fun topLight(c: Car, now: Long): LightFx = when {
        !lightsOn -> LightFx.DARK
        c.e.role == Role.OFF -> LightFx.TEAM
        phase == Phase.COUNTDOWN -> LightFx.READY
        celebrates(c, now) -> LightFx.WIN
        phase != Phase.RUNNING -> LightFx.TEAM
        c.out(now) -> LightFx.OUT
        just(c.hurtAt, FLASH_MS, now) -> LightFx.HIT
        just(c.stripLitAt, STRIP_LIT_MS, now) -> LightFx.STRIP
        c.on("shield") -> LightFx.SHIELD
        c.on("boost") || now < c.ramUntil -> LightFx.BOOST
        nearlyThere(c) -> LightFx.LAST
        else -> LightFx.TEAM
    }

    private fun lampLights(c: Car, now: Long): LampFx {
        val braking = c.fast - max(c.sentSpeed, 0) > BRAKE_LIT_MM
        return when {
            !lightsOn || c.e.role == Role.OFF -> LampFx.OFF
            phase == Phase.COUNTDOWN -> LampFx.READY
            celebrates(c, now) -> LampFx.WIN
            phase == Phase.SCANNING || c.going -> if (braking) LampFx.BRAKE else LampFx.DRIVE
            phase != Phase.RUNNING -> LampFx.OFF
            c.out(now) || c.lost -> LampFx.OUT
            just(c.hurtAt, FLASH_MS, now) -> LampFx.HIT
            just(c.shotAt, SHOT_LIT_MS, now) || c.slots.any { it.held && it.item.attack && it.item.use == Use.HOLD } -> LampFx.SHOT
            braking || c.on("brake") || now < c.disabledUntil -> LampFx.BRAKE
            c.on("boost") || now < c.ramUntil -> LampFx.BOOST
            setup?.mode == Mode.DERBY && c.health < spec.derby.flickerBelow -> LampFx.HURT
            else -> LampFx.DRIVE
        }
    }

    /** Tells a car about its lights, only when something changes and never faster than a slow link can take it. */
    private fun lights(c: Car, now: Long, dt: Double) {
        c.fast = max(max(c.sentSpeed, 0).toDouble(), c.fast - BRAKE_FADE * dt)
        if (c.linkDown) return
        // Before the first race the top light belongs to the car itself: on the charger it shows how the charging goes.
        if ((phase == Phase.IDLE || c.e.role == Role.OFF) && c.sentFx == null && c.sentLamps == null) return
        val top = topLight(c, now)
        if (top != c.sentFx) { c.sentFx = top; bus.lights(c.e.id, top, c.e.rgb) }
        val lamps = lampLights(c, now)
        if (lamps != c.sentLamps && now - c.lampsAt >= LAMPS_GAP_MS) { c.sentLamps = lamps; c.lampsAt = now; bus.lamps(c.e.id, lamps) }
    }

    // ---- rivals ----

    private fun think(c: Car, s: Setup, now: Long) {
        if (now < c.thinkAt || c.lost || c.linkDown || c.out(now)) return
        val t = s.traits
        c.thinkAt = now + max(THINK_MS, ((spec.minReactionS[t.skilled] ?: 0.5) * 1000 * (1 - s.edge.reaction)).toLong())
        val top = rule?.let { topOf(c, it, s) } ?: 1.5
        // On its own a slow driver keeps to a set speed; the others go as fast as they dare.
        val cruise = (spec.cruiseMps[t.speedy]?.let { min(1.0, it / top) } ?: PACE[t.speedy] ?: 0.8).let { it + (1 - it) * s.edge.pace }
        c.pace = cruise * (0.97 + rng.nextDouble() * 0.06)
        if (distance(c, now) == null) return
        val near = others(c, now).mapNotNull { o -> gap(c, o, now)?.let { o to it } }
        val closest = near.minByOrNull { abs(it.second) }
        val ahead = near.filter { it.second >= 0 }.minByOrNull { it.second }

        if (s.mode == Mode.BATTLE && closest != null) {
            // Hunts whoever is in front down to its favourite distance, and eases off when they are behind so that the fight comes back together.
            val want = ((c.slots.filter { it.item.attack }.maxOfOrNull { it.item.reach } ?: 0.5) * (spec.followShare[t.aggressive] ?: 0.3)).coerceIn(0.15, 1.2)
            val hunt = max(cruise, HUNT)
            c.pace = (if (closest.second > want) hunt * 1.12 else if (closest.second < 0) cruise * (0.8 - 0.35 * s.edge.line) else cruise * 0.95).coerceAtMost(1.0)
        }
        if (closest != null) mindTheStrip(c, closest.first, closest.second, t, now)

        val behind = near.filter { it.second in -SIDESTEP_M..0.0 && it.first.lane == c.lane }
        if (s.mode.weapons && s.edge.evade > 0 && behind.isNotEmpty() && c.slots.none { it.held } && (ahead == null || ahead.second > SIGHT_M) && rng.nextDouble() < s.edge.evade) swerve(c, side(c), now)      // out of its sights before it fires
        else if (ahead != null && ahead.second < 0.45 && ahead.first.lane == c.lane) {
            val line = s.mode == Mode.BATTLE && rng.nextDouble() < 0.6
            if (!line && ahead.first.sentSpeed <= c.sentSpeed + 50) swerve(c, side(c), now)
        } else if (s.mode.weapons && ahead != null && ahead.second < 1.2 && ahead.first.lane != c.lane && rng.nextDouble() < 0.5 + 0.5 * s.edge.line) {
            swerve(c, if (ahead.first.lane > c.lane) 1 else -1, now)
        } else if (now - c.hurtAt < 800 && c.hurtAt != 0L && rng.nextDouble() < (spec.evade[t.evasive] ?: 0.0).let { it + max(0.0, EVADE_BEST - it) * s.edge.evade }) swerve(c, side(c), now)
        else favouriteLane(c, t, s.edge.line)?.takeIf { it != c.lane && rng.nextDouble() < 0.5 + 0.5 * s.edge.line }?.let { swerve(c, if (it > c.lane) 1 else -1, now) } ?: run { if (rng.nextDouble() < 0.04) swerve(c, side(c), now) }

        if (s.mode.weapons) useItems(c, s, now, near)
    }

    /** Rivals do not turn into each other. Against you they still may, and with a single rival nothing is different. */
    private fun swerve(c: Car, dir: Int, now: Long) {
        val next = (c.lane + dir).coerceIn(0, LANES.lastIndex)
        val taken = active().any { o -> o !== c && !o.lost && o.e.role == Role.RIVAL && (o.lane == next || abs(offset(o, now) - LANES[next]) < ABREAST_MM) && gap(c, o, now)?.let { abs(it) < longest(o, c) + HOME_GAP_M } == true }
        if (!taken) moveLane(c, dir, now)
    }

    private fun side(c: Car) = if (c.lane == 0) 1 else if (c.lane == LANES.lastIndex) -1 else if (rng.nextBoolean()) 1 else -1

    /** Where this driver likes to be: beginners anywhere, relaxed drivers in the middle, fast ones on the inside of the next curve. */
    private fun favouriteLane(c: Car, t: Traits, learnt: Double): Int? {
        val tr = track ?: return null
        val i = c.tracker?.index ?: return null
        if (t.speedy == "novice" && learnt < 0.2) return null
        if (t.speedy in SLOW && learnt < 0.4) return c.lane.coerceIn(1, 2)
        val turn = (0..2).firstNotNullOfOrNull { k -> tr.pieces[(i + k) % tr.size].turn.takeIf { it != 0 } } ?: return null
        val inside = if (t.speedy == "normal" && learnt < 0.6 || t.speedy in SLOW) 1 else 0
        return if (turn > 0) inside else LANES.lastIndex - inside
    }

    /**
     * Crossing the strip beside someone knocks them out, so a rival that wants to closes the gap before it, and one that does not
     * drops back when you are about to cross. Only its pace changes, never above the match's top speed.
     */
    private fun mindTheStrip(c: Car, you: Car, gap: Double, t: Traits, now: Long) {
        val tr = track ?: return
        val style = spec.stripStyles[t.strip] ?: return
        if (!tr.hasStrip || t.strip == "never_use") return
        if (now >= c.stripWishAt) {
            c.stripWishAt = now + STRIP_WISH_MS
            c.stripWish = if (rng.nextDouble() < style.goForIt) 1 else if (rng.nextDouble() < style.keepAway) -1 else 0
        }
        fun toStrip(x: Car) = distance(x, now)?.let { d -> tr.pieces.indices.filter { tr.pieces[it].kind == Kind.STRIP }.minOf { tr.ahead(d, tr.distance(it, 0.0)) } }
        val mine = toStrip(c) ?: return
        val yours = toStrip(you) ?: return
        val reach = spec.strip.lengthM / 2
        val goes = c.stripWish > 0 && abs(gap) < 1.5 || style.timesIt && c.stripWish == 0 && abs(gap) < 0.5
        if (goes && mine < 2.0 && now >= you.stripSafeUntil) c.pace = if (gap > reach / 2) 1.0 else if (gap < -reach / 2) c.pace * 0.7 else c.pace
        else if (c.stripWish < 0 && yours < 0.8 && abs(gap) < reach * 2) c.pace *= 0.7
    }

    private fun turnRound(c: Car, now: Long) {
        val tr = c.tracker ?: return
        // It drives back over the part of the piece it has already done.
        val done = frac(c, now)
        val i = tr.index
        if (i != null && close) c.run = ((1 - done) * laneLength(c, i, now)).coerceAtLeast(0.0)
        tr.turnRound()
        if (i != null && c.sentSpeed > 0) c.barAt = now - ((1 - done) * track!!.pieceLength(i) * 1_000_000 / c.sentSpeed).toLong()
        // Its own left and right change places too.
        c.offset = -c.offset; c.offsetFrom = -c.offsetFrom; c.lane = LANES.lastIndex - c.lane
        c.toldToTurn = now
        bus.turnRound(c.e.id)
        bus.log("event=turn_round car=${c.e.id} against_scan=${c.turned}")
    }

    // ---- demolition derby ----

    private fun derby(on: List<Car>, s: Setup, now: Long, dt: Double) {
        val r = spec.derby
        bumps.removeAll { now - it.at > BUMPS_MS }
        on.forEach { c -> follow(c, now, dt); if (c.wreckedAt == null) { notHiding(c, now, dt); free(c, now) } }
        notThrough(on, now)
        crashes(on, s, now)
        on.forEach { c ->
            if (c.wreckedAt == null && !c.lost && !c.linkDown) { if (c.turnAt == 0L && c.e.role == Role.RIVAL) hunt(c, s, now); turning(c, now) }
            drive(c, derbySpeed(c, s, now))
        }
        lastFree = now
        on.forEach { hush(it, now) }
        val left = on.filter { it.wreckedAt == null }
        val people = on.filter { it.e.role.person }
        if (left.size <= 1) finish(now, left.firstOrNull() ?: on.maxBy { it.wreckedAt!! })
        // Nobody wants to watch for minutes after their own car broke.
        else if (people.all { it.wreckedAt != null && now - it.wreckedAt!! > r.watchMs }) finish(now, left.maxBy { it.health })
    }

    /** Works out how fast a car really is by now, and how far it has come since the last bar. */
    private fun follow(c: Car, now: Long, dt: Double) {
        val want = max(c.sentSpeed, 0) / 1000.0
        val most = (if (want < c.mps) BRAKE / 1000.0 else rule?.accel ?: 1.5) * dt
        c.mps += (want - c.mps).coerceIn(-most, most)
        c.run += c.mps * dt
        c.rush = max(c.mps, c.rush - RUSH_FADE * dt)
        val t = c.tracker ?: return
        // Two codes read the wrong way round: the car did not turn when it was told to, or it was put down facing the other way.
        if (t.wrongWay >= 2 && c.turnAt == 0L) {
            if (c.turnedAt != 0L && now - c.turnedAt < TURN_SEEN_MS) { c.turnsMissed++; if (c.turnsMissed == TURNS_MISSED) tell("${c.e.name} does not turn round", now) }
            t.turnRound(); t.unsure()
            c.offset = -c.offset; c.offsetFrom = -c.offsetFrom; c.lane = nearestLane(c.offset)
            bus.log("event=faces_the_other_way car=${c.e.id} missed=${c.turnsMissed} against_scan=${c.turned}")
        } else if (c.turnedAt != 0L && t.wrongWay == 0 && now - c.turnedAt > TURN_SEEN_MS) { c.turnedAt = 0; c.turnsMissed = 0 }
    }

    /** A car that is told to drive but passes no bar is jammed against another one. It cannot steer without rolling, so it turns round on the spot. */
    private fun free(c: Car, now: Long) {
        if (c.lost || c.linkDown || c.sentSpeed < STUCK_MM || now < c.holdUntil || c.turnAt != 0L) { if (c.stuckFrom != 0L) c.stuckFrom += now - lastFree; return }
        if (c.stuckFrom == 0L) c.stuckFrom = now
        // The longest piece at this speed, and as much again.
        if (now - c.stuckFrom < STUCK_MS + 2 * Track.STRAIGHT_M * 1_000_000 / c.sentSpeed) return
        c.stuckFrom = now
        if (c.struggles < TRIES) c.struggles++
        bus.log("event=stuck car=${c.e.id} tries=${c.struggles}")
        if (canTurn(c, now)) { tell("${c.e.name} is stuck and turns round", now); spin(c, now) } else tell("${c.e.name} is stuck. Lift it over whatever is in the way", now)
    }

    /** However the reckoning goes, a car is never further than the one it is pushing. */
    private fun notThrough(on: List<Car>, now: Long) {
        for (c in on) for (o in on) {
            if (c === o || c.wreckedAt != null || c.lost || o.lost || c.mps <= o.mps || (o.turned != c.turned && o.wreckedAt == null) || abs(roadSide(c, now) - roadSide(o, now)) > SAME_LANE_M) continue
            val g = gap(c, o, now) ?: continue
            val over = longest(c, o) - g
            if (g > 0 && over > 0) c.run = (c.run - over).coerceAtLeast(0.0)
        }
    }

    /** Off the track or out of reach nobody can hit it, so after a while that costs damage too. */
    private fun notHiding(c: Car, now: Long, dt: Double) {
        if (!c.lost && !c.linkDown && c.struggles < TRIES) {
            c.goneMs = 0.0
            c.shyMs += dt * 1000
            if (c.shyMs > spec.derby.cowardMs) bash(c, null, spec.derby.cowardPerS * spec.derby.damageTimes(setup!!.target) * dt, now, quiet = true)
            return
        }
        c.goneMs += dt * 1000
        if (c.goneMs > spec.derby.graceMs) bash(c, null, spec.derby.gonePerS * dt, now, quiet = true)
    }

    private fun derbyMove(c: Car, s: Slot, now: Long): Boolean {
        val no = whyNot(c, s, now)
        if (no != null) { if (c.e.role.person) { bus.cue(Cue.NOT_READY, c.e.id, item = s.item); bus.log("event=not_used car=${c.e.id} item=${s.item.id} why='$no'") }; return false }
        s.readyAt = now + (s.item.cooldownS * 1000).toLong()
        if (s.item.id == DerbyRule.RAM) {
            c.ramUntil = now + spec.derby.ramMs
            c.roars = true
            bus.cue(Cue.HOLD, c.e.id, item = s.item)
            bus.log("event=ram car=${c.e.id}")
        } else spin(c, now)
        return true
    }

    /** Brakes first. A car that turns at full speed would slide off, or be past the next bar before the message arrives. */
    private fun spin(c: Car, now: Long) {
        c.ramUntil = 0; c.holdUntil = 0
        c.screeches = true
        bus.cue(Cue.HOLD, c.e.id, item = spec.derby.moves[1])
        c.turnAt = if (c.mps > spec.derby.turnMps + 0.05) now + spec.derby.brakeMs else now
        c.settleAt = 0
    }

    private fun turning(c: Car, now: Long) {
        if (c.turnAt != 0L && now >= c.turnAt) {
            turnRound(c, now)
            c.tracker?.unsure()
            c.laneBefore = LANES.lastIndex - c.laneBefore
            c.turnAt = 0; c.turnedAt = now; c.settleAt = now + spec.derby.settleMs; c.rush = c.mps
        } else if (c.settleAt != 0L && now >= c.settleAt) {
            // The turn takes it out of its lane, so it is told once more where to drive.
            c.settleAt = 0
            if (now >= c.laneUntil) bus.lane(c.e.id, LANES[c.lane])
        }
    }

    /** Ends the sound of a ram or a turn together with it. */
    private fun hush(c: Car, now: Long) {
        if (c.roars && now >= c.ramUntil) { c.roars = false; bus.cue(Cue.LET_GO, c.e.id, item = spec.derby.moves[0]) }
        if (c.screeches && c.turnAt == 0L && c.settleAt == 0L) { c.screeches = false; bus.cue(Cue.LET_GO, c.e.id, item = spec.derby.moves[1]) }
    }

    private fun canTurn(c: Car, now: Long) = c.turnsMissed < TURNS_MISSED && c.turnAt == 0L && !tooSoon(c, now)

    /** It is still busy with the last turn and would not hear about another one. */
    private fun tooSoon(c: Car, now: Long) = c.toldToTurn != 0L && now - c.toldToTurn < TURN_AGAIN_MS

    private fun derbySpeed(c: Car, s: Setup, now: Long): Int {
        val r = spec.derby
        if (c.wreckedAt != null) return if (now < c.limpUntil && !c.lost) (spec.minSpeedMps * 1000).roundToInt() else 0
        if (c.lost) return 0
        if (c.turnAt != 0L || c.settleAt != 0L) return (r.turnMps * 1000).roundToInt()
        if (now < c.holdUntil) return (c.holdMps * 1000).roundToInt()
        val top = topOf(c, rule ?: return 0, s) * (r.slowest + (1 - r.slowest) * c.health)
        var v = if (c.e.role.person) (if (c.throttle <= 0.03) 0.0 else max(curve(rule!!.curve, c.throttle) * top, spec.minSpeedMps)) else c.pace * top
        if (now < c.ramUntil) v += r.ramAdds
        if (now < c.shovedUntil && v > 0) v += SHOVE_MPS
        return (softly(c, v * s.speedLimit, now) * 1000).roundToInt().coerceIn(0, MAX_MM)
    }

    /** Slows a car down just before it runs into another one. The damage goes by the speed it came with. */
    private fun softly(c: Car, v: Double, now: Long): Double {
        var most = v
        active().forEach { o ->
            if (o === c || o.lost || o.linkDown) return@forEach
            // Where they are, and where they are steering to: a change of lanes at the last moment must not end in a crash at full speed.
            val side = listOf(roadSide(o, now), target(o)).minOf { his -> listOf(roadSide(c, now), target(c)).minOf { abs(it - his) } }
            val free = (gap(c, o, now) ?: return@forEach) - longest(o, c)
            // One that is just turning round will come the other way in a moment.
            val meets = o.wreckedAt == null && (o.turned != c.turned) != (o.turnAt != 0L)
            // Neighbours hardly fit past each other.
            if (side > SAME_LANE_M + 0.005) { if (meets && side < 0.06 && free > -2 * longest(o, c) && free < (c.mps + o.mps) * 0.25) most = min(most, spec.derby.softPassing); return@forEach }
            // Nobody passes in the same lane. If the reckoning says they did, it is ahead of the cars.
            if (free < (if (meets) -0.25 else -0.05)) return@forEach
            if (meets) { if (free < 0.25 + (c.mps + o.mps) * 0.25) most = min(most, spec.derby.softHeadOn) }
            else { val his = if (o.wreckedAt != null) 0.0 else o.mps; if (free < 0.08 + (c.mps - his).coerceAtLeast(0.0) * 0.25) most = min(most, his + spec.derby.softClosing) }
        }
        return most
    }

    /** Looks at every two cars and works out whether they have just hit each other. */
    private fun crashes(on: List<Car>, s: Setup, now: Long) {
        if (now - startedAt < spec.derby.calmMs) return
        val here = on.filter { !it.lost && !it.linkDown && it.tracker?.index != null }
        for (i in here.indices) for (k in 0 until i) {
            val a = here[i]; val b = here[k]
            if (a.wreckedAt != null && b.wreckedAt != null || now < (touched[a.e.id to b.e.id] ?: 0L)) continue
            val g = gap(a, b, now) ?: continue
            val side = abs(roadSide(a, now) - roadSide(b, now))
            if (abs(g) > longest(a, b) + TOUCH_M || side > BRUSH_M) continue
            if (crash(a, b, g, side, s, now)) touched[a.e.id to b.e.id] = now + spec.derby.pauseMs
        }
    }

    /** @param g how far b is ahead of a, the way a drives */
    private fun crash(a: Car, b: Car, g: Double, side: Double, s: Setup, now: Long): Boolean {
        val r = spec.derby
        val least = r.leastClosing * s.speedLimit
        val wreck = if (a.wreckedAt != null) a else if (b.wreckedAt != null) b else null
        if (side > SAME_LANE_M) {
            // Neighbours. It is a hit only if one of them is just coming over.
            val by = listOf(a, b).filter { it !== wreck && now < it.laneUntil && it.laneUntil != 0L && abs(roadSide(it, now) - roadSide(if (it === a) b else a, now)) > abs(target(it) - roadSide(if (it === a) b else a, now)) }.maxByOrNull { it.laneFrom } ?: return false
            val o = if (by === a) b else a
            if (abs(g) > longest(a, b) * 0.9) return false
            back(by, now)
            if (wreck != null) { hit(Smash.WRECK, by, by, r.wreck.least, 0.0, now); return true }
            hit(Smash.SIDE, by, o, r.side, r.sideOwn, now)
            return true
        }
        if (wreck != null) {
            val c = if (wreck === a) b else a
            if ((gap(c, wreck, now) ?: return false) < 0 || c.mps < least) return false
            hit(Smash.WRECK, c, c, r.wreck.at(c.rush / s.speedLimit), 0.0, now)
            // It would push on against the wreck for ever, so the crash throws it round.
            if (c.wreckedAt == null) { if (canTurn(c, now)) spin(c, now) else moveLane(c, if (c.lane == LANES.lastIndex) -1 else if (c.lane == 0) 1 else side(c), now) }
            return true
        }
        if (a.turned != b.turned) {
            if (g < -0.05 || a.mps + b.mps < least) return false
            val hurtA = r.headOn.at(b.rush / s.speedLimit); val hurtB = r.headOn.at(a.rush / s.speedLimit)
            // Whoever came with less behind it is thrown round. The other one stands dazed for a moment and lets it go.
            val weak = if (a.rush * r.weight(a.e.model) < b.rush * r.weight(b.e.model)) a else b
            val thrown = if (canTurn(weak, now)) weak else if (weak === a) b else a
            val stays = if (thrown === a) b else a
            hit(Smash.HEAD_ON, if (thrown === a) b else a, thrown, if (thrown === a) hurtA else hurtB, if (thrown === a) hurtB else hurtA, now)
            if (thrown.wreckedAt == null && canTurn(thrown, now)) spin(thrown, now)
            // Neither can turn: past each other, or they would stand nose to nose for good. Each to its own right takes them apart.
            else if (thrown.wreckedAt == null) for (c in listOf(thrown, stays)) moveLane(c, if (c.lane == LANES.lastIndex) -1 else 1, now)
            stays.holdUntil = now + DAZED_MS; stays.holdMps = 0.0; stays.ramUntil = 0
            return true
        }
        val by = if (g >= 0) a else b
        val o = if (by === a) b else a
        if (by.mps - o.mps < least) return false
        val share = r.behind.at((by.rush - o.mps).coerceAtLeast(by.mps - o.mps) / s.speedLimit)
        // It cannot drive through the other one, whatever the reckoning says.
        by.run = (by.run - (longest(a, b) - abs(g)).coerceAtLeast(0.0)).coerceAtLeast(0.0)
        hit(Smash.BEHIND, by, o, share, share * r.behindOwn, now)
        by.holdUntil = now + REBOUND_MS; by.holdMps = o.mps * 0.5
        // A broken car needs a moment to roll away to the side.
        if (o.wreckedAt != null) { by.holdUntil = now + LIMP_MS; by.holdMps = 0.0 }
        o.shovedUntil = now + SHOVE_MS
        return true
    }

    /** Where a car is steering to, metres to the right of the middle seen along the scan. */
    private fun target(c: Car) = LANES[c.lane] / 1000.0 * (if (c.turned) -1 else 1)

    /** The other car was in the way: back to where it came from. */
    private fun back(c: Car, now: Long) {
        c.offsetFrom = offset(c, now)
        c.lane = c.laneBefore
        c.offset = LANES[c.lane]
        c.laneFrom = now; c.laneUntil = now + LANE_MS
        bus.lane(c.e.id, LANES[c.lane])
    }

    /** @param share what the hit costs [o] @param own what it costs [by] */
    private fun hit(how: Smash, by: Car, o: Car, share: Double, own: Double, now: Long) {
        val r = spec.derby
        val byRams = now < by.ramUntil; val oRams = now < o.ramUntil
        val more = r.weight(by.e.model) / r.weight(o.e.model)
        val headOn = how == Smash.HEAD_ON
        val his = share * (if (byRams && by !== o) r.ramTimes else 1.0) * (if (by === o) 1.0 else more)
        val mine = own * (if (headOn) (if (oRams) r.ramTimes else 1.0) else if (byRams) r.ramOwnTimes else 1.0) / more
        if (how != Smash.WRECK) { by.shyMs = 0.0; if (headOn) o.shyMs = 0.0 }
        val times = r.damageTimes(setup!!.target)
        pose(o, now)?.let { bump(how, o, by, it, his * times, now) }
        bus.cue(Cue.CRASH, o.e.id, by.e.id)
        bus.log("event=crash how=${how.name.lowercase()} by=${by.e.id} car=${o.e.id} cost=${"%.3f".format(Locale.ROOT, his * times)} own=${"%.3f".format(Locale.ROOT, mine * times)} speeds=${by.sentSpeed},${o.sentSpeed} rams=$byRams,$oRams")
        tell(when (how) { Smash.HEAD_ON -> "Head-on! ${by.e.name} and ${o.e.name}"; Smash.SIDE -> "${by.e.name} swipes ${o.e.name}"; Smash.WRECK -> "${by.e.name} hits a wreck"; else -> "${by.e.name} rams ${o.e.name}" }, now)
        by.ramUntil = 0
        if (headOn) o.ramUntil = 0
        bash(o, by.takeIf { it !== o }, his * times, now)
        if (own > 0) bash(by, o, mine * times, now)
    }

    private fun bump(how: Smash, o: Car, by: Car, at: Pose, share: Double, now: Long) { bumps.add(Bump(now, how, o.e.id, by.e.id, at, (share / spec.derby.headOn.most).toFloat().coerceIn(0f, 1f))) }

    /** Takes health for good: nothing recovers in a derby. */
    private fun bash(o: Car, by: Car?, share: Double, now: Long, quiet: Boolean = false) {
        if (o.wreckedAt != null || share <= 0) return
        o.energy -= share * spec.maxEnergy * o.stats.damageTaken
        if (!quiet) o.hurtAt = now
        if (o.energy <= 0 && active().none { it !== o && it.wreckedAt == null }) o.energy = LAST_SPARK * o.stats.maxEnergy
        if (o.energy <= 0) wreck(o, by, now)
    }

    /** It rolls to the side of the road, stops there and stays. */
    private fun wreck(o: Car, by: Car?, now: Long) {
        val from = offset(o, now)
        o.energy = 0.0
        o.wreckedAt = now
        o.outUntil = FOREVER
        o.outBy = by?.e?.id
        o.turnAt = 0; o.settleAt = 0; o.ramUntil = 0; o.holdUntil = 0
        o.limpUntil = now + LIMP_MS
        o.lane = if (nearestLane(from) * 2 < LANES.size) 0 else LANES.lastIndex
        o.offsetFrom = from; o.offset = LANES[o.lane]; o.laneFrom = now; o.laneUntil = now + LANE_MS
        if (!o.lost && !o.linkDown) bus.lane(o.e.id, LANES[o.lane])
        if (by != null) by.knockouts++
        touched.keys.removeAll { o.e.id == it.first || o.e.id == it.second }
        tell(if (by != null) "${by.e.name} wrecked ${o.e.name}" else "${o.e.name} is wrecked", now)
        bus.cue(Cue.KNOCKOUT, o.e.id, by?.e?.id)
        bus.log("event=wrecked car=${o.e.id} by=${by?.e?.id} left=${active().count { it.wreckedAt == null }}")
    }

    /** What a rival does in a derby: picks somebody, gets behind them, rams, and now and then turns round to meet them head-on. */
    private fun hunt(c: Car, s: Setup, now: Long) {
        if (now < c.thinkAt) return
        c.thinkAt = now + max(THINK_MS, ((spec.minReactionS[s.traits.skilled] ?: 0.5) * 1000).toLong())
        val d = spec.derby.drivers.getValue(s.tier.coerceIn(1, 3))
        c.pace = (d.pace * (0.95 + rng.nextDouble() * 0.1)).coerceAtMost(1.0)
        if (distance(c, now) == null) return
        fun laneOf(o: Car) = if (o.turned == c.turned) o.lane else LANES.lastIndex - o.lane
        val near = active().filter { it !== c && !it.lost && !it.linkDown }.mapNotNull { o -> gap(c, o, now)?.let { o to it } }
        // Round a wreck first of all.
        val wrecks = near.filter { (o, g) -> o.wreckedAt != null && g in -0.1..WRECK_SEEN_M }
        fun blocked(lane: Int) = wrecks.any { laneOf(it.first) == lane }
        fun go(dir: Int) { if (!blocked((c.lane + dir).coerceIn(0, LANES.lastIndex))) moveLane(c, dir, now) }
        if (wrecks.any { (o, g) -> g > 0 && laneOf(o) == c.lane }) { val free = listOf(1, -1).filter { c.lane + it in LANES.indices && !blocked(c.lane + it) }; if (free.isNotEmpty()) moveLane(c, free.random(rng), now); return }
        val alive = near.filter { it.first.wreckedAt == null }
        // Somebody comes towards it. It decides once whether to stand its ground.
        alive.filter { (o, g) -> o.turned != c.turned && g in 0.0..1.6 }.minByOrNull { it.second }?.let { (o, g) ->
            if (now >= c.braveUntil) { c.braveUntil = now + 3_000; c.brave = c.health > 0.3 && rng.nextDouble() < d.headOn }
            val to = laneOf(o)
            if (c.brave) { if (to != c.lane) go(if (to > c.lane) 1 else -1) else if (g < 0.9 && rng.nextDouble() < d.rams) use(c, DerbyRule.RAM, now) }
            else if (to == c.lane) go(side(c))
            return
        }
        if (now >= c.preyUntil || c.prey == null || alive.none { it.first === c.prey }) {
            c.preyUntil = now + PREY_MS + rng.nextLong(3_000)
            // Whoever is near, but rather the one with the most left, and rather you.
            c.prey = alive.minByOrNull { (o, g) -> abs(g) + (if (g < 0) 0.4 else 0.0) - 1.0 * o.health - (if (o.e.role.person) d.grudge else 0.0) + rng.nextDouble() * 0.8 }?.first
        }
        val (prey, g) = alive.firstOrNull { it.first === c.prey } ?: return
        val to = laneOf(prey)
        val chased = alive.filter { (o, x) -> o.turned == c.turned && x in -0.5..0.0 && laneOf(o) == c.lane }.maxByOrNull { it.second }
        // Out of the way, and off the speed: whoever was behind shoots past and is the one in front.
        if (now < c.easeUntil) { c.pace *= 0.45; if (chased == null && g > 0.15) c.easeUntil = 0 else return }
        if (chased != null && now - (c.easeUntil) > 2_500 && rng.nextDouble() < d.dodges) { go(side(c)); c.easeUntil = now + 1_300; c.prey = chased.first; c.preyUntil = now + PREY_MS; return }
        if (g > 0 && prey.turned == c.turned) {
            c.pace = 1.0
            if (to != c.lane) { if (g < 1.6) go(if (to > c.lane) 1 else -1) }
            else if (g < 0.8 && rng.nextDouble() < d.rams) use(c, DerbyRule.RAM, now)
        } else {
            // Behind it, or going away: turn and meet it, or slow down and let it come.
            if (abs(g) > 0.35 && rng.nextDouble() < d.turns) use(c, DerbyRule.TURN, now)
            else if (g > -1.2) c.pace *= 0.85
            if (rng.nextDouble() < 0.05) go(side(c))
        }
    }

    private fun use(c: Car, move: String, now: Long) { c.slots.firstOrNull { it.item.id == move }?.let { if (usable(c, it, now)) derbyMove(c, it, now) } }

    private fun derbyKey(c: Car, sl: Slot, now: Long): ItemView {
        val ram = sl.item.id == DerbyRule.RAM
        val aimed = ram && phase == Phase.RUNNING && active().any { o -> o !== c && !o.lost && o.wreckedAt == null && abs(roadSide(o, now) - roadSide(c, now)) < SAME_LANE_M && gap(c, o, now)?.let { it in 0.0..(if (o.turned == c.turned) 0.6 else 1.0) } == true }
        return ItemView(sl.item, spec.itemName(sl.item), if (ram) now < c.ramUntil else c.turnAt != 0L || c.settleAt != 0L, usable(c, sl, now), ((sl.readyAt - now) / 1000f / sl.item.cooldownS.toFloat()).coerceIn(0f, 1f), 0f, false, 0f, aimed)
    }

    private fun wait(style: ItemStyle) = ((style.pauseS + (rng.nextDouble() * 2 - 1) * style.pauseVariesS).coerceAtLeast(0.0) * 1000).toLong()

    private fun useItems(c: Car, m: Setup, now: Long, near: List<Pair<Car, Double>>) {
        val t = m.traits
        c.slots.forEach { s ->
            val i = s.item
            val style = (spec.style(if (i.attack) t.weapons else t.gadgets, i) ?: OWN_STYLE[i.kind] ?: return@forEach).sharper(m.edge)
            if (s.held) {
                val drop = when {
                    i.use == Use.CHARGE -> now >= s.releaseAt && (i.kind == "mine" || targets(c, i, now).isNotEmpty())
                    i.kind == "shield" -> now >= s.releaseAt && now - c.hurtAt > 700
                    i.attack || i.kind == "scrambler" || i.kind == "tractor" -> now >= s.releaseAt && targets(c, i, now, style.aimScale).isEmpty()
                    else -> now >= s.releaseAt
                } || c.energy < 1.5
                if (drop) { release(c, s, now); s.nextUseAt = now + wait(style) }
                return@forEach
            }
            if (now < c.firstShotAt || now < s.nextUseAt || c.energy < c.stats.maxEnergy * 0.3) return@forEach
            val want = when {
                i.kind == "mine" -> near.any { it.second in -1.5..0.0 }
                i.use == Use.CHARGE -> near.any { it.second in -i.reach..(i.reach + 0.8) }
                i.attack || i.kind == "tractor" || i.kind == "scrambler" -> targets(c, i, now, style.aimScale).isNotEmpty()
                i.kind == "shield" -> c.hurtAt != 0L && now - c.hurtAt < 900
                i.kind == "boost" -> t.speedy !in spec.cruiseMps && c.energy > c.stats.maxEnergy * 0.6
                i.kind == "brake" -> spec.brakes[t.skilled] == true && near.any { it.second in -0.4..0.0 }
                i.kind == "reverse" -> spec.turnsRound[t.skilled] == true && near.any { it.second in -0.8..-0.2 }
                else -> false
            }
            if (!want) { s.actAt = 0; return@forEach }
            if (s.actAt == 0L) s.actAt = now + ((style.reactS.first + rng.nextDouble() * (style.reactS.second - style.reactS.first)) * 1000).toLong()
            if (now < s.actAt) return@forEach
            s.actAt = 0
            if (press(c, s, now)) {
                if (i.use == Use.TAP) s.nextUseAt = now + wait(style)
                s.releaseAt = now + (style.minUseS * 1000).toLong() + if (i.use == Use.CHARGE || style.minUseS >= 1) 700 + rng.nextLong(1200) else 0
            }
        }
    }

    // ---- view ----

    /** First to last. After the race it stays as it was at the end, wherever the cars drive next. */
    private fun order(now: Long = lastTick): List<Car> = endOrder?.let { o -> active().sortedBy { c -> o.indexOf(c.e.id).let { if (it < 0) o.size else it } } } ?: active().sortedWith(
        if (setup?.mode == Mode.DERBY) compareByDescending<Car> { it.wreckedAt ?: Long.MAX_VALUE }.thenByDescending { it.health }
        else if (setup?.mode == Mode.BATTLE) compareByDescending<Car> { it.knockouts }
        else compareBy<Car> { it.finishedAt ?: Long.MAX_VALUE }.thenByDescending { it.laps }.thenByDescending { covered(it, now) },
    )

    fun view(now: Long): GameView {
        val s = setup
        val order = order(now)
        val live = phase == Phase.RUNNING
        return GameView(
            phase = phase, setup = s, track = track, layout = layout, message = message, news = news, stripAt = stripAt, result = result,
            countdown = if (phase == Phase.COUNTDOWN) ((COUNTDOWN_MS - (now - phaseAt) + 999) / 1000).toInt().coerceAtLeast(1) else 0,
            clockMs = if (live) now - startedAt else result?.durationMs ?: 0,
            scanPieces = active().maxOfOrNull { it.learner.seen } ?: 0,
            trackSuspect = live && active().any { (it.tracker?.offMap ?: 0) >= 3 },
            mines = mines.map { it.pose }, homing = homing, bumps = bumps.toList(),
            cars = cars.values.map { c ->
                CarView(
                    id = c.e.id, name = c.e.name, model = c.e.model, rgb = c.e.rgb, role = c.e.role, laps = c.laps, knockouts = c.knockouts, energy = (c.energy / c.stats.maxEnergy).toFloat().coerceIn(0f, 1f),
                    lane = c.lane, speed = max(c.sentSpeed, 0), out = c.out(now), shielded = c.on("shield"), boosted = c.on("boost") || now < c.ramUntil, slowed = now < c.disabledUntil || now < c.pulledUntil,
                    lost = c.lost, linkDown = c.linkDown, wrongWay = live && s?.mode != Mode.DERBY && (c.tracker?.wrongWay ?: 0) >= 3, pose = if (c.e.role == Role.OFF) null else pose(c, now), finishedMs = c.finishedAt?.let { it - startedAt },
                    bestLapMs = c.bestLap, place = order.indexOf(c) + 1, who = c.e.who, outBy = c.outBy, wreckedMs = c.wreckedAt?.let { it - startedAt }, stiff = c.turnsMissed >= TURNS_MISSED, coward = live && s?.mode == Mode.DERBY && c.wreckedAt == null && c.shyMs > spec.derby.cowardMs,
                    items = c.slots.map { sl ->
                        if (s?.mode == Mode.DERBY) return@map derbyKey(c, sl, now)
                        ItemView(sl.item, spec.itemName(sl.item), sl.held, usable(c, sl, now), ((sl.readyAt - now) / 1000f / max(sl.item.cooldownS, 0.1).toFloat()).coerceIn(0f, 1f), sl.heat.toFloat(), sl.overheated,
                            if (sl.item.use == Use.CHARGE) (sl.charge / sl.item.chargeLimitS).toFloat().coerceIn(0f, 1f) else 0f, live && s?.mode?.weapons == true && (sl.item.shape == Shape.SELF || targets(c, sl.item, now).isNotEmpty()))
                    },
                )
            },
        )
    }

    companion object {
        /** The four lanes: millimetres from the middle of the road, negative to the left. */
        val LANES = floatArrayOf(-68f, -23f, 23f, 68f)
        fun nearestLane(offset: Float) = LANES.indices.minByOrNull { abs(LANES[it] - offset) } ?: 1

        // Estimated: the spec only says that these three drive as fast as the match allows, not how close they get to it.
        val PACE = mapOf("normal" to 0.88, "hyper" to 0.97, "speed_freak" to 1.0)
        val SLOW = setOf("novice", "relaxed")
        /** No rival thinks faster than this, however far you are. */
        const val THINK_MS = 250L
        const val EVADE_BEST = 0.9
        const val SIDESTEP_M = 1.0
        const val SIGHT_M = 1.2
        /** Share of top speed while hunting someone in a battle, for drivers whose own speed is lower. */
        const val HUNT = 0.72
        /** The spec has no timing for these three, so it is my own. */
        private val OWN_STYLE = mapOf("boost" to ItemStyle(5.0, 2.0, 1.0, 1.0, 0.0 to 0.3), "brake" to ItemStyle(6.0, 2.0, 0.5, 1.0, 0.0 to 0.3), "reverse" to ItemStyle(12.0, 4.0, 1.5, 1.0, 0.1 to 0.4))
        const val STRIP_WISH_MS = 10_000L
        const val HALF_CAR_M = 0.04
        // The derby. Side by side in neighbouring lanes the cars are 45 mm apart and about as wide.
        const val SAME_LANE_M = 0.030
        const val BRUSH_M = 0.042
        /** Cars that are this much closer than their length count as touching, because the game never knows their place to the centimetre. */
        const val TOUCH_M = 0.01
        /** After this many turns that did not happen the game stops asking this car for one. */
        const val TURNS_MISSED = 2
        const val TURN_SEEN_MS = 6_000L
        /** Observed on a real car: told twice within 53 ms, it turned once. How long it is deaf for is estimated. */
        const val TURN_AGAIN_MS = 1_000L
        const val RUSH_FADE = 0.6
        const val REBOUND_MS = 600L
        const val SHOVE_MS = 400L
        const val SHOVE_MPS = 0.12
        const val DAZED_MS = 800L
        const val LIMP_MS = 1_400L
        const val WRECK_SEEN_M = 1.5
        /** A car slower than this may take any time for a piece. */
        const val STUCK_MM = 200
        const val STUCK_MS = 700L
        const val TRIES = 3
        /** What a last car keeps when both break in the same crash: somebody has to win. */
        const val LAST_SPARK = 0.02
        const val BUMPS_MS = 1_500L
        const val PREY_MS = 4_500L
        private const val FOREVER = Long.MAX_VALUE
        const val HALF_WIDTH_M = 0.022
        const val MINE_ARM_MS = 600L
        const val MINE_LIFE_MS = 20_000L
        const val CATCH_UP_EASE = 0.1

        const val SCAN_MM = 300
        const val SCAN_LIMIT_MS = 180_000L
        const val COUNTDOWN_MS = 3_000L
        const val FINISH_WAIT_MS = 8_000L
        // Back to the line. All my own: the original leaves the cars where they stop.
        const val HOME_MM = 400
        const val HOME_SLOW_MM = 280
        /** Two cars closer than this from side to side would touch. */
        const val ABREAST_MM = 60f
        const val HOME_PAUSE_MS = 1_500L
        /** From the line to the front row, and between one row and the next. */
        const val HOME_FIRST_M = 0.10
        const val HOME_GAP_M = 0.10
        /** How far a car rolls from the moment it is told to stop. */
        const val HOME_STOP_M = 0.045
        /** Extra room behind a car that stopped where it only worked out to be. */
        const val HOME_UNSURE_M = 0.12
        /** Cars take their side of the road this far before the line. */
        const val HOME_SORT_M = 3.6
        const val LOST_AFTER_MM = 900L
        const val LOST_MIN_MS = 700L
        const val LOST_MAX_MS = 3_000L
        const val LANE_MS = 700L
        const val NEWS_MS = 2_600L
        const val FLASH_MS = 500L
        const val STRIP_LIT_MS = 700L
        const val SHOT_LIT_MS = 400L
        const val SHOW_MS = 8_000L
        const val LAMPS_GAP_MS = 150L
        /** The tail light turns bright when a car is this much slower than a moment ago, which fades by so much a second. */
        const val BRAKE_LIT_MM = 120
        const val BRAKE_FADE = 1_200.0
        const val SPEED_STEP_MM = 15
        const val MAX_MM = 2_500
        const val BRAKE = 2_500
        const val WEAK_MV = 3_650
        const val GENTLE_ACCEL = 1_200
    }
}

package com.trackrivals

import com.trackrivals.game.CarBus
import com.trackrivals.game.Cue
import com.trackrivals.game.Engine
import com.trackrivals.game.Entry
import com.trackrivals.game.GameView
import com.trackrivals.game.LampFx
import com.trackrivals.game.LightFx
import com.trackrivals.game.Lights
import com.trackrivals.game.Phase
import com.trackrivals.game.Role
import com.trackrivals.game.Setup
import com.trackrivals.game.Spec
import com.trackrivals.game.Track
import com.trackrivals.link.CarEvents
import com.trackrivals.link.CarMsg
import com.trackrivals.link.CarPort
import com.trackrivals.link.Cmd
import com.trackrivals.link.SimCar
import com.trackrivals.link.SimFaults
import java.io.File
import kotlin.random.Random

val ROOT = File(System.getProperty("projectRoot") ?: "..")
val SPEC by lazy { Spec { File(ROOT, "data/$it").readText() } }

/** The whole game without Android: engine, spec and simulated cars joined by real message bytes. */
class Rig(val track: Track, faults: SimFaults = SimFaults(), seed: Int = 1, models: List<Int> = listOf(18, 19), myKit: com.trackrivals.game.Kit? = null, who: List<String> = emptyList(), friend: Boolean = false, rivalKit: (com.trackrivals.game.CarModel) -> com.trackrivals.game.Kit = { SPEC.startKit(it) }) : CarEvents {
    var now = 1_000L
    val speeds = HashMap<String, ArrayList<Pair<Long, Int>>>()
    val log = ArrayList<String>()
    /** Every light message: when, to which car, and what for. */
    val tops = ArrayList<Triple<Long, String, LightFx>>()
    val lamps = ArrayList<Triple<Long, String, LampFx>>()
    val feats = com.trackrivals.game.Feats()
    val cues = ArrayList<Triple<Cue, String, com.trackrivals.game.Item?>>()
    val sims = models.mapIndexed { i, m -> SimCar("c$i", m, track, track.size - 2 + i % 2, this, faults, Random(seed + i)) }

    private val bus = object : CarBus {
        private fun car(id: String) = sims.first { it.id == id }
        override fun speed(car: String, mm: Int, accel: Int) { speeds.getOrPut(car) { ArrayList() }.add(now to mm); car(car).send("speed", Cmd.speed(mm, accel)) }
        override fun lane(car: String, offsetMm: Float) = car(car).send("lane", Cmd.changeLane(offsetMm, 300, 1500))
        override fun calibrate(car: String) = car(car).send("offset", Cmd.setOffset(0f))
        override fun lights(car: String, fx: LightFx, rgb: Int) { tops.add(Triple(now, car, fx)); car(car).send("lights", Lights.top(fx, rgb)) }
        override fun lamps(car: String, fx: LampFx) { lamps.add(Triple(now, car, fx)); car(car).send("lamps", Lights.lamps(fx)) }
        override fun log(line: String) { log.add(line) }
        override fun turnRound(car: String) = car(car).send("turn", Cmd.turnRound())
        override fun cue(what: Cue, car: String, by: String?, item: com.trackrivals.game.Item?) { cues.add(Triple(what, car, item)); feats.cue(what, car, by, now) }
    }
    val engine = Engine(bus, SPEC, Random(seed))
    /** Real cars cannot drive through each other. With this on, simulated ones cannot either. */
    var solid = false
    /** Looks on after every step, for tests that want to see more than the end. */
    var watch: (Long) -> Unit = {}
    /** How fast two cars closed in when they really touched, in metres a second, and whether they came towards each other. */
    val knocks = ArrayList<Pair<Double, Boolean>>()
    private val touching = HashSet<Pair<Int, Int>>()
    private fun placeOf(c: SimCar) = track.distance(c.piece, 0.0).let { d -> if (c.dir > 0) d + c.along else d + track.pieceLength(c.piece) - c.along }
    /** How far b really is ahead of a on the road, the way of the scan, between minus and plus half a lap. */
    fun roadGap(a: SimCar, b: SimCar) = track.ahead(placeOf(a), placeOf(b)).let { if (it > track.length / 2) it - track.length else it }
    private fun keepApart() {
        for (i in sims.indices) for (k in 0 until i) {
            val a = sims[i]; val b = sims[k]
            val g = roadGap(a, b)
            if (kotlin.math.abs(g) > 0.086 || kotlin.math.abs(a.offsetMm * a.dir - b.offsetMm * b.dir) > 40) { touching.remove(i to k); continue }
            val back = if (g >= 0) a else b; val front = if (back === a) b else a
            val v = back.speedMm * back.dir - front.speedMm * front.dir                 // closing, if positive
            if (touching.add(i to k) && v > 0) knocks.add(v / 1000 to (a.dir != b.dir))
            val over = 0.086 - kotlin.math.abs(g)
            if (a.dir == b.dir) (if (a.dir > 0) back else front).blocked(over, (if (a.dir > 0) front else back).speedMm)
            else if (back.dir > 0) { back.blocked(over / 2, 0.0); front.blocked(over / 2, 0.0) }
        }
    }
    val view: GameView get() = engine.view(now)

    init {
        engine.setRoster(sims.mapIndexed { i, s -> val m = SPEC.car(s.model); Entry(s.id, s.id, m, 0, if (i == 0) Role.HUMAN else if (i == 1 && friend) Role.FRIEND else Role.RIVAL, if (i == 0) myKit ?: SPEC.startKit(m) else rivalKit(m), who.getOrNull(i - 1)) })
        sims.forEach { it.connect() }
    }

    override fun onLink(car: CarPort, up: Boolean) = engine.onLink(car.id, up, now)
    override fun log(line: String) = Unit
    override fun onMessage(car: CarPort, msg: CarMsg) {
        when (msg) {
            is CarMsg.Position -> engine.onPosition(car.id, msg.piece, msg.reversed, msg.offsetMm, now)
            is CarMsg.Transition -> { engine.onOffset(car.id, msg.offsetMm, now); engine.onTransition(car.id, msg.leftCm, msg.rightCm, now) }
            is CarMsg.Offset -> engine.onOffset(car.id, msg.offsetMm, now)
            is CarMsg.Battery -> engine.onBattery(car.id, msg.mv)
            CarMsg.StripCrossed -> engine.onStrip(car.id, now)
            CarMsg.Delocalized -> engine.onDelocalized(car.id, now)
            else -> Unit
        }
    }

    fun run(ms: Long, until: () -> Boolean = { false }, each: (Long) -> Unit = {}): Boolean {
        val end = now + ms
        while (now < end) {
            now += STEP
            sims.forEach { it.step(STEP) }
            if (solid) keepApart()
            watch(now)
            engine.tick(now)
            if (now % 50 < STEP) feats.look(engine.view(now), now)
            each(now)
            if (until()) return true
        }
        return false
    }

    fun scan(limitMs: Long = 170_000): Boolean { engine.startScan(now); return run(limitMs, { engine.currentPhase == Phase.IDLE }) && engine.currentTrack != null }

    /** Everyone lines up behind the start line first, as on a real track. */
    fun begin(s: Setup) { sims.forEach { it.putDown(0) }; feats.start(sims[0].id); engine.start(s, now); run(3_200) }

    /**
     * Plays the human's car like a keen but ordinary player: full throttle, on the inside of the next curve, fires when something is in reach. In a battle it
     * lets a rival behind it pass, and then goes after it in the same lane. In a race with weapons it hangs back when the rival just in
     * front is about to cross the strip.
     */
    fun play(s: Setup, limitMs: Long, throttle: Double = 1.0, keen: Boolean = true): GameView {
        begin(s)
        var next = 0L
        var before = 1f
        var hurtAt = -10_000L
        val strip = track.pieces.indices.firstOrNull { track.pieces[it].kind == com.trackrivals.game.Kind.STRIP }
        run(limitMs, { engine.currentPhase == Phase.FINISHED }) { t ->
            val battle = s.mode == com.trackrivals.game.Mode.BATTLE && keen
            val gap = if (sims.size < 2) 0.0 else track.ahead(track.distance(sims[0].piece, 0.5), track.distance(sims[1].piece, 0.5))
            // Whoever is beside a car that crosses the strip is knocked out, so stay out of its reach until it is over.
            val shy = keen && s.mode == com.trackrivals.game.Mode.BATTLE_RACE && sims.size > 1 && strip != null && gap < 0.75 &&
                track.ahead(track.distance(sims[1].piece, 0.5), track.distance(strip, 0.5)) < 0.8
            engine.setThrottle(if (battle && gap > track.length / 2) throttle * 0.45 else if (shy) throttle * 0.3 else throttle)
            if (!keen) return@run
            if (battle) { if (t % 500 == 0L && gap < track.length / 2) (sims[1].offsetMm - sims[0].offsetMm).let { if (kotlin.math.abs(it) > 25) engine.changeLane(if (it > 0) 1 else -1, t) } }
            else if (t % 500 == 0L) (0..2).firstNotNullOfOrNull { k -> track.pieces[(sims[0].piece + k) % track.size].turn.takeIf { it != 0 } }?.let { engine.changeLane(if (it > 0) -1 else 1, t) }
            if (s.mode.weapons && t >= next) {
                next = t + 200
                val me = view.cars.first { it.role == Role.HUMAN }
                if (me.energy < before - 0.04f) hurtAt = t
                before = me.energy
                me.items.forEachIndexed { i, it ->
                    when (it.item.kind) {
                        // Speed when there is energy to spare, and the shield as soon as it hurts.
                        "boost" -> { if (!it.held && me.energy > 0.75f) engine.press(i, t) else if (it.held && me.energy < 0.45f) engine.release(i, t); return@forEachIndexed }
                        "shield" -> { if (!it.held && t - hurtAt < 600) engine.press(i, t) else if (it.held && t - hurtAt > 1_000) engine.release(i, t); return@forEachIndexed }
                        "tractor" -> if (s.mode.byLaps) return@forEachIndexed
                        else -> if (!it.item.attack) return@forEachIndexed
                    }
                    if (it.inReach) engine.press(i, t) else if (it.held) engine.release(i, t)
                }
            }
        }
        return view
    }

    /**
     * A derby. The player steers into the lane of whoever is next in front, rams when the button lights up, and turns round when somebody has been right behind for
     * a while. @param keen false: only holds the speed and does nothing else
     */
    fun derby(s: Setup, limitMs: Long = 600_000, throttle: Double = 1.0, keen: Boolean = true, spread: Boolean = true): GameView {
        sims.forEachIndexed { i, c -> c.putDown(0, if (spread) Engine.LANES[i % Engine.LANES.size] else null) }
        feats.start(sims[0].id); engine.start(s, now); run(3_200)
        var tailed = 0L
        run(limitMs, { engine.currentPhase == Phase.FINISHED }) { t ->
            engine.setThrottle(throttle)
            if (!keen || t % 250 != 0L) return@run
            val me = view.cars.first { it.role == Role.HUMAN }
            if (me.lost) engine.putBack(me.id, t)
            val on = view.cars.filter { it.role == Role.RIVAL && !it.lost && !it.linkDown }
            fun ahead(id: String) = roadGap(sims[0], sims.first { it.id == id }) * sims[0].dir
            fun lane(id: String) = sims.first { it.id == id }.let { o -> o.offsetMm * o.dir * sims[0].dir } - sims[0].offsetMm
            val block = on.firstOrNull { it.wreckedMs != null && ahead(it.id) in 0.0..0.9 && kotlin.math.abs(lane(it.id)) < 30 }
            if (block != null) { engine.changeLane(if (me.lane == 0) 1 else -1, t); return@run }
            val alive = on.filter { it.wreckedMs == null }
            val next = alive.filter { ahead(it.id) > 0 }.minByOrNull { ahead(it.id) }
            if (next != null && ahead(next.id) < 1.8) lane(next.id).let { if (kotlin.math.abs(it) > 25) engine.changeLane(if (it > 0) 1 else -1, t) }
            me.items.forEachIndexed { i, it -> if (it.item.id == com.trackrivals.game.DerbyRule.RAM && it.inReach && it.ready) { engine.press(i, t); engine.release(i, t) } }
            if (alive.any { ahead(it.id) in -0.9..-0.2 } && next == null) { if (tailed == 0L) tailed = t } else tailed = 0
            if (tailed != 0L && t - tailed > 2_500) { tailed = 0; me.items.indexOfFirst { it.item.id == com.trackrivals.game.DerbyRule.TURN }.let { engine.press(it, t) } }
        }
        return view
    }

    companion object { const val STEP = 25L }
}

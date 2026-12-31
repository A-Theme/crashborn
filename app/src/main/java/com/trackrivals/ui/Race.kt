package com.trackrivals.ui

import com.trackrivals.game.Power
import android.os.SystemClock
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import com.trackrivals.game.greeting
import com.trackrivals.game.farewell
import com.trackrivals.game.Wall
import com.trackrivals.game.Progress
import com.trackrivals.game.Chatter
import com.trackrivals.game.voiceKey
import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackrivals.pad.Grip
import com.trackrivals.pad.Pad
import com.trackrivals.pad.PadTarget
import com.trackrivals.pad.Pads
import com.trackrivals.game.CarView
import com.trackrivals.game.DerbyRule
import com.trackrivals.game.Floor
import com.trackrivals.game.Musing
import com.trackrivals.game.GameView
import com.trackrivals.game.GarageCar
import com.trackrivals.game.Award
import com.trackrivals.game.Hub
import com.trackrivals.game.ItemView
import com.trackrivals.game.Match
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Role
import com.trackrivals.game.drivers
import com.trackrivals.game.lineUp
import com.trackrivals.game.onCharger
import com.trackrivals.game.Campaign
import com.trackrivals.link.LinkState

/** Runs [down] the moment a finger lands and [up] when it leaves, so two thumbs can work at once. */
private fun Modifier.hold(key: Any, down: () -> Unit, up: () -> Unit = {}) = pointerInput(key) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false).consume()
        down()
        try { do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed }) } finally { up() }
    }
}

internal fun buzz(c: Context, ms: Long, strength: Int) = try { c.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(ms, strength)) } catch (_: Exception) { null }

/** Before the lights: put the cars in place. */
@Composable
fun Grid(cars: List<GarageCar>, m: Match?, rivals: List<String>, p: Progress, back: () -> Unit, start: () -> Unit) {
    val on = cars.lineUp(m, p.stars)
    // Which rival sits in which car. The first one you picked does the talking.
    val drivers = if (m != null) on.filter { it.role != Role.HUMAN }.associate { it.id to m.rival } else cars.drivers(rivals, p, Hub.spec)
    val who = rivals.firstOrNull()
    val crowd = drivers.size > 1
    val better = m?.let { x -> Campaign.better(x, p.stars, cars.firstOrNull { it.role == Role.HUMAN }?.model?.id, cars.filter { it.role != Role.HUMAN && it.link == LinkState.READY && !it.silent && !it.tired && (it.role != Role.OFF || it.reserve) }) { it.model.id } }
    val mood = Script.of(who)
    val (moment, n) = greeting(m, p.met[who], m != null && m.number in p.boxes)
    val charging = cars.onCharger()
    Page(m?.let { "${Hub.spec.rivals.getValue(it.rival).name}, ${Campaign.TIERS[it.tier]}" } ?: "Line up", back, mood, 0.15f, actions = { Key(if (charging == null) "Start" else "Start anyway", main = charging == null, start = true, onClick = start) }) {
        if (crowd && who != null) Hub.spec.voices[who]?.any(moment, n)?.let { Speech("${Hub.spec.rivals.getValue(who).name}: $it", Modifier.fillMaxWidth()); Aloud(who, it, 350); Spacer(Modifier.height(8.dp)) }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            on.forEach { c ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val r = drivers[c.id]
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        HeroCar(c.model.id, "front", mood, c.name, Modifier.fillMaxSize())
                        if (crowd && r != null) Box(Modifier.align(Alignment.TopEnd).size(76.dp).plate(Script.of(r).low, line = 2.dp)) { Avatar(r, Script.of(r), Modifier.fillMaxSize(), if (r == who) Act.GREET else Act.IDLE, bust = true) }
                    }
                    Say(c.name, Type.head, lines = 1)
                    Say(if (c.role == Role.HUMAN) "You drive" else Hub.spec.rivals[r]?.name ?: "Rival", Type.small.copy(color = Ink.bone))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Cell(c.battery)
                        c.battery.number?.let { Say(it, Type.head, color = if (c.battery.low) Ink.red else Ink.bone, lines = 1) }
                        Say(c.battery.state, Type.small, Modifier.weight(1f, fill = false), color = if (c.battery.low) Ink.red else Ink.bone)
                    }
                }
            }
            if (who != null && !crowd) Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Hub.spec.voices[who]?.any(moment, n)?.let { Speech(it, Modifier.fillMaxWidth()); Aloud(who, it, 350) }
                Avatar(who, mood, Modifier.weight(1f).fillMaxWidth(), Act.GREET)
            }
        }
        on.firstNotNullOfOrNull { it.swapped }?.let { Say(it, Type.body, Modifier.fillMaxWidth(), color = Ink.yellow) }
        if (better != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Say("A star you still need asks you to drive ${better.name}.", Type.body, Modifier.weight(1f), color = Ink.yellow)
            Key("Drive ${better.name}") { Hub.setRole(better.id, Role.HUMAN) }
        }
        Spacer(Modifier.height(8.dp))
        if (cars.all { it.simulated }) Say("Practice cars line themselves up. Choose Start.", Type.body, Modifier.fillMaxWidth())
        else if (charging != null) Panel(Modifier.fillMaxWidth(), marked = true) { Say(charging, Type.head) }
        else Say("Put the cars just behind the start line, side by side, facing along the arrow on your track map. Then tap Start.", Type.body, Modifier.fillMaxWidth())
    }
}

@Composable
fun RacePage(v: GameView, cars: List<GarageCar>, m: Match?, who: String?, quit: () -> Unit) {
    val context = LocalContext.current
    val s = v.setup ?: return
    val settings by Hub.settings.collectAsState()
    val me = v.cars.firstOrNull { it.role == Role.HUMAN } ?: return
    val friend = v.cars.firstOrNull { it.role == Role.FRIEND }
    val rivals = v.cars.filter { it.role == Role.RIVAL }
    val others = listOfNotNull(friend) + rivals
    // One value from the countdown to the finish: a thumb that is already on the slider at GO keeps its speed, and the car starts with it.
    var throttle by remember { mutableFloatStateOf(0f) }
    var friendly by remember { mutableFloatStateOf(0f) }
    // Joy-Cons and other controllers. They move the same slider as the thumb does.
    val latest by rememberUpdatedState(v.cars)
    val root = LocalView.current.rootView as? ViewGroup
    DisposableEffect(Unit) {
        // Android uses up the first arrow button after a touch to pick a control on the screen. With nothing to pick, it reaches the game.
        val before = root?.descendantFocusability
        root?.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        fun wheel(who: Role) = object : PadTarget {
            private val grip = Grip { slot, down -> if (down) Hub.press(slot, who) else Hub.release(slot, who) }
            private fun use(attack: Boolean, n: Int, down: Boolean) {
                val items = latest.firstOrNull { it.role == who }?.items ?: return
                val slots = items.indices.filter { items[it].item.attack == attack }
                (slots.getOrNull(n) ?: slots.firstOrNull())?.let { grip.use(it, "$attack $n", down) }
            }
            override fun lane(dir: Int) = Hub.lane(dir, who)
            override fun weapon(n: Int, down: Boolean) = use(true, n, down)
            override fun gadget(n: Int, down: Boolean) = use(false, n, down)
            override fun mark() { buzz(context, 40, 160); Hub.mark() }
        }
        Pads.take(wheel(Role.HUMAN), if (friend != null) wheel(Role.FRIEND) else null)
        onDispose { Pads.take(null); if (before != null) root.descendantFocusability = before }
    }
    LaunchedEffect(v.phase) {
        while (v.phase == Phase.RUNNING) {
            fun moved(from: Float, player: Int) = (from + Pads.push(player) * 0.05f / Pad.FULL_SWEEP_S).coerceIn(0f, 1f)
            moved(throttle, 0).let { if (it != throttle) { throttle = it; Hub.throttle(it) } }
            if (friend != null) moved(friendly, 1).let { if (it != friendly) { friendly = it; Hub.throttle(it, Role.FRIEND) } }
            delay(50)
        }
    }
    // Without a controller nobody can brake the second car, so it stops by itself.
    val pads by Pads.view.collectAsState()
    val empty = friend != null && pads.held(Role.FRIEND) == null
    LaunchedEffect(empty) { if (empty) { friendly = 0f; Hub.throttle(0f, Role.FRIEND) } }
    LaunchedEffect(me.out) { if (me.out) buzz(context, 350, 255) }
    LaunchedEffect(v.stripAt) { if (v.stripAt != 0L) buzz(context, 60, 140) }
    val derby = s.mode == Mode.DERBY
    val seats = others.size + 1
    val left = (others + me).filter { it.wreckedMs == null }
    val crash = v.bumps.lastOrNull { it.car == me.id || it.by == me.id }
    LaunchedEffect(crash?.at) { if (crash != null) buzz(context, (60 + 160 * crash.hard).toLong(), (120 + 135 * crash.hard).toInt()) }
    // The light changes as the match goes on, in ten steps.
    val done = (if (derby) ((1 - (others + me).map { it.energy }.average()) * 10).toInt() else (if (s.mode.byLaps) v.cars.maxOf { it.laps } else v.cars.maxOf { it.knockouts }) * 10 / s.target.coerceAtLeast(1)).coerceIn(0, 10)
    val mood = remember(who, done) { Script.heat(Script.of(who), done / 10f) }
    val table = remember(mood) { Script.table(mood) }
    val crowd = others.count { it.who != null } > 1 || friend != null
    val floor = remember { Floor() }
    val close = { o: CarView -> if (derby) left.size == 2 && o in left && me in left && minOf(o.energy, me.energy) < 0.25f else s.target > 1 && (if (s.mode.byLaps) maxOf(me.laps, o.laps) else maxOf(me.knockouts, o.knockouts)) == s.target - 1 }
    val talks = others.filter { it.who != null }.associate { o -> o.id to key(o.id) { rivalTalk(o.who!!, me, o, v.stripAt, v.phase == Phase.RUNNING, s.mode.byLaps, close(o), floor, crowd) } }
    fun score(o: CarView) = if (derby) (if (o.wreckedMs != null) "wrecked" else percent(o.energy)) else if (s.mode.byLaps) "lap ${o.laps}" else "${o.knockouts}"
    val nearly = if (derby) left.size == 2 && me in left && (seats > 2 || left.minOf { it.energy } < 0.25f) else s.target > 1 && (if (s.mode.byLaps) me.laps else v.cars.maxOf { it.knockouts }) == s.target - 1 && me.finishedMs == null
    val thought = if (who != null && friend == null) heroThinks(me, others, v.phase == Phase.RUNNING, s.mode.byLaps, nearly, floor) else null

    Box(Modifier.fillMaxSize().background(Ink.asphalt)) {
    Backdrop(table, Modifier.fillMaxSize(), 0.12f, scenery = false)
    // The bottom edge stays free: Android listens there for the swipe that leaves the app.
    Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 26.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // Left thumb: speed, and the two lane buttons beside it.
        Throttle(throttle, Modifier.width(76.dp).fillMaxHeight()) { throttle = it; Hub.throttle(it) }
        Column(Modifier.width(84.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
            if (friend != null) Badge(Role.HUMAN)
            if (derby) Survivors(left.size, seats, me, Modifier.fillMaxWidth()) else Status(me, s.mode.byLaps, s.target, Modifier.fillMaxWidth())
            Spacer(Modifier.weight(1f))
            LaneKey(false, Modifier.fillMaxWidth().height(84.dp))
            LaneKey(true, Modifier.fillMaxWidth().height(84.dp))
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    if (who != null && friend == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(64.dp).plate(if (me.out) Ink.red else mood.low, line = 2.dp)) { Face("hero", mood, Modifier.fillMaxSize().padding(3.dp)) }
                        Box(Modifier.weight(1f)) { thought?.let { Thought(it, Modifier, small = true) } }
                    }
                    NameAndBattery(me.name, me.id, cars)
                    Bar(me.energy, if (me.energy < 0.3f) Ink.red else Ink.green, Modifier.fillMaxWidth(), 12.dp)
                    // Two people need the right side for the second one, and the track needs the room. The rivals go below, one line each.
                    if (friend != null) rivals.forEach { o ->
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            talks[o.id]?.let { SmallFace(Script.of(it.rival), it, 26.dp) }
                            Say(o.name, Type.small, Modifier.width(78.dp), lines = 1)
                            Bar(o.energy, Ink.yellow, Modifier.weight(1f), 6.dp)
                            Say(score(o), Type.small, color = Ink.bone, lines = 1)
                        }
                    }
                }
                Say(clock(v.clockMs), Type.figure)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    if (friend != null) {
                        FriendCard(friend, cars, friendly, if (derby) (if (friend.wreckedMs != null) "wrecked" else percent(friend.energy)) else if (s.mode.byLaps) "${(friend.laps + 1).coerceAtMost(s.target)}/${s.target}" else "${friend.knockouts}/${s.target}", s.mode.weapons || derby)
                    } else rivals.forEach { o ->
                        val talk = talks[o.id]
                        if (talk != null && !crowd) RivalFace(mood, talk)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                // Beside a face there is less room, so the score goes next to the bar and a long name cannot hide it.
                                NameAndBattery(if (crowd) o.name else "${o.name}  ${score(o)}", o.id, cars)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Bar(o.energy, Ink.yellow, Modifier.weight(1f), 6.dp)
                                    if (crowd) Say(score(o), Type.small, color = Ink.bone, lines = 1)
                                }
                            }
                            if (talk != null && crowd) SmallFace(Script.of(talk.rival), talk)
                        }
                        if (crowd) Spacer(Modifier.height(3.dp))
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                RaceStage(v, mood, Modifier.fillMaxSize())
                if (v.phase == Phase.COUNTDOWN) Count(v.countdown)
                else if (friend != null && (me.out || friend.out)) Say((if (me.out && friend.out) "Both" else if (me.out) "Player 1" else "Player 2") + if (derby) " wrecked" else " knocked out", Type.title, Modifier.align(Alignment.BottomCenter).plate(Ink.red, 4).padding(horizontal = 16.dp, vertical = 5.dp), color = Ink.asphalt, lines = 1)
                else if (me.out) Say(if (derby) "Wrecked" else "Knocked out", Type.poster, color = Ink.red)
                else if (nearly) Slam(if (derby) (if (seats > 2) "LAST TWO" else "ONE GOOD HIT") else if (s.mode.byLaps) "LAST LAP" else "ONE TO GO")
                val fresh by Hub.fresh.collectAsState()
                fresh?.let { Earned(it, Modifier.align(Alignment.TopCenter)) }
                // Right below the faces. The one who is speaking has a bright plate behind it.
                if (crowd) talks.values.firstOrNull { it.said != null }?.let { Speech(it.said!!, Modifier.align(Alignment.TopEnd).widthIn(max = 300.dp), small = true) }
            }
            Notice(v, me, cars, empty)
            if (settings.readings) ReadingStrip(cars, Modifier.fillMaxWidth())
        }
        // Right thumb: weapon and gadget. With a rack fitted, gadgets get their own row beside the weapons.
        val keys = s.mode.weapons || derby
        val wide = keys && me.items.size > 2
        Column(Modifier.width(if (wide) 176.dp else 112.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom)) {
            Key("Stop", Modifier.fillMaxWidth(), onClick = quit)
            Spacer(Modifier.weight(1f))
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                for (attack in listOf(false, true)) Column(Modifier.width(if (attack) 92.dp else 76.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    me.items.forEachIndexed { i, it -> if (it.item.attack == attack) ItemKey(i, it, if (attack) 92 else 76) }
                }
            } else if (keys) {
                me.items.forEachIndexed { i, it -> if (!it.item.attack) ItemKey(i, it, 84) }
                me.items.forEachIndexed { i, it -> if (it.item.attack) ItemKey(i, it, 112) }
            } else Say("No weapons in this mode", Type.small.copy(textAlign = TextAlign.Center))
        }
    }
    }
}

@Composable
internal fun NameAndBattery(name: String, id: String, garage: List<GarageCar>, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Say(name, Type.small, Modifier.weight(1f, fill = false), lines = 1)
    garage.firstOrNull { it.id == id }?.battery?.takeIf { it.power != Power.UNKNOWN }?.let { b ->
        Cell(b)
        b.full?.let { Say("$it %", Type.small, color = if (b.low) Ink.red else Ink.bone, lines = 1) }
    }
}

/** What a rival is saying and how they feel about it. */
private class Talk(val rival: String) {
    var said by mutableStateOf<String?>(null)
    var glad by mutableStateOf(false)
    var down by mutableStateOf(false)
    var hits by mutableIntStateOf(0)
    val act get() = if (down) Act.SLUMP else if (glad) Act.CHEER else Act.IDLE
}

/**
 * A rival has something to say about the race: when the lead changes, when somebody is hit, and near the end.
 * @param floor shared by everybody, the hero too, so that only one speaks at a time
 * @param crowd there are several rivals. A single one may cut in on what the hero thinks, but only with something urgent.
 */
@Composable
private fun rivalTalk(rival: String, me: CarView, them: CarView, stripAt: Long, running: Boolean, laps: Boolean, close: Boolean, floor: Floor, crowd: Boolean): Talk {
    val state = remember(rival) { Talk(rival) }
    val talk = remember(rival) { Chatter(Hub.spec.voices[rival], Hub.progress.value.met[rival]?.let { it.won + it.lost } ?: 0) }
    var count by remember { mutableIntStateOf(0) }
    fun shown(line: String) = Chatter.shownFor(Hub.spec.spoken[voiceKey(rival, line)])
    fun say(moment: String, urgent: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (if (crowd) !floor.free(now, urgent) else !urgent && !floor.quiet(now)) return
        talk.say(moment, now, urgent)?.let { floor.take(now, shown(it)); state.said = it; count++ }
    }
    LaunchedEffect(count) { state.said?.let { delay(shown(it)); state.said = null } }
    key(count) { Aloud(rival, state.said) }
    LaunchedEffect(running) { if (running) say("start") }
    // Side by side the places change all the time, so a new order has to last a moment before it is worth a word.
    val ahead = me.place < them.place
    var before by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(ahead, running) {
        if (!running || !laps) return@LaunchedEffect
        delay(if (before == null) 4_000 else 800)
        val was = before
        before = ahead
        if (was != null && was != ahead) say(if (ahead) "you_pass" else "passes_you")
    }
    val zap = remember { longArrayOf(0) }
    LaunchedEffect(stripAt) { if (stripAt != 0L) zap[0] = SystemClock.elapsedRealtime() }
    // With several of them, only the one who did it has a reason to be glad, and only you are worth a word.
    val gotYou = me.out && (!crowd || me.outBy == them.id)
    LaunchedEffect(gotYou) { if (gotYou) say("hits_you", true) }
    // On a short track the strip can catch the rival on every lap: the first time always gets a word, after that only now and then.
    var caught by remember { mutableIntStateOf(0) }
    LaunchedEffect(them.out) { if (them.out && (!crowd || them.outBy == me.id)) { delay(60); if (SystemClock.elapsedRealtime() - zap[0] < 400) say("strip", caught++ == 0) else say("gets_hit", true) } }
    LaunchedEffect(close) { if (close) say("close", true) }
    LaunchedEffect(gotYou) { if (gotYou) { state.glad = true; delay(1_900); state.glad = false } }
    LaunchedEffect(them.out) { state.down = them.out; if (them.out) state.hits++ }
    return state
}

/** What the hero thinks right now, or null. Only the player sees it, after whoever is speaking. */
@Composable
private fun heroThinks(me: CarView, others: List<CarView>, running: Boolean, laps: Boolean, nearly: Boolean, floor: Floor): String? {
    fun shown(line: String) = Chatter.shownFor(Hub.spec.spoken[voiceKey("hero", line)])
    val musing = remember { Musing(Hub.spec.thoughts, Hub.progress.value.met.values.sumOf { it.won + it.lost }, floor, ::shown) }
    var said by remember { mutableStateOf<String?>(null) }
    fun notice(what: String) = musing.notice(what, SystemClock.elapsedRealtime())
    LaunchedEffect(running) {
        if (running) notice("start")
        var until = 0L
        while (running) {
            val now = SystemClock.elapsedRealtime()
            if (said != null && (now >= until || musing.cutOff)) said = null
            musing.next(now)?.let { said = it; until = now + shown(it) }
            delay(100)
        }
        said = null
    }
    Aloud("hero", said)
    LaunchedEffect(me.out) { if (me.out) notice("hit") }
    others.forEach { o -> key(o.id) { val got = o.out && o.outBy == me.id; LaunchedEffect(got) { if (got) notice("knockout") } } }
    LaunchedEffect(nearly) { if (nearly) notice("close") }
    // As with the rivals, a new place has to last a moment before it is worth a thought.
    var before by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(me.place, running) {
        if (!running || !laps) return@LaunchedEffect
        delay(if (before == null) 4_000 else 800)
        val was = before
        before = me.place
        if (was != null && was != me.place) notice(if (me.place < was) "lead" else "behind")
    }
    return said
}

/** The rival watches the race from the corner, with what they say beside them. The plate behind the face shows how it is going for them, also when the face is a painting and cannot. */
@Composable
private fun RivalFace(mood: Mood, t: Talk) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { t.said?.let { Speech(it, small = true) } }
    Box(Modifier.size(64.dp).plate(if (t.down) Ink.red else if (t.glad) Ink.yellow else mood.low, line = 2.dp)) { Avatar(t.rival, mood, Modifier.fillMaxSize(), t.act, bust = true, jolt = t.hits) }
}

/** One of several rivals, beside the name of the car they drive. */
@Composable
private fun SmallFace(mood: Mood, t: Talk, size: Dp = 40.dp) =
    Box(Modifier.size(size).plate(if (t.down) Ink.red else if (t.glad) Ink.yellow else if (t.said != null) Ink.bone else mood.low, line = 2.dp)) { Avatar(t.rival, mood, Modifier.fillMaxSize(), t.act, bust = true, jolt = t.hits) }

/** Two words across the track when it gets serious. They slam in, stay a moment and are gone. */
@Composable
private fun Slam(text: String) {
    var on by remember(text) { mutableStateOf(true) }
    val drop = remember(text) { Animatable(1f) }
    LaunchedEffect(text) { drop.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 500f)) }
    LaunchedEffect(text) { delay(1_500); on = false }
    if (on) Say(text, Type.poster.copy(textAlign = TextAlign.Center), Modifier.graphicsLayer { scaleX = 1f + drop.value * 1.2f; scaleY = scaleX; rotationZ = -4f; alpha = (1f - drop.value).coerceIn(0f, 1f) }.plate(Ink.red, 4).padding(horizontal = 22.dp, vertical = 8.dp), color = Ink.asphalt, lines = 1)
}

/** A mark earned while you drive. */
@Composable
private fun Earned(w: Wall, modifier: Modifier) {
    var on by remember(w) { mutableStateOf(true) }
    LaunchedEffect(w) { delay(3_200); on = false }
    if (on) Row(modifier.plate(Ink.yellow, line = 2.dp).padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Say("${w.number}", Type.title, color = if (contrast(Ink.main, Ink.yellow) > 2f) Ink.main else Ink.asphalt); Say("New mark: ${w.name}", Type.head, color = Ink.asphalt, lines = 1)
    }
}

/** The start number lands with a squash. */
@Composable
private fun Count(n: Int) {
    val drop = remember(n) { Animatable(1f) }
    LaunchedEffect(n) { drop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 420f)) }
    Say("$n", Type.poster.copy(fontSize = Type.poster.fontSize * 2.6f, lineHeight = Type.poster.lineHeight * 2.6f), Modifier.graphicsLayer { scaleX = 1f - drop.value * 0.35f; scaleY = 1f + drop.value * 0.8f; translationY = -drop.value * 70.dp.toPx() }, color = Ink.red)
}

private fun percent(energy: Float) = "${(energy * 100).roundToInt().coerceAtLeast(if (energy > 0) 1 else 0)} %"
private fun count(n: Int, one: String) = if (n == 1) "1 $one" else "$n ${one}s"

/** In a derby there are no laps to count, only who is still running. */
@Composable
private fun Survivors(left: Int, seats: Int, me: CarView, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Say("$left/$seats", Type.figure, lines = 1)
    Say("running", Type.small)
    Say(if (me.wreckedMs != null) "out" else percent(me.energy), Type.title, color = if (me.energy < 0.3f) Ink.red else Ink.bone, lines = 1)
}

@Composable
private fun Status(me: CarView, laps: Boolean, target: Int, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Say(if (laps) "${(me.laps + 1).coerceAtMost(target)}/$target" else "${me.knockouts}/$target", Type.figure, lines = 1)
    Say(if (laps) "lap" else "knockouts", Type.small)
    Say(when (me.place) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${me.place}th" }, Type.title, color = if (me.place == 1) Ink.yellow else Ink.bone)
}

/** One line for whatever needs the player's attention most. */
@Composable
private fun Notice(v: GameView, me: CarView, garage: List<GarageCar>, empty: Boolean) {
    val seated = v.cars.filter { it.role != Role.OFF }
    val lost = seated.firstOrNull { it.lost }
    val charging = garage.onCharger()
    val weak = garage.firstOrNull { c -> c.battery.low && seated.any { it.id == c.id } }
    val text = when {
        seated.any { it.linkDown } -> "${seated.first { it.linkDown }.name} dropped out. Reconnecting; its laps are kept."
        empty -> "Player 2's controller is gone, so their car stops. Switch it on again."
        charging != null -> charging
        lost != null -> "${lost.name} is off the track. Put it back on the road, then tap Go." + if (v.setup?.mode == Mode.DERBY && lost.wreckedMs == null) " It loses health out there." else ""
        seated.any { it.wrongWay } -> "${seated.first { it.wrongWay }.name} is facing the wrong way. Turn it around."
        me.coward && !me.out -> "Hit somebody! You lose health until you do."
        me.stiff && v.setup?.mode == Mode.DERBY && !me.out && v.news == null -> "${me.name} does not turn round, so Turn is off."
        v.trackSuspect -> "The track looks different from the scan. Scan it again after this match."
        v.news != null -> v.news
        weak != null -> "${weak.name}'s battery is low${if (weak.battery.worn) " and worn" else ""}. It may stop soon."
        else -> null
    }
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Say(text ?: "", Type.body.copy(textAlign = TextAlign.Center), Modifier.weight(1f), color = if (text == v.news) Ink.bone else Ink.yellow, lines = 2)
        if (lost != null && seated.none { it.linkDown }) Key("Go", main = true) { Hub.putBack(lost.id) }
    }
}

@Composable
private fun Throttle(value: Float, modifier: Modifier, set: (Float) -> Unit) {
    // The touch code below starts once and stays: it must always reach the newest [set], not the one from its first touch.
    val latest by rememberUpdatedState(set)
    Canvas(
        modifier.systemGestureExclusion().clip(RoundedCornerShape(4.dp)).semantics { contentDescription = "Speed"; progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f); setProgress { latest(it); true } }
            .pointerInput(Unit) {
                fun at(y: Float) = (1 - (y - 24.dp.toPx()) / (size.height - 48.dp.toPx())).coerceIn(0f, 1f).let { if (it < 0.05f) 0f else it }
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).let { it.consume(); latest(at(it.position.y)) }
                    do { val e = awaitPointerEvent(); e.changes.firstOrNull()?.let { it.consume(); if (it.pressed) latest(at(it.position.y)) } } while (e.changes.any { it.pressed })
                }
            },
    ) {
        drawRect(Ink.road)
        val pad = 24.dp.toPx()
        val y = pad + (size.height - pad * 2) * (1 - value)
        // Kerb stripes fill up as the car goes faster.
        val step = 22.dp.toPx()
        var top = size.height
        var red = true
        while (top > y) { val h = minOf(step, top - y); drawRect(if (red) Ink.main else Ink.bone, Offset(0f, top - h), Size(size.width, h)); top -= step; red = !red }
        drawRoundRect(Ink.bone, Offset(6.dp.toPx(), y - 16.dp.toPx()), Size(size.width - 12.dp.toPx(), 32.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
        for (k in -1..1) drawLine(Ink.asphalt, Offset(size.width * 0.3f, y + k * 6.dp.toPx()), Offset(size.width * 0.7f, y + k * 6.dp.toPx()), 2.dp.toPx())
    }
}

@Composable
private fun LaneKey(right: Boolean, modifier: Modifier) {
    val dir = if (right) 1 else -1
    Canvas(modifier.plate(Ink.plate, if (right) 3 else 5).semantics { contentDescription = if (right) "One lane right" else "One lane left"; onClick { Hub.lane(dir); true } }.hold(dir, { Hub.lane(dir) })) {
        val w = size.height * 0.16f * dir
        drawPath(Path().apply { moveTo(center.x - w, center.y - size.height * 0.2f); lineTo(center.x + w, center.y); lineTo(center.x - w, center.y + size.height * 0.2f) }, Ink.onPlate, style = Stroke(6.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter))
    }
}

internal fun ringOf(v: ItemView) = when { v.overheated -> Ink.red; v.item.attack && v.inReach && v.ready -> Ink.yellow; v.held -> Ink.bone; else -> Ink.seam }

/** One ring tells how long to wait, how hot it is, or how far it is charged. */
internal fun DrawScope.ringPart(v: ItemView, w: Float) {
    val part = when { v.charge > 0 -> v.charge; v.heat > 0 -> v.heat; v.wait > 0 -> v.wait; else -> 0f }
    if (part > 0) drawArc(if (v.charge > 0) Ink.bone else Color(0xFFFF9B3D), -90f, 360 * part, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
}

@Composable
private fun ItemKey(slot: Int, v: ItemView, size: Int) {
    Box(
        Modifier.size(size.dp).semantics(mergeDescendants = true) { contentDescription = v.name; onClick { Hub.press(slot); Hub.release(slot); true } }.hold(slot, { Hub.press(slot) }, { Hub.release(slot) }),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(if (v.ready || v.held) (if (v.item.attack) Ink.main else if (v.item.id == DerbyRule.TURN) Ink.plate else Ink.seam) else Ink.road)
            val w = 6.dp.toPx()
            drawCircle(ringOf(v), this.size.minDimension / 2 - w / 2, style = Stroke(w))
            ringPart(v, w)
        }
        Say(if (v.overheated) "Too hot" else v.name, Type.small.copy(textAlign = TextAlign.Center, fontFamily = Type.head.fontFamily), Modifier.padding(10.dp).clip(CircleShape), color = if ((v.item.attack || v.item.id == DerbyRule.TURN) && (v.ready || v.held)) (if (v.item.attack) Ink.onMain else Ink.onPlate) else Ink.bone, lines = 2)
    }
}

@Composable
fun Results(v: GameView, m: Match?, picked: String?, p: Progress, a: Award?, all: Boolean, again: () -> Unit, done: () -> Unit) {
    val r = v.result ?: return
    val s = r.setup
    val field = v.cars.filter { it.role != Role.OFF }.sortedBy { it.place }
    val duel = r.duel
    // One of the people won, which with two of them need not be you.
    val person = field.first().role.person
    // Whoever won has the last word. If that was you, it is the first rival you picked. Two people have enough to say to each other.
    val who = if (duel != null) field.first().who else if (r.won) picked else field.first().let { it.who ?: picked.takeIf { _ -> field.none { c -> c.who != null } } }
    val crowd = field.count { it.who != null } > 1
    val mood = if (person) Script.victory else Script.of(who)
    val met = p.met[who].takeIf { duel == null }
    val (moment, n) = farewell(m, met, r.won, if (r.won) a?.prize != null else (met?.lost ?: 0) <= 1)
    var act by remember { mutableStateOf(if (r.won) Act.SLUMP else Act.CHEER) }
    LaunchedEffect(Unit) { if (r.won) { delay(1_700); act = Act.CLAP } }       // a good loser
    Box(Modifier.fillMaxSize().background(Ink.asphalt)) {
        Backdrop(mood, Modifier.fillMaxSize(), 0.16f)
        Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(20.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Say(if (duel != null && person) "Player ${duel.winner.number} wins" else if (r.won) "You win" else "${field.first().name} wins", Type.poster, color = if (person) Ink.yellow else Ink.bone, lines = 2)
                if (duel != null && !person) Say(duel.better?.let { "Player ${it.number} did better than Player ${3 - it.number}." } ?: "Player 1 and Player 2 are level.", Type.head)
                if (who != null) Hub.spec.voices[who]?.any(moment, n)?.let { Say(Hub.spec.rivals.getValue(who).name + (met?.let { t -> ".  You ${t.won}, them ${t.lost}" } ?: ""), Type.small); Spacer(Modifier.height(6.dp)); Speech(it)
                    val thought = Hub.spec.thoughts.any(if (r.won) "win" else "lose", p.met.values.sumOf { t -> t.won + t.lost })!!
                    Spacer(Modifier.height(6.dp)); Thought(thought, Modifier, small = true); Aloud(listOf(who to it, "hero" to thought), 1_100) }
                val first = field.first()
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    HeroCar(first.model.id, "front", mood, first.name, Modifier.weight(if (r.won) 1f else 1.5f).fillMaxHeight())
                    if (r.won) HeroPicture(Modifier.weight(1f).fillMaxHeight().offset(y = 20.dp), whole = true) else if (who != null) Avatar(who, mood, Modifier.weight(1f).fillMaxHeight(), act)
                }
            }
            Column(Modifier.weight(1.1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Panel(Modifier.fillMaxWidth()) {
                    field.forEach { c ->
                        Row(Modifier.padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Say("${c.place}", Type.head, Modifier.width(18.dp))
                            if (duel != null && c.role.person) Badge(c.role)
                            Column(Modifier.weight(1f)) {
                                Say(c.name, Type.head, lines = 1)
                                if (duel != null) { if (!c.role.person) Say(Hub.spec.rivals[c.who]?.name ?: "Rival", Type.small, lines = 1) }
                                else if (crowd) Say(Hub.spec.rivals[c.who]?.let { x -> x.name + (p.met[x.id]?.let { t -> ". You ${t.won}, them ${t.lost}" } ?: "") } ?: if (c.role == Role.HUMAN) "You" else "Rival", Type.small, lines = 1)
                            }
                            Say((if (s.mode == Mode.DERBY) (c.wreckedMs?.let { "wrecked after ${clock(it)}" } ?: "still running, ${percent(c.energy)} left") + (if (c.knockouts > 0) ", ${count(c.knockouts, "wreck")}" else "") else if (s.mode.byLaps) c.finishedMs?.let { clock(it) } ?: "${c.laps} of ${s.target} laps" else count(c.knockouts, "knockout")) + (c.bestLapMs.takeIf { s.mode != Mode.DERBY }?.let { ", best lap ${clock(it)}" } ?: ""), Type.small)
                        }
                    }
                }
                if (duel != null) ScorePanel(Modifier.fillMaxWidth())
                if (all && a?.goals?.isNotEmpty() == true) Panel(Modifier.fillMaxWidth(), marked = true) { Say("All ${Hub.spec.goals.size} stars", Type.title, color = Ink.yellow); Say("Nine rivals, three tiers, nobody left to beat. The arena is yours.") }
                if (a != null) Panel(Modifier.fillMaxWidth()) {
                    if (m != null && a.goals.isEmpty()) Say(if (r.won) "No new goal this time. Check what each star asks for." else "${Hub.spec.rivals.getValue(m.rival).name} keeps the stars. Win to earn one.")
                    a.goals.forEach { g -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Say("\u2605", color = Ink.yellow); Say(Campaign.text(g, Hub.spec, ::carWord), modifier = Modifier.weight(1f)); Say("+${g.coins} coins", color = Ink.yellow) } }
                    Row { Say(if (r.won) "For the win" else "For finishing", modifier = Modifier.weight(1f)); Say("+${a.coins} coins", color = Ink.yellow) }
                    Row { Say(if (a.levelNow > a.levelBefore) "${carWord(a.car.id)} reached level ${a.levelNow}" else "${carWord(a.car.id)}, level ${a.levelNow}", modifier = Modifier.weight(1f), color = if (a.levelNow > a.levelBefore) Ink.green else Ink.bone); Say("+${a.xp} points") }
                }
                // The marks come first: they are about how you drove, not only whether you won.
                a?.marks?.forEach { w -> Panel(Modifier.fillMaxWidth(), marked = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Say("New mark: ${w.name}", Type.head, Modifier.weight(1f), color = Ink.yellow); Tally(Hub.spec.story.walls.filter { it.id in p.marks }.map { it.number }.toSet(), Modifier.width(96.dp).height(24.dp)) }
                    Say(w.page)
                } }
                if (a?.marks?.isNotEmpty() == true && p.marks.size == Hub.spec.story.walls.size) Panel(Modifier.fillMaxWidth(), marked = true) { Say(Hub.spec.story.sixteen.name, Type.title, color = Ink.yellow); Say(Hub.spec.story.sixteen.page) }
                if (r.won && duel == null && p.streak > 1) Say("${p.streak} wins in a row", Type.head, color = Ink.yellow)
                a?.prize?.let { p -> Panel(Modifier.fillMaxWidth(), marked = true) {
                    val i = p.item; val u = p.upgrade
                    if (i != null) { Say("Prize box: " + Hub.spec.itemName(i) + if (i.level > 1) ", level ${i.level}" else "", Type.head, color = Ink.yellow); Say(Hub.spec.itemBlurb(i), Type.small) }
                    else if (u != null) { Say("Prize box: " + Hub.spec.upgradeName(u) + if (u.level > 1) ", level ${u.level}" else "", Type.head, color = Ink.yellow); Say(Hub.spec.upgradeText(u), Type.small) }
                    else Say("Prize box: ${p.coins} coins", Type.head, color = Ink.yellow)
                    if (i != null || u != null) Say("It is in the workshop of ${carWord(a.car.id)}.", Type.small)
                } }
                if (a?.opened?.isNotEmpty() == true) Say("Now open: " + a.opened.joinToString { "${Hub.spec.rivals.getValue(it.rival).name} ${Campaign.TIERS[it.tier]}" }, Type.body, color = Ink.yellow)
              }
                if (v.homing) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Say("The cars are driving back to the starting line.", Type.body, Modifier.weight(1f))
                    Key("Stop them") { Hub.stopHoming() }
                }
                // Always in sight, however much there is to celebrate above.
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Key("Race again", Modifier.weight(1f), main = true, start = true, onClick = again)
                    Key("Done", Modifier.weight(1f), onClick = done)
                }
            }
        }
        if (person) Confetti(mood, Modifier.fillMaxSize())
        Kerb(Modifier.align(Alignment.TopStart))
        // The thumbs are still where the race was. A shot fired too late must not stop the cars or start something new.
        var awake by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(1_000); awake = true }
        if (!awake) Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
    }
}

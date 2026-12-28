package com.trackrivals.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trackrivals.game.Campaign
import com.trackrivals.game.Frame
import com.trackrivals.game.Hub
import com.trackrivals.game.Met
import com.trackrivals.game.Needs
import com.trackrivals.game.Progress
import com.trackrivals.game.Scene
import com.trackrivals.game.Role as Seat

private const val PER_PAGE = 3

/** Where a scene belongs, in words. */
fun place(s: Scene): String = when {
    s.chapter > 0 -> "Chapter ${s.chapter}"
    s.match > 0 -> Hub.spec.matches[s.match - 1].let { "${Hub.spec.rivals.getValue(it.rival).name}, ${Campaign.TIERS[it.tier]}" }
    s.newcomer > 0 -> "The cars"
    s.car != null -> "${carWord(s.car)}, ${Hub.spec.whose[s.car] ?: "one of the cars"}"
    else -> "The end"
}

/** What a closed scene about a car waits for, in words. */
private fun waitsFor(s: Scene, p: Progress): String {
    val m = if (s.after > 0 && s.after !in p.boxes) Hub.spec.matches[s.after - 1].let { "beat ${Hub.spec.rivals.getValue(it.rival).name} in ${Campaign.TIERS.getValue(it.tier).lowercase()}" } else null
    val c = when {
        s.newcomer > 0 -> if (s.newcomer == 1) "connect a new car" else "connect another new car"
        s.needs == Needs.HERE -> "connect ${carWord(s.car!!)}".takeIf { s.car !in p.here }
        s.needs == Needs.DRIVEN -> "finish a match in ${carWord(s.car!!)}".takeIf { p.car(s.car).xp == 0 }
        else -> null
    }
    if (c != null && m != null && s.needs == Needs.DRIVEN) return "Drive ${carWord(s.car!!)}, $m"
    return listOfNotNull(c, m).joinToString(" and ").ifEmpty { "read the part before it" }.replaceFirstChar { it.uppercase() }
}

/** The car in a picture: a certain one, the newcomer the scene is about, or the one you drive. */
private fun carIn(f: Frame, s: Scene): String =
    (if (s.newcomer > 0) Hub.spec.story.newcomers(Hub.progress.value).getOrNull(s.newcomer - 1) else f.car) ?: Hub.garage.value.firstOrNull { it.role == Seat.HUMAN }?.model?.id ?: "car_truck"

/** A scene as comic pages. Every tap brings the next picture, the last one ends it. */
@Composable
fun Comic(s: Scene, done: () -> Unit) {
    var shown by rememberSaveable(s.id) { mutableIntStateOf(1) }
    val page = (shown - 1) / PER_PAGE
    val pages = s.panels.chunked(PER_PAGE)
    // Whoever is in the picture speaks first, then comes what the hero thinks, once that is recorded.
    s.panels[shown - 1].let { f -> Aloud(listOfNotNull(f.says?.let { f.who to it }, f.cap?.let { "hero" to it }), 250) }
    val next: () -> Unit = { if (shown < s.panels.size) shown += 1 else done() }
    BackHandler { done() }
    val touch = remember { MutableInteractionSource() }
    Column(
        Modifier.fillMaxSize().background(Ink.well).focusProperties { canFocus = false }.clickable(touch, null, onClick = next)
            .windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) { Say(place(s), Type.small, lines = 1); Say(s.title.uppercase(), Type.title, color = Ink.yellow, lines = 1) }
            if (pages.size > 1) Say("Page ${page + 1} of ${pages.size}", Type.small)
            if (shown < s.panels.size) Key("Skip", onClick = done)
            Key(if (shown < s.panels.size) "Next" else "Close", main = true, start = true, onClick = next)
        }
        Spacer(Modifier.height(10.dp))
        key(s.id, page) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                pages[page].forEachIndexed { i, f ->
                    Box(Modifier.weight(1f).fillMaxHeight()) { if (page * PER_PAGE + i < shown) Picture(f, s, i, pages[page].size) }
                }
            }
        }
    }
}

/** A comic frame: its sides lean, except at the edge of the page. */
private class Leaning(val left: Boolean, val right: Boolean, val by: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val d = with(density) { by.toPx() }
        return Outline.Generic(Path().apply { moveTo(if (left) d else 0f, 0f); lineTo(size.width, 0f); lineTo(size.width - if (right) d else 0f, size.height); lineTo(0f, size.height); close() })
    }
}

@Composable
private fun Picture(f: Frame, s: Scene, place: Int, of: Int) {
    val still = LocalEffects.current.level == 0
    val drop = remember { Animatable(if (still) 0f else 1f) }
    LaunchedEffect(Unit) { drop.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 380f)) }
    val shape = remember { Leaning(place > 0, place < of - 1, 14.dp) }
    val m = Script.scene(f.at)
    Box(
        Modifier.fillMaxSize().graphicsLayer { scaleX = 1f - drop.value * 0.10f; scaleY = scaleX; alpha = (1f - drop.value * 1.4f).coerceIn(0f, 1f); rotationZ = drop.value * if (place % 2 == 0) -2f else 2f }
            .clip(shape).drawWithContent { drawContent(); drawOutline(shape.createOutline(size, layoutDirection, this), Ink.bone, style = Stroke(6.dp.toPx(), join = StrokeJoin.Miter)) },
    ) {
        Backdrop(m, Modifier.fillMaxSize(), if (f.at == "hall") 0f else 0.10f)
        val people = f.who != "nobody" && f.who != "car"
        Column(Modifier.fillMaxSize().padding(start = if (place > 0) 20.dp else 12.dp, end = if (place < of - 1) 20.dp else 12.dp, top = 12.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (f.says != null) Bubble(f.says, Modifier.fillMaxWidth()) else f.cap?.let { Thought(it) }
            // A painted figure is cut off at the knee, so it has to stand on the lower edge of the picture or behind the words.
            val low = if (f.says != null && f.cap != null) 0.dp else 12.dp
            Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { translationY = low.toPx() }, contentAlignment = Alignment.BottomCenter) {
                when {
                    people && f.face -> Face(f.who, m, Modifier.fillMaxSize())
                    f.who == "hero" -> HeroPicture(Modifier.fillMaxSize(), whole = true)
                    people -> Avatar(f.who, m, Modifier.fillMaxSize())
                    f.who == "car" -> { val mine = remember(f) { carIn(f, s) }; HeroCar(mine, "front", m, "A car on the track", Modifier.fillMaxSize().padding(bottom = 14.dp), hops = false) }
                    f.prop != null -> Prop(f.prop, Modifier.fillMaxSize().padding(top = 8.dp, bottom = 10.dp))
                }
            }
            if (f.says != null) f.cap?.let { Thought(it) }
        }
    }
}

/** What the hero thinks: a caption box, because nobody else can hear it. */
@Composable
internal fun Thought(text: String, modifier: Modifier = Modifier.fillMaxWidth(), small: Boolean = false) =
    Say(text, (if (small) Type.small.copy(fontWeight = FontWeight.SemiBold) else Type.body).copy(color = Ink.asphalt), modifier.plate(Ink.yellow, line = 2.dp).padding(horizontal = if (small) 8.dp else 10.dp, vertical = if (small) 5.dp else 7.dp), color = Ink.asphalt)

/** What somebody says: a bubble with its tail towards the one who speaks. */
@Composable
private fun Bubble(text: String, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Speech(text, Modifier.fillMaxWidth())
    Canvas(Modifier.size(26.dp, 12.dp).semantics { }) {
        val p = Path().apply { moveTo(0f, -3f); lineTo(size.width * 0.7f, size.height); lineTo(size.width * 0.75f, -3f) }
        drawPath(p, Ink.bone); drawPath(p, Ink.well, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
    }
}

/** Fifteen marks in bundles of five, the way they are scratched on the hero's chest. */
@Composable
fun Tally(got: Set<Int>, modifier: Modifier = Modifier) = Canvas(modifier.semantics { contentDescription = "${got.size} of 15 marks" }) {
    val group = size.width / 3
    for (n in 1..15) {
        val g = (n - 1) / 5; val k = (n - 1) % 5
        val x = g * group; val w = group * 0.74f
        val c = if (n in got) Ink.main else Ink.seam
        val thick = size.height * 0.11f
        if (k < 4) drawLine(c, Offset(x + w * (0.16f + k * 0.22f), size.height * 0.14f), Offset(x + w * (0.13f + k * 0.22f), size.height * 0.88f), thick, StrokeCap.Round)
        else drawLine(c, Offset(x + w * 0.02f, size.height * 0.74f), Offset(x + w * 0.96f, size.height * 0.26f), thick, StrokeCap.Round)
    }
}

fun record(name: String, m: Met?): String = if (m == null) "You have not raced $name yet." else "You ${m.won}, $name ${m.lost}"

// ---- the story page ----

@Composable
fun StoryPage(p: Progress, back: () -> Unit, read: (Scene) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val st = Hub.spec.story
    Page("Story", back, Script.scene("hall"), 0f, actions = { Pick(listOf(0 to "Chapters", 1 to "Rivals", 2 to "Fifteen walls"), tab, start = true) { tab = it } }) {
        when (tab) { 0 -> Chapters(p, read); 1 -> Files(p); else -> Walls(p, st.walls.filter { it.id in p.marks }.map { it.number }.toSet()) }
    }
}

@Composable
private fun Chapters(p: Progress, read: (Scene) -> Unit) {
    val spec = Hub.spec
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        spec.story.chapters.forEach { c ->
            item(key = c.id) { Entry(c, p, "Opens at ${Campaign.stars(spec.story.starsFor(c, spec))}", Modifier.fillMaxWidth(), true, read) }
            val scenes = spec.story.matches.filter { spec.matches[it.match - 1].chapter == c.chapter }
            items(scenes.chunked(3), key = { it.first().id }) { row ->
                Row(Modifier.padding(start = 26.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { s -> Entry(s, p, "Win this match", Modifier.weight(1f), false, read) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        item { Say("The cars", Type.title, Modifier.padding(top = 8.dp)) }
        items(spec.story.rides.chunked(2), key = { it.first().id }) { row ->
            Row(Modifier.padding(start = 26.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { s -> Entry(s, p, waitsFor(s, p), Modifier.weight(1f), false, read) }
                repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        item { Entry(spec.story.epilogue, p, "Earn all ${spec.goals.size} stars", Modifier.fillMaxWidth(), true, read) }
    }
}

@Composable
private fun Entry(s: Scene, p: Progress, how: String, modifier: Modifier, big: Boolean, read: (Scene) -> Unit) {
    val open = Hub.spec.story.open(s, Hub.spec, p)
    val fresh = open && s.id !in p.seen
    val touch = remember { MutableInteractionSource() }
    Row(
        modifier.squashy(touch).marked(touch).heightIn(min = 52.dp).plate(if (!open) Ink.road else if (big) Ink.plate else lerp(Ink.plate, Ink.onPlate, 0.11f), if (open) s.title.length else 0, 2.dp)
            .clickable(touch, LocalIndication.current, enabled = open) { read(s) }.padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Say(place(s), Type.small, color = if (open) Ink.onPlate else Ink.dim, lines = 1)
            Say(if (open) s.title else how, if (big && open) Type.title else Type.head, color = if (open) Ink.onPlate else Ink.dim, lines = 1)
        }
        if (fresh) Say("New", Type.head, color = Ink.mark)
    }
}

/** What you know about each rival. It grows with every tier you win. */
@Composable
private fun Files(p: Progress) {
    val spec = Hub.spec
    var chosen by rememberSaveable { mutableStateOf("rival_1") }
    val r = spec.rivals.getValue(chosen)
    val theirs = spec.matches.filter { it.rival == chosen }.sortedBy { it.tier }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        LazyColumn(Modifier.width(192.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(spec.rivals.values.toList(), key = { it.id }) { x ->
                val touch = remember { MutableInteractionSource() }
                Row(
                    Modifier.marked(touch).fillMaxWidth().heightIn(min = 52.dp).plate(if (x.id == chosen) Ink.main else Ink.road).clickable(touch, LocalIndication.current) { chosen = x.id }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(42.dp).plate(Script.of(x.id).low, line = 1.5.dp)) { Avatar(x.id, Script.of(x.id), Modifier.fillMaxSize(), bust = true) }
                    Say(x.name, Type.head, color = if (x.id == chosen) Ink.onMain else Ink.bone, lines = 1)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel(Modifier.fillMaxWidth()) { Say(r.name, Type.title); Say(r.who, Type.body); Spacer(Modifier.height(4.dp)); Say(record(r.name, p.met[r.id]), Type.small) }
            theirs.forEachIndexed { i, m ->
                val known = m.number in p.boxes
                Panel(Modifier.fillMaxWidth()) {
                    Say(Campaign.TIERS.getValue(m.tier), Type.small, color = if (known) Ink.yellow else Ink.dim)
                    Say(if (known) r.file[i] else "Win in ${Campaign.TIERS.getValue(m.tier).lowercase()} to find out more.", Type.head, color = if (known) Ink.bone else Ink.dim)
                }
            }
        }
        val mood = Script.of(chosen)
        Box(Modifier.width(224.dp).fillMaxHeight()) { Halo(mood, Modifier.fillMaxSize()); Avatar(chosen, mood, Modifier.fillMaxSize()) }
    }
}

/** The hero's own past: a page for every mark. */
@Composable
private fun Walls(p: Progress, got: Set<Int>) {
    val st = Hub.spec.story
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.width(210.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Say(if (3 in p.boxes) st.hero.name else "No name yet", Type.title); Tally(got, Modifier.fillMaxWidth().height(44.dp).padding(vertical = 4.dp))
            HeroPicture(Modifier.fillMaxWidth().weight(1f))
        }
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Say("Drive in a certain way to earn a mark. Each one brings back a wall. Marks give no coins or stars.", Type.body) }
            items(st.walls + st.sixteen, key = { it.number }) { w ->
                val known = if (w.number == 16) got.size == 15 else w.number in got
                Panel(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Say("${w.number}", Type.figure, Modifier.width(44.dp), color = if (known) Ink.main else Ink.seam)
                        Column(Modifier.weight(1f)) {
                            Say(w.name, Type.head, color = if (known) Ink.bone else Ink.dim)
                            Say(w.how, Type.small)
                            if (known) { Spacer(Modifier.height(4.dp)); Say(w.page, Type.body, color = Ink.yellow) }
                        }
                    }
                }
            }
        }
    }
}

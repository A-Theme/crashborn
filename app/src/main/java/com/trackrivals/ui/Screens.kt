package com.trackrivals.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trackrivals.game.Campaign
import com.trackrivals.game.GameView
import com.trackrivals.game.GarageCar
import com.trackrivals.game.Guests
import com.trackrivals.game.Hub
import com.trackrivals.game.Match
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Progress
import com.trackrivals.game.Seats
import com.trackrivals.game.Settings
import com.trackrivals.game.drivers
import com.trackrivals.game.lineUp
import com.trackrivals.game.Quick
import com.trackrivals.game.seated
import com.trackrivals.game.onCharger
import com.trackrivals.link.LinkState
import com.trackrivals.link.Missing
import com.trackrivals.sound.Ears
import com.trackrivals.sound.Names
import com.trackrivals.game.Role as Seat

private val GarageCar.ready get() = link == LinkState.READY

/** What still has to happen before a match can start, and the screen that fixes it. */
fun blocker(v: GameView, cars: List<GarageCar>): Pair<String, Screen>? = when {
    cars.count { it.ready && it.role != Seat.OFF } < 2 -> "Connect two cars" to Screen.GARAGE
    v.track == null -> "Scan your track" to Screen.TRACK
    else -> null
}

private fun trackLine(v: GameView): String = v.track?.let { t -> (v.layout?.name ?: shapeName(t) ?: "Your own layout") + (if (t.hasStrip) ", with the ${Hub.spec.strip.name}" else "") } ?: "Not scanned yet"

private fun storyLine(p: Progress): String {
    val st = Hub.spec.story
    val chapter = st.chapters.last { it.chapter == 1 || st.open(it, Hub.spec, p) }
    return "Chapter ${chapter.chapter}: ${chapter.title}, ${p.marks.size} of ${st.walls.size} marks"
}

@Composable
fun Home(v: GameView, cars: List<GarageCar>, p: Progress, s: Settings, last: Screen, go: (Screen) -> Unit) {
    val mine = cars.firstOrNull { it.role == Seat.HUMAN }
    Box(Modifier.fillMaxSize().background(Ink.asphalt)) {
    Backdrop(Script.home, Modifier.fillMaxSize())
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1.35f).fillMaxHeight()) {
            Column(Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(start = 24.dp, top = 26.dp)) { Say("CRASH\nBORN", Type.poster); Spacer(Modifier.height(10.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Key("Sound", start = last == Screen.SOUND) { go(Screen.SOUND) }
                Key("Theme", start = last == Screen.THEME) { go(Screen.THEME) }
            } }
            HeroPicture(Modifier.align(Alignment.TopEnd).padding(top = 14.dp).fillMaxHeight().fillMaxWidth(0.62f))
            if (mine != null) HeroCar(mine.model.id, "front", Script.home, mine.name, Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 30.dp).fillMaxWidth(0.60f).aspectRatio(1.5f))
            Row(
                Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.displayCutout).padding(start = 18.dp, bottom = 14.dp).plate(Ink.road, line = 2.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (mine != null && mine.battery.full != null) Cell(mine.battery)
                Say(if (mine == null) "No car connected" else "${mine.name}${mine.battery.short?.let { ", $it" } ?: ""}" + if (s.practice) " (practice car)" else "", Type.small)
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 14.dp, horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val m = Modifier.weight(1f)
            Door("Campaign", "${p.stars.size} of ${Hub.spec.goals.size} stars, ${p.coins} coins", m, main = true, start = last == Screen.CAMPAIGN) { go(Screen.CAMPAIGN) }
            Door("Story", storyLine(p), m, start = last == Screen.STORY) { go(Screen.STORY) }
            Door("Quick race", "Race, Battle or Demolition Derby", m, start = last == Screen.QUICK) { go(Screen.QUICK) }
            Door("Garage", garageLine(cars), m, start = last == Screen.GARAGE) { go(Screen.GARAGE) }
            Door("Track", trackLine(v), m, start = last == Screen.TRACK) { go(Screen.TRACK) }
        }
    }
    Kerb(Modifier.align(Alignment.TopStart))
    }
}

/** How many cars are ready, and the one that will stop first. */
internal fun garageLine(cars: List<GarageCar>): String {
    val on = cars.filter { it.ready }
    val least = on.mapNotNull { it.battery.full }.minOrNull()
    return when {
        on.isEmpty() -> "Connect your cars"
        on.size == 1 -> "1 car ready" + (least?.let { ", battery $it %" } ?: "")
        else -> "${on.size} cars ready" + when (least) { null -> ""; 100 -> ", all at 100 %"; else -> ", lowest battery $least %" }
    }
}

@Composable
private fun Door(title: String, line: String, modifier: Modifier, main: Boolean = false, start: Boolean = false, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Column(modifier.squashy(touch).marked(touch).fillMaxWidth().plate(if (main) Ink.main else Ink.plate, title.length).startHere(start).clickable(touch, LocalIndication.current, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp), verticalArrangement = Arrangement.Center) {
        Say(title.uppercase(), Type.title, color = if (main) Ink.onMain else Ink.onPlate)
        Say(line, Type.small, color = if (main) Ink.onMain else Ink.onPlate, lines = 1)
    }
}

// ---- garage ----

@Composable
fun Garage(cars: List<GarageCar>, s: Settings, searching: Boolean, notice: String?, missing: Missing?, absent: List<String>, findCars: () -> Unit, go: (Screen) -> Unit, back: () -> Unit, work: (GarageCar) -> Unit) {
    val list = rememberLazyListState()
    // A controller starts on the first car, which would push the tip off the screen.
    val top = cars.isEmpty() || missing != null
    LaunchedEffect(missing != null) { if (missing != null) list.animateScrollToItem(0) }
    Page("Garage", back, Script.garage, 0.25f, actions = {
        Pick(listOf(false to "Real cars", true to "Practice"), s.practice) { Hub.set(s.copy(practice = it)); if (!it) findCars() }
        // Stays switched on during a search: a controller's marker would jump to Back, and a second press would leave the page.
        if (!s.practice) Key(if (searching) "Searching" else "Find cars", main = cars.isEmpty() && !searching, start = top) { if (!searching) findCars() }
    }) {
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (notice != null && !s.practice) item { Panel(Modifier.fillMaxWidth(), marked = true) { Say(notice) } }
            // Only one car needs help most of the time, so this comes before everything else.
            if (missing != null && notice == null) item { MissingPanel(missing) }
            item { ControllerPanel() }
            if (cars.isEmpty() && (missing == null || notice != null)) item {
                Panel(Modifier.fillMaxWidth()) {
                    Say(if (searching) "Looking for cars" else "No cars yet", Type.head)
                    Spacer(Modifier.height(4.dp))
                    Say("Take the cars off the charger, switch them on and close any other game that drives them. A car talks to one device at a time.", color = Ink.dim)
                }
            }
            items(cars, key = { it.id }) { CarRow(it, s.readings, !top && it.id == cars.first().id, work) }
            if (absent.isNotEmpty() && !s.practice) item {
                Panel(Modifier.fillMaxWidth()) {
                    Say("Not found: ${absent.joinToString()}", Type.head)
                    Say("Leave it if it is meant to be off. Otherwise switch it off and on with the grey button underneath, off the charger, and choose Find cars.", Type.small)
                }
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Say("Car speed", Type.head)
                            Say("Start gentle with worn batteries or a new layout. Timed campaign goals are set for Full.", Type.small)
                        }
                        Pick(SPEEDS, SPEEDS.minBy { kotlin.math.abs(it.first - s.speedLimit) }.first) { Hub.set(s.copy(speedLimit = it)) }
                    }
                }
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Say("Sound", Type.head)
                            Say(soundLine(s), Type.small)
                        }
                        Key("Change") { go(Screen.SOUND) }
                    }
                }
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Say("Effects", Type.head)
                            Say("Auto turns light and glow down if the phone gets slow or hot. It never changes how the cars drive.", Type.small)
                        }
                        Pick(listOf(Effects.AUTO to "Auto", Effects.FULL to "Full", Effects.LIGHT to "Light"), s.effects) { Hub.set(s.copy(effects = it)) }
                    }
                }
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Say("Car lights", Type.head)
                            Say("Headlights, tail lights and the light on top follow the race: braking, shots, hits, the last lap and the win. They use a little of the cars' batteries.", Type.small)
                        }
                        Pick(listOf(true to "On", false to "Off"), s.lights) { Hub.set(s.copy(lights = it)) }
                    }
                }
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Say("Test log", Type.head)
                            Say("Voltage, signal and speed of every car, and a record of each track test to share.", Type.small)
                        }
                        Key("Open") { go(Screen.DEBUG) }
                    }
                }
            }
        }
    }
}

private fun soundLine(s: Settings) = (if (s.music == 0) "No music" else "${Names.STYLES.getValue(s.style)} music") + ", " + listOf("effects" to s.sounds, "voices" to s.voices).joinToString { (n, l) -> "$n ${Names.LEVELS[l].second.lowercase()}" }

/** What the game sounds like. Every choice is heard at once. */
@Composable
fun SoundPage(s: Settings, back: () -> Unit) = Page("Sound", back, Script.garage, 0.25f) {
    @Composable
    fun Level(title: String, what: String, now: Int, pick: (Int) -> Unit) = Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) { Say(title, Type.head); Say(what, Type.small) }
            Pick(Names.LEVELS, now) { pick(it) }
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Panel(Modifier.fillMaxWidth()) {
                Say("Music style", Type.head)
                Say("Each has its own tune for the menus, for races and for battles.", Type.small)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Names.STYLES.toList().chunked(5).forEach { row -> Pick(row, s.style, start = row.any { it.first == s.style }) { Hub.set(s.copy(style = it, music = if (s.music == 0) 2 else s.music)) } }
                }
            }
        }
        item { Level("Music", "It steps back while somebody speaks, and stays off while another app plays music.", s.music) { Hub.set(s.copy(music = it)) } }
        item { Level("Engines and weapons", "All of it follows the phone's media volume.", s.sounds) { Hub.set(s.copy(sounds = it)); Ears.sample(false) } }
        item { Level("Voices", "The rivals say their lines out loud, in the story and on the track.", s.voices) { Hub.set(s.copy(voices = it)); Ears.sample(true) } }
    }
}

/** Six looks for the whole game. A tap puts one on, with its sounds and the music that fits it. */
@Composable
fun ThemePage(s: Settings, back: () -> Unit) = Page("Theme", back, Script.home, 0.35f) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Themes.all.chunked(3).forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { ThemeCard(it, it.id == Themes.now.id, Modifier.weight(1f).fillMaxHeight()) { Hub.set(s.copy(theme = it.id, style = it.music)) } } }
        }
    }
}

/** Shown in its own colours, so it can be judged before it is chosen. */
@Composable
private fun ThemeCard(t: Theme, on: Boolean, modifier: Modifier, choose: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val ink = t.ink
    Column(
        modifier.squashy(touch).marked(touch).clip(t.plate).background(ink.road).border(if (on) 5.dp else 3.dp, if (on) ink.main else ink.well, t.plate)
            .startHere(on).selectable(on, touch, LocalIndication.current, role = Role.RadioButton) { choose() }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) { Say(t.name.uppercase(), Type.title, Modifier.weight(1f), color = ink.bone, lines = 1); if (on) Say("On", Type.head, color = ink.yellow) }
        Say(t.about, Type.small, color = ink.dim, lines = 2)
        Say("Music: ${Names.STYLES.getValue(t.music)}", Type.small, color = ink.yellow, lines = 1)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.clip(t.plate).background(ink.main).padding(horizontal = 12.dp, vertical = 4.dp)) { Say("Race", Type.head, color = ink.onMain, lines = 1) }
            Box(Modifier.clip(t.plate).background(ink.plate).padding(horizontal = 12.dp, vertical = 4.dp)) { Say("Garage", Type.head, color = ink.onPlate, lines = 1) }
        }
    }
}

/** What brought a silent car back on the real track: a restart with its own button. */
@Composable
private fun MissingPanel(m: Missing) {
    Panel(Modifier.fillMaxWidth(), marked = true) {
        Say(m.title, Type.head)
        Spacer(Modifier.height(4.dp))
        Say("1. Take ${if (m.several) "each car" else "the car"} off the charger. If its lights are on, press the grey button underneath once so they go out.")
        Say("2. Press the button again to switch the car on.")
        Say("3. Choose Find cars at the top of this page.")
        Spacer(Modifier.height(4.dp))
        Say("A solid green light only means the car sat on the charger for 6 minutes, not that the game can find it. Close any other game that drives the cars, on every device: a car talks to one at a time.", Type.small)
    }
}

private val SPEEDS = listOf(0.6 to "Gentle", 0.8 to "Medium", 1.0 to "Full")

@Composable
private fun CarRow(c: GarageCar, readings: Boolean, first: Boolean, work: (GarageCar) -> Unit) {
    var renaming by remember(c.id) { mutableStateOf<String?>(null) }
    Panel(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.width(230.dp)) {
                CarPicture(c.model.id, "side", Modifier.fillMaxWidth().aspectRatio(2f), c.name)
                val edit = renaming
                if (edit == null) Say(c.name, Type.title, Modifier.focusProperties { canFocus = false }.clickable { renaming = c.name }, lines = 1)
                else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicTextField(edit, { renaming = it.take(18) }, Modifier.weight(1f).background(Ink.asphalt).padding(10.dp).semantics { contentDescription = "Car name" }, textStyle = Type.head, singleLine = true, cursorBrush = SolidColor(Ink.red))
                    Key("Save") { Hub.rename(c.id, edit); renaming = null }
                }
                Spacer(Modifier.height(4.dp))
                Say(
                    if (c.silent) "Connects but does not answer" else when (c.link) { LinkState.READY -> if (c.known) "Connected" else "Connected. A model this game has not seen; it races with standard weapons."; LinkState.CONNECTING -> "Connecting"; LinkState.OFF -> if (c.waiting) "Heard, but ${Seats.LINKS} cars are the most. Switch one off, then close and reopen the game." else "Out of reach or switched off" },
                    Type.small, color = if (c.silent) Ink.red else if (c.ready) Ink.green else Ink.dim,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pick(listOf(Seat.HUMAN to "You drive", Seat.RIVAL to "Rival", Seat.OFF to "Sits out"), c.role, start = first) { Hub.setRole(c.id, it) }
                    Spacer(Modifier.weight(1f))
                    Key("Blink", enabled = c.ready) { Hub.blink(c.id) }
                }
                c.swapped?.let { Say(it, Type.small, color = Ink.yellow) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Cell(c.battery)
                    c.battery.number?.let { Say(it, Type.title, color = if (c.battery.low) Ink.red else Ink.bone, lines = 1) }
                    Say(c.battery.state, Type.body, Modifier.weight(1f, fill = false), color = if (c.battery.onCharger) Ink.green else if (c.battery.low) Ink.red else Type.body.color)
                    if (readings) c.batteryMv?.let { Say(com.trackrivals.debug.Health.volts(it), Type.small) }
                }
                c.battery.note?.let { Say(it, Type.small, color = if (c.battery.worn) Ink.yellow else Type.small.color) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Say("Weapons: " + c.kit.attack.joinToString { Hub.spec.itemName(it) }, Type.small)
                        Say("Gadgets: " + c.kit.support.joinToString { Hub.spec.itemName(it) }, Type.small)
                        if (c.role == Seat.RIVAL) Say("As a rival it races with what the rival brings.", Type.small)
                    }
                    Key("Workshop") { work(c) }
                }
            }
        }
    }
}

// ---- track ----

@Composable
fun TrackPage(v: GameView, cars: List<GarageCar>, s: Settings, back: () -> Unit, go: (Screen) -> Unit) {
    val scanning = v.phase == Phase.SCANNING
    val charging = cars.onCharger()
    Page("Track", { if (scanning) Hub.stop(); back() }, Script.track, 0.62f) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.weight(1.3f).fillMaxHeight().background(Ink.asphalt.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
                if (scanning) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Say("${v.scanPieces}", Type.poster)
                    Say("pieces read so far")
                } else if (v.track != null) TrackMap(v.track, Modifier.fillMaxSize().padding(14.dp))
                else Say("Your track will appear here", color = Ink.dim)
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val t = v.track
                if (scanning) {
                    Say("Reading the track", Type.head)
                    if (charging != null) Panel(Modifier.fillMaxWidth(), marked = true) { Say(charging) }
                    else Say("Every connected car drives slowly for one or two laps. Keep hands and other things off the road.", color = Ink.dim)
                    Key("Stop", Modifier.fillMaxWidth(), start = true) { Hub.stop() }
                    if (s.readings) ReadingStrip(cars, Modifier.fillMaxWidth())
                } else {
                    Say(if (t == null) "Teach the game your track" else v.layout?.name ?: shapeName(t) ?: "Your own layout", Type.head)
                    if (t == null) Say("Clip all pieces together, put your cars on the road facing the same way, then scan.", color = Ink.dim)
                    else {
                        Say("${t.pieces.size} pieces, ${"%.1f".format(t.length)} metres around." + if (v.layout == null) " It is not one of the campaign layouts. Every goal without a set layout still counts." else "", color = Ink.dim)
                        Say(if (t.hasStrip) "${Hub.spec.strip.name} found. It is live from the first race." else "No strip on this track.", color = if (t.hasStrip) Ink.yellow else Ink.dim)
                        if (t.unknownIds.isNotEmpty()) Say("Piece ${t.unknownIds.joinToString()} is new to this game and is driven as a straight.", color = Ink.yellow)
                        if (!t.closes) Say("The scan does not form a closed loop, so the map may be wrong. Scan again.", color = Ink.yellow)
                    }
                    (charging ?: v.message)?.let { Panel(Modifier.fillMaxWidth(), marked = true) { Say(it) } }
                    if (cars.none { it.ready }) Key("Connect a car first", Modifier.fillMaxWidth(), main = true, start = true) { go(Screen.GARAGE) }
                    else Key(if (t == null) "Scan the track" else "Scan again", Modifier.fillMaxWidth(), main = t == null, start = true) { Hub.scan() }
                    Key("Shapes to build", Modifier.fillMaxWidth()) { go(Screen.SHAPES) }
                }
                if (s.practice && !scanning) {
                    Say("Practice layout", Type.head)
                    Hub.spec.layouts.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { l -> Key(l.name, Modifier.weight(1f), main = l.id == s.practiceLayout) { Hub.set(s.copy(practiceLayout = l.id)) } }
                        }
                    }
                }
            }
        }
    }
}

// ---- campaign ----

private val TINT = mapOf("yellow" to Ink.yellow)
fun carWord(id: String) = Hub.spec.suggestedNames[id] ?: id.replace("car_model_", "car model ").replace('_', ' ')

@Composable
fun CampaignPage(v: GameView, cars: List<GarageCar>, p: Progress, back: () -> Unit, go: (Screen) -> Unit, play: (Match) -> Unit) {
    // Opens at the match to play next.
    val next = remember { Campaign.next(Hub.spec, p) }
    var chosen by rememberSaveable { mutableStateOf(next?.rival ?: "rival_1") }
    var tier by rememberSaveable { mutableIntStateOf(next?.tier ?: 1) }
    val list = rememberLazyListState(Hub.spec.rivals.keys.indexOf(chosen).coerceAtLeast(0))
    val r = Hub.spec.rivals.getValue(chosen)
    val mood = Script.of(chosen)
    Page("Campaign", back, mood, 0.12f, actions = { Say("${p.stars.size} stars, ${p.coins} coins", Type.head, color = Ink.yellow) }) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            LazyColumn(Modifier.width(166.dp).fillMaxHeight(), list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(Hub.spec.rivals.values.toList(), key = { it.id }) { x ->
                    val theirs = Hub.spec.matches.filter { it.rival == x.id }
                    val open = theirs.any { Campaign.locked(it, p) == null }
                    val got = Hub.spec.goals.count { it.id in p.stars && Hub.spec.matches[it.match - 1].rival == x.id }
                    val touch = remember { MutableInteractionSource() }
                    Column(Modifier.marked(touch).fillMaxWidth().heightIn(min = 48.dp).plate(if (x.id == chosen) Ink.main else Ink.road.copy(alpha = 0.94f)).startHere(x.id == chosen).clickable(touch, LocalIndication.current) { chosen = x.id; tier = (theirs.filter { Campaign.locked(it, p) == null }.let { o -> o.firstOrNull { t -> t.goals.any { it.id !in p.stars } } ?: o.lastOrNull() })?.tier ?: 1 }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Say(x.name, Type.head, color = if (x.id == chosen) Ink.onMain else if (open) Ink.bone else Ink.dim, lines = 1)
                        Say(if (open) "$got of 9 stars" else "Opens at ${Campaign.stars(theirs.minOf { it.starsNeeded })}", Type.small, color = if (x.id == chosen) Ink.onMain else Ink.dim)
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Panel(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Say(r.name, Type.title, Modifier.weight(1f), color = TINT[r.colour] ?: Ink.bone, lines = 1)
                            p.met[r.id]?.let { Say("You ${it.won}, them ${it.lost}", Type.head, lines = 1) }
                        }
                        Say("\u201C${r.line.trim('"')}\u201D", Type.body)
                        Spacer(Modifier.height(4.dp))
                        // Who they are, until you know more: then the last thing you found out by winning. The rest is on the Story page.
                        val learnt = Hub.spec.matches.filter { it.rival == chosen && it.number in p.boxes }.maxByOrNull { it.tier }
                        if (learnt == null) Say(r.who, Type.small) else Say(r.file[learnt.tier - 1], Type.body, color = Ink.yellow)
                }
                val m = Hub.spec.matches.first { it.rival == chosen && it.tier == tier }
                val why = Campaign.locked(m, p)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pick(Campaign.TIERS.map { it.key to it.value }, tier) { tier = it }
                    val stop = blocker(v, cars)
                    val wide = Modifier.weight(1f)
                    if (why != null) Key("Locked", wide, enabled = false) {}
                    else if (stop != null) Key("${stop.first} first", wide, main = true) { go(stop.second) }
                    else Key("Race", wide, main = true) { play(m) }
                }
                if (why != null) Say(why, Type.body, color = Ink.yellow)
                Panel(Modifier.fillMaxWidth()) {
                    Say("${m.mode.label}, ${if (m.mode.byLaps) "${m.target} laps" else "${m.target} knockouts"}", Type.head)
                    m.goals.forEach { g ->
                        val won = g.id in p.stars
                        Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Say(if (won) "\u2605" else "\u2606", Type.body, Modifier.semantics { contentDescription = if (won) "Star earned" else "Star not earned" }, color = Ink.yellow)
                            Say(Campaign.text(g, Hub.spec, ::carWord), modifier = Modifier.weight(1f))
                            Say("${g.coins} coins", Type.small)
                        }
                        val mine = cars.firstOrNull { it.role == Seat.HUMAN }
                        if (!won && g.weapon != null && mine != null && mine.kit.attack.none { it.kind == g.weapon }) Say("${mine.name} has none fitted. Look in its workshop" + (if (Hub.career.items(mine.model).none { it.kind == g.weapon }) ", or drive another car: this one cannot carry it." else "."), Type.small, color = Ink.yellow)
                    }
                    if (m.number !in p.boxes) Say("First win: a box with a level ${m.prizeBox.substringAfterLast('_')} ${m.prizeBox.substringBeforeLast('_')} for your car", Type.small, color = Ink.yellow)
                }
            }
            Box(Modifier.width(236.dp).fillMaxHeight()) { Halo(mood, Modifier.fillMaxSize()); Avatar(r.id, mood, Modifier.fillMaxSize(), Act.GREET) }
        }
    }
}

// ---- quick race ----

@Composable
fun QuickPage(v: GameView, cars: List<GarageCar>, p: Progress, q: Quick, back: () -> Unit, go: (Screen) -> Unit, play: () -> Unit) {
    fun set(n: Quick) = Hub.choose(n)
    val seated = cars.seated(q)
    // One for each car that is nobody's.
    val free = seated.lineUp(null).filter { it.role == Seat.RIVAL }
    val seats = free.size.coerceAtLeast(1)
    val open = remember(p) { Guests.open(Hub.spec, p) }
    val picked = q.who.takeLast(seats)
    val mode = q.mode
    @Composable fun line(name: String, content: @Composable RowScope.() -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { Say(name, Type.head, Modifier.width(110.dp)); content() }
    val stop = blocker(v, cars)
    // Up here it is always in sight, however many rows there are below.
    Page("Quick race", back, Script.of(picked.firstOrNull().takeIf { !q.alone }), 0.50f, actions = {
        if (stop != null) Key("${stop.first} first", main = true, start = true) { go(stop.second) }
        else Key("Start", Modifier.width(200.dp), main = true, start = true) { set(q.copy(who = if (q.alone) q.who else picked)); play() }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Pick(Mode.entries.map { it to it.label }, mode) { set(q.copy(mode = it)) }
                Say(when (mode) { Mode.RACE -> "First to finish wins. No weapons."; Mode.BATTLE_RACE -> "First to finish wins. Weapons on."; Mode.BATTLE -> "Most knockouts wins. Weapons on."; Mode.DERBY -> "Ram the others until they break. Last one running wins." }, color = Ink.dim, modifier = Modifier.weight(1f))
            }
            line("Drivers") {
                Pick(listOf(false to "One player", true to "Two players"), q.two) { set(q.copy(two = it)) }
                if (q.two) {
                    Pick(listOf(false to "Just us", true to "Rivals too"), q.rivals) { set(q.copy(rivals = it)) }
                    // Equal means every car as it comes out of the box.
                    Pick(listOf(false to "Our upgrades", true to "Equal cars"), q.equal) { set(q.copy(equal = it)) }
                } else Say("Two players: one of you needs a controller.", Type.small, Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    line(if (mode == Mode.DERBY) "Match" else if (mode.byLaps) "Laps" else "Knockouts") {
                        if (mode == Mode.DERBY) Pick(Hub.spec.derby.lasts.mapIndexed { i, (name, _) -> i + 1 to name }, q.lasts) { set(q.copy(lasts = it)) }
                        else if (mode.byLaps) Pick(listOf(3, 5, 10, 15, 25).map { it to "$it" }, q.laps) { set(q.copy(laps = it)) } else Pick(listOf(3, 5, 10).map { it to "$it" }, q.knockouts) { set(q.copy(knockouts = it)) }
                    }
                    if (!q.alone) line("Driving") { Pick(listOf(1 to "Relaxed", 2 to "Sharp", 3 to "Ruthless"), q.tier) { set(q.copy(tier = it)) } }
                }
                // Who drives what, once there is more than one of them.
                val drivers = seated.drivers(picked, p, Hub.spec)
                if (q.two && free.isEmpty()) ScorePanel(Modifier.weight(1f)) { if (q.rivals) Say("Connect a third car for a rival.", Type.small, color = Ink.yellow) }
                else if (free.size == 1 && !q.two || drivers.size > 1) Panel(Modifier.weight(1f)) {
                    if (free.size == 1) Say("One rival car. Set more cars to Rival in the Garage to race up to ${Seats.RACERS - 1} rivals at once.", Type.small)
                    else free.forEach { c -> Hub.spec.rivals[drivers[c.id]]?.let { r ->
                        Say("${r.name} ${if (r.id in picked) "drives" else "comes along in"} ${c.name}.${if (q.two) "" else p.met[r.id]?.let { " You ${it.won}, them ${it.lost}" } ?: " Not raced yet"}", Type.small, lines = 1)
                    } }
                }
            }
            if (!q.alone) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Say("Against", Type.head, Modifier.width(110.dp))
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // They bring their mouth, not their campaign loadout.
                    open.forEach { r ->
                        val touch = remember { MutableInteractionSource() }
                        val on = r.id in picked
                        Box(Modifier.squashy(touch).marked(touch).size(60.dp).plate(if (on) Ink.main else Ink.road, line = 2.dp).toggleable(on, touch, LocalIndication.current, role = Role.Checkbox) { set(q.copy(who = Guests.tap(picked, r.id, seats))) }.padding(5.dp)) {
                            Avatar(r.id, Script.of(r.id), Modifier.fillMaxSize(), bust = true)
                        }
                    }
                }
                val r = Hub.spec.rivals[picked.firstOrNull()]
                if (seats == 1 || r == null) Column(Modifier.width(230.dp)) {
                    Say(r?.name ?: "Nobody in particular", Type.head, lines = 1)
                    Say(if (r == null) "Tap ${if (seats == 1) "a face" else "up to $seats faces"} for some company." else if (q.two) "Comes along for the race." else record(r.name, p.met[r.id]), Type.small, lines = 2)
                }
            }
        }
    }
}

/** How often each of the two has won so far. */
@Composable
fun ScorePanel(modifier: Modifier = Modifier, more: @Composable () -> Unit = {}) {
    val s by Hub.score.collectAsState()
    Panel(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Say("Player 1", Type.head); Say("${s.one} : ${s.two}", Type.figure, color = Ink.yellow, lines = 1); Say("Player 2", Type.head, Modifier.weight(1f), lines = 1)
            if (s.one + s.two > 0) Key("Reset") { Hub.forgetScore() }
        }
        more()
    }
}

package com.trackrivals.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.trackrivals.debug.Trace
import com.trackrivals.game.Hub
import com.trackrivals.game.Phase

enum class Screen { HOME, GARAGE, TRACK, SHAPES, CAMPAIGN, QUICK, GRID, DEBUG, WORKSHOP, STORY, SOUND, THEME }

@Composable
fun TrackRivals(findCars: () -> Unit) {
    val v by Hub.view.collectAsState()
    val cars by Hub.garage.collectAsState()
    val progress by Hub.progress.collectAsState()
    val settings by Hub.settings.collectAsState()
    // Before anything is drawn, so nothing shows in the colours of the theme before.
    Themes.of(settings.theme).let { if (it !== Themes.now) Themes.now = it }
    val searching by Hub.searching.collectAsState()
    val notice by Hub.notice.collectAsState()
    val missing by Hub.missing.collectAsState()
    val absent by Hub.absent.collectAsState()
    val award by Hub.award.collectAsState()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var from by rememberSaveable { mutableStateOf(Screen.HOME) }
    var matchNo by rememberSaveable { mutableIntStateOf(0) }           // 0 is a quick race
    val quick by Hub.quick.collectAsState()
    var reading by rememberSaveable { mutableStateOf<String?>(null) }      // a part of the story opened again
    val match = Hub.spec.matches.firstOrNull { it.number == matchNo }
    val who = if (match != null) match.rival else if (quick.alone) null else quick.who.firstOrNull()
    val home = { screen = Screen.HOME }
    var last by rememberSaveable { mutableStateOf(Screen.CAMPAIGN) }     // the door you took from the home screen
    var soundFrom by rememberSaveable { mutableStateOf(Screen.HOME) }    // the sound page opens from two places
    val go = { s: Screen -> if (screen == Screen.HOME) last = s; if (s == Screen.SOUND) soundFrom = screen; screen = s }
    fun start() {
        // Looked up again here: a choice made in this same tap is not in [match] yet.
        val m = Hub.spec.matches.firstOrNull { it.number == matchNo }
        if (m != null) Hub.startMatch(m) else Hub.startQuick()
    }
    // Practice cars need no lining up, but a campaign rival still has something to say first, and two people have to see who drives what.
    fun lineUp(back: Screen) { from = back; if (settings.practice && matchNo == 0 && !Hub.quick.value.two) start() else { Hub.prepare(); screen = Screen.GRID } }
    var bench by rememberSaveable { mutableStateOf("") }                 // the car on the workshop bench

    LaunchedEffect(screen) { Trace.i("TR/UI", "event=screen name=$screen") }
    val racing = v.phase == Phase.COUNTDOWN || v.phase == Phase.RUNNING
    BackHandler(racing || v.phase == Phase.FINISHED || screen != Screen.HOME) {
        when {
            racing -> Hub.stop()
            v.phase == Phase.FINISHED -> Hub.dismiss()
            v.phase == Phase.SCANNING -> { Hub.stop(); screen = Screen.HOME }
            screen == Screen.GRID -> screen = from
            screen == Screen.SHAPES -> screen = Screen.TRACK
            screen == Screen.SOUND -> screen = soundFrom
            screen == Screen.DEBUG || screen == Screen.WORKSHOP -> screen = Screen.GARAGE
            else -> screen = Screen.HOME
        }
    }
    val due = remember(progress) { Hub.spec.story.due(Hub.spec, progress) }
    LaunchedEffect(racing) { if (racing && screen == Screen.GRID) screen = from }

    CompositionLocalProvider(LocalEffects provides rememberEffects(settings.effects)) { Box(Modifier.fillMaxSize()) { androidx.compose.runtime.key(Themes.now.id) { when {
        racing -> RacePage(v, cars, match, who) { Hub.stop() }
        v.phase == Phase.FINISHED -> Results(v, match, who, progress, award, progress.stars.size == Hub.spec.goals.size, again = { Hub.dismiss(); lineUp(from) }, done = { Hub.dismiss() })
        screen == Screen.HOME -> Home(v, cars, progress, settings, last, go)
        screen == Screen.GARAGE -> Garage(cars, settings, searching, notice, missing, absent, findCars, go, home) { bench = it.id; screen = Screen.WORKSHOP }
        screen == Screen.WORKSHOP -> cars.firstOrNull { it.id == bench }.let { c -> if (c == null) LaunchedEffect(Unit) { screen = Screen.GARAGE } else Workshop(c.model, c.name, progress) { screen = Screen.GARAGE } }
        screen == Screen.THEME -> ThemePage(settings, home)
        screen == Screen.SOUND -> SoundPage(settings) { screen = soundFrom }
        screen == Screen.DEBUG -> DebugPage(cars, settings) { screen = Screen.GARAGE }
        screen == Screen.TRACK -> TrackPage(v, cars, settings, home, go)
        screen == Screen.SHAPES -> ShapesPage(settings) { screen = Screen.TRACK }
        reading != null -> Hub.spec.story.of(reading!!)?.let { Comic(it) { Hub.told(it.id); reading = null } }
        // What has happened since is told before anything else, one part after the other.
        screen == Screen.CAMPAIGN && due != null -> androidx.compose.runtime.key(due.id) { Comic(due) { Hub.told(due.id) } }
        screen == Screen.STORY -> StoryPage(progress, home) { reading = it.id }
        screen == Screen.CAMPAIGN -> CampaignPage(v, cars, progress, home, go) { matchNo = it.number; lineUp(Screen.CAMPAIGN) }
        screen == Screen.QUICK -> QuickPage(v, cars, progress, quick, home, go) { matchNo = 0; lineUp(Screen.QUICK) }
        screen == Screen.GRID && match == null && quick.two -> GridForTwo(cars, quick, progress, { screen = from }, ::start)
        screen == Screen.GRID -> Grid(cars, match, if (match != null) listOf(match.rival) else quick.who, progress, { screen = from }, ::start)
    } }
        // The results page has room for this itself.
        if (v.homing && v.phase == Phase.IDLE) GoingHome(Modifier.align(Alignment.BottomCenter))
    } }
}

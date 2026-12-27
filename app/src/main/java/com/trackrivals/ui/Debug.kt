package com.trackrivals.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackrivals.BuildConfig
import com.trackrivals.debug.Health
import com.trackrivals.debug.Reading
import com.trackrivals.debug.Trace
import com.trackrivals.game.GarageCar
import com.trackrivals.game.Hub
import com.trackrivals.game.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun volts(mv: Int?) = mv?.let { Health.volts(it) } ?: "?"
private fun nameOf(cars: List<GarageCar>, id: String) = cars.firstOrNull { it.id == id }?.name ?: id
private fun span(ms: Long) = if (ms < 60_000) "${ms / 1000} s" else "${ms / 60_000} min ${ms / 1000 % 60} s"

/** For track tests: every reading of every car, what happened so far, and the file to send. */
@Composable
fun DebugPage(cars: List<GarageCar>, s: Settings, back: () -> Unit) {
    val d by Hub.debug.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var packing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Page("Test log", back, Script.garage, 0.62f, actions = {
        MarkKey()
        Key(if (packing) "Packing" else "Share", main = true, enabled = !packing, start = true) {
            packing = true
            scope.launch {
                val send = withContext(Dispatchers.IO) { Trace.pack(context) }
                packing = false
                failed = send == null || runCatching { context.startActivity(send) }.isFailure
            }
        }
    }) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (failed) Panel(Modifier.fillMaxWidth(), marked = true) { Say("The log could not be shared.") }
                if (!d.saving) Panel(Modifier.fillMaxWidth(), marked = true) { Say("The log is not being saved. The phone's storage may be full.") }
                if (d.cars.isEmpty()) Panel(Modifier.fillMaxWidth()) { Say("No cars yet. Connect them in the garage."); Say("Everything that happens is already being recorded.", Type.small) }
                d.cars.forEach { CarReadings(nameOf(cars, it.id), it) }
                ControllerPanel()
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) { Say("Readings while driving", Type.head); Say("Shows voltage, signal and speed under the track.", Type.small) }
                        Pick(listOf(true to "On", false to "Off"), s.readings) { Hub.set(s.copy(readings = it)) }
                    }
                }
                Say("Version ${BuildConfig.VERSION_NAME}. The log stays on this phone until you share it.", Type.small)
            }
            Panel(Modifier.weight(1.15f).fillMaxHeight()) {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(d.lines.asReversed()) { Say(it, Type.small.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp), Modifier.padding(vertical = 1.dp), color = if (" MARK " in it) Ink.yellow else if ("dropout" in it || "CRASH" in it || " ERROR " in it || " WARNING " in it) Ink.red else Ink.bone) }
                }
            }
        }
    }
}

@Composable
private fun CarReadings(name: String, r: Reading) = Panel(Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Say(name, Type.head, Modifier.weight(1f), lines = 1)
        Say(if (r.up) "Connected ${span(r.upMs)}" else "Not connected", Type.small, color = if (r.up) Ink.green else Ink.red)
    }
    if (r.onCharger) Say("On the charger. The car only measures its voltage off it.", Type.small)
    else Say("Battery ${volts(r.mv)}, highest ${volts(r.highestMv)}, lowest ${volts(r.lowestMv)}" + if (r.saysLow) ". The car says it is low" else "", Type.small, color = if (r.saysLow) Ink.red else Type.small.color)
    Say("Signal ${r.rssi?.let { "$it dBm" } ?: "?"}, last heard ${r.quietMs?.let { "$it ms ago" } ?: "?"}", Type.small)
    Say("Speed ${r.asked} asked, ${r.measured ?: "?"} measured, piece ${r.piece ?: "?"}", Type.small)
    Say("${r.messages} messages, ${r.damaged} damaged, dropped out ${r.drops} times", Type.small)
    if (r.lastDrop != null) Say("Last dropout, best guess. ${r.lastDrop}.", Type.small, color = Ink.yellow)
}

/** Puts a line in the log at the moment something odd happens. */
@Composable
fun MarkKey(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Key("Log it", modifier) { buzz(context, 40, 160); Hub.mark() }
}

/** The short form, for the race and scan screens. */
@Composable
fun ReadingStrip(cars: List<GarageCar>, modifier: Modifier = Modifier) {
    val d by Hub.debug.collectAsState()
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            d.cars.forEach { r ->
                Say(
                    if (r.up) "${nameOf(cars, r.id)}  ${volts(r.mv)} (low ${volts(r.lowestMv)})  ${r.rssi ?: "?"} dBm  ${r.measured ?: 0}/${r.asked} mm/s  piece ${r.piece ?: "?"}"
                    else "${nameOf(cars, r.id)}  not connected. ${r.lastDrop ?: ""}",
                    Type.small.copy(fontSize = 12.sp, lineHeight = 15.sp), color = if (r.up) Ink.dim else Ink.red, lines = 1,
                )
            }
        }
        MarkKey()
    }
}

package com.trackrivals.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackrivals.game.CarView
import com.trackrivals.game.GarageCar
import com.trackrivals.game.Hub
import com.trackrivals.game.ItemView
import com.trackrivals.game.Progress
import com.trackrivals.game.Quick
import com.trackrivals.game.Role
import com.trackrivals.game.drivers
import com.trackrivals.game.forFriend
import com.trackrivals.game.lineUp
import com.trackrivals.game.onCharger
import com.trackrivals.game.seated
import com.trackrivals.pad.PadView
import com.trackrivals.pad.Pads
import kotlinx.coroutines.delay

/** What is only there when two people play on one phone. */

internal val Role.number get() = if (this == Role.FRIEND) 2 else 1
/** The colour of a person: the same on the line-up, around the car on the track and in the results. */
internal val Role.tint get() = if (this == Role.FRIEND) Ink.yellow else Ink.bone

@Composable
internal fun Badge(role: Role, size: Dp = 24.dp) = Box(Modifier.size(size).plate(role.tint, line = 2.dp), contentAlignment = Alignment.Center) { Say("${role.number}", Type.head, color = Ink.asphalt, lines = 1) }

/** What this person steers with, or null if they have nothing. The touchscreen always belongs to the first. */
internal fun PadView.held(role: Role): String? {
    val pads = hands.filter { it.player == role.number - 1 }.joinToString { it.name }
    return if (role == Role.HUMAN) if (pads == "") "Touchscreen" else "$pads or touchscreen" else pads.ifEmpty { null }
}

/** The cars are on their way to the starting line. */
@Composable
fun GoingHome(modifier: Modifier = Modifier) = Row(modifier.padding(12.dp).plate(Ink.road).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Say("The cars are driving back to the starting line.")
    Key("Stop them") { Hub.stopHoming() }
}

/** Before a race between two people: who drives which car, and with what. */
@Composable
fun GridForTwo(cars: List<GarageCar>, q: Quick, p: Progress, back: () -> Unit, start: () -> Unit) {
    val pads by Pads.view.collectAsState()
    LaunchedEffect(pads.hands) { Pads.tidy() }
    val seated = cars.seated(q)
    val on = seated.lineUp(null).sortedBy { it.role }
    val friend = on.firstOrNull { it.role == Role.FRIEND }
    val rivals = seated.drivers(q.who, p, Hub.spec)
    val choice = cars.forFriend()
    val charging = seated.onCharger()
    val ready = friend != null && pads.held(Role.FRIEND) != null
    // Whoever presses a button sees their own car light up.
    var lit by remember { mutableStateOf<Int?>(null) }
    val before = remember { pads.presses }
    LaunchedEffect(pads.presses) { if (pads.presses != before) { lit = pads.pressedBy + 1; delay(700); lit = null } }
    Page("Two players", back, Script.of(null), 0.15f, actions = {
        if (pads.hands.size > 1) Key("Swap controllers") { Pads.swap() }
        Key(if (charging == null) "Start" else "Start anyway", main = ready && charging == null, enabled = ready, start = ready, onClick = start)
    }) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            on.forEach { c ->
                val mine = c.role.person
                Column(Modifier.weight(if (mine) 1.25f else 0.8f).then(if (mine && lit == c.role.number) Modifier.plate(Ink.main) else Modifier).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    HeroCar(c.model.id, "front", Script.of(rivals[c.id]), c.name, Modifier.weight(1f).fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (mine) Badge(c.role)
                        Say(c.name, Type.head, lines = 1)
                    }
                    if (mine) Say(pads.held(c.role) ?: "No controller yet", Type.body.copy(textAlign = TextAlign.Center), color = if (pads.held(c.role) == null) Ink.yellow else Ink.bone, lines = 2)
                    else Say(Hub.spec.rivals[rivals[c.id]]?.name ?: "Rival", Type.small.copy(color = Ink.bone), lines = 1)
                    // The same height for everybody, so that the cars stand on one line.
                    Row(Modifier.height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Cell(c.battery)
                        c.battery.number?.let { Say(it, Type.head, color = if (c.battery.low) Ink.red else Ink.bone, lines = 1) }
                        if (c.role == Role.FRIEND && choice.size > 1) Key("Other car") { Hub.choose(q.copy(friend = choice[(choice.indexOfFirst { it.id == c.id } + 1) % choice.size].id)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            friend == null -> Panel(Modifier.fillMaxWidth(), marked = true) { Say("Player 2 needs a car. Connect a second one in the Garage.", Type.head) }
            !ready -> Panel(Modifier.fillMaxWidth(), marked = true) { Say("Player 2 needs a controller. Connect one in the Garage, under Controller. Player 1 drives on the touchscreen.", Type.head) }
            charging != null -> Panel(Modifier.fillMaxWidth(), marked = true) { Say(charging, Type.head) }
            else -> Say((if (cars.all { it.simulated }) "Practice cars line themselves up." else "Put the cars just behind the start line, side by side, facing along the arrow on your track map.") + " Press L or R on a controller to see which car it drives.", Type.body, Modifier.fillMaxWidth())
        }
    }
}

/** The second person's half of the race page: how their car is doing, how fast it goes and what is ready to fire. */
@Composable
internal fun FriendCard(c: CarView, cars: List<GarageCar>, speed: Float, score: String, keys: Boolean, modifier: Modifier = Modifier) = Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NameAndBattery(c.name, c.id, cars, Modifier.weight(1f, fill = false))
        Say(score, Type.head, color = if (c.place == 1) Ink.yellow else Ink.bone, lines = 1)
        Badge(Role.FRIEND)
    }
    Bar(c.energy, if (c.energy < 0.3f) Ink.red else Ink.green, Modifier.fillMaxWidth(), 12.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Say("Speed", Type.small); Bar(speed, Ink.main, Modifier.weight(1f), 6.dp) }
    if (keys) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { c.items.forEach { Small(it) } }
}

/** A weapon or gadget that is fired with the controller: only shows whether it is ready. */
@Composable
private fun Small(v: ItemView) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Canvas(Modifier.size(20.dp)) {
        val w = 3.dp.toPx()
        drawCircle(if (v.ready || v.held) (if (v.item.attack) Ink.main else Ink.plate) else Ink.road)
        drawCircle(ringOf(v), size.minDimension / 2 - w / 2, style = Stroke(w))
        ringPart(v, w)
    }
    Say(if (v.overheated) "Too hot" else v.name, Type.small, color = if (v.ready || v.held) Ink.bone else Ink.dim, lines = 1)
}

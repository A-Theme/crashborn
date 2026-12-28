package com.trackrivals.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.trackrivals.pad.Pads

/** Which controllers are connected, what their buttons do, and the way to the phone's own pairing page. */
@Composable
fun ControllerPanel() {
    val pads by Pads.view.collectAsState()
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    val none = pads.names.isEmpty()
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) {
                Say("Controller", Type.head)
                Say(if (none) "Not connected" else "Connected: ${pads.short.joinToString()}", Type.small, color = if (none) Ink.dim else Ink.green)
                val lone = pads.missing
                if (lone != null) Say("The $lone Joy-Con is missing. You need both for all the buttons.", Type.small, color = Ink.yellow)
            }
            // Only Android itself can pair a controller, so this opens its Bluetooth page.
            Key(if (none || pads.missing != null) "Connect" else "Bluetooth") {
                failed = runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }.isFailure
            }
        }
        if (failed) Say("Open Bluetooth in the phone's settings yourself.", Type.small, color = Ink.yellow)
        if (none || pads.missing != null) Say("Connect opens the phone's Bluetooth page. Hold the small round button until the controller's lights run: it is on the top edge of a Pro Controller, and on the rail of each Joy-Con. Then pick it from the list and come back.", Type.small)
        Say("In a race: stick up and down: speed. L and R, or stick left and right: lanes. ZR, A and B: weapons 1, 2 and 3. ZL, X and Y: gadgets 1, 2 and 3. With only one, all three buttons use it. Minus: Log it.", Type.small)
        Say("In the menus: arrows or left stick to move, A to select, B to go back.", Type.small)
        if (!none) Say(if (pads.last == null) "Press L or R to try it." else "Last button: ${pads.last}", Type.small, color = Ink.yellow)
    }
}

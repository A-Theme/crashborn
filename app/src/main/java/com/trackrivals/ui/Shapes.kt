package com.trackrivals.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.trackrivals.game.Blueprint
import com.trackrivals.game.Hub
import com.trackrivals.game.Settings
import com.trackrivals.game.Track
import com.trackrivals.link.SimCar

private enum class Sort(val label: String, val has: (Blueprint) -> Boolean) {
    BRIDGES("Bridges", { !it.campaign && it.raised.isNotEmpty() }),
    FLAT("Flat", { !it.campaign && it.raised.isEmpty() }),
    CAMPAIGN("Campaign", { it.campaign }),
}

fun shapeName(t: Track) = Hub.spec.shapes.firstOrNull { Track.sameShape(t.shape, it.shape) }?.name

fun Blueprint.track() = SimCar.trackFor(shape, strip = true, strip)

/** Which pieces of [track] a list of letters means: the start piece has one letter but answers as two pieces. */
fun Blueprint.pieces(letters: Set<Int>) = letters.flatMap { if (it == 0) listOf(0, 1) else listOf(it + 1) }.toSet()

/** Track shapes to build from the parts in both boxes, with where the risers and rails go. */
@Composable
fun ShapesPage(s: Settings, back: () -> Unit) {
    var sort by rememberSaveable { mutableStateOf(Sort.BRIDGES) }
    var chosen by rememberSaveable { mutableStateOf("") }
    val list = Hub.spec.shapes.filter(sort.has)
    val one = list.firstOrNull { it.id == chosen } ?: list.first()
    Page("Shapes", back, Script.track, 0.62f, actions = { Pick(Sort.entries.map { it to it.label }, sort) { sort = it } }) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LazyVerticalGrid(GridCells.Fixed(2), Modifier.width(252.dp).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.id }) { Card(it, it.id == one.id) { chosen = it.id } }
            }
            Box(Modifier.weight(1.35f).fillMaxHeight().background(Ink.asphalt.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
                val t = remember(one.id) { one.track() }
                TrackMap(t, Modifier.fillMaxSize().padding(14.dp).still(), plan = Plan(one.pieces(one.raised), one.pieces(one.rails), parts = true))
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Say(one.name, Type.head)
                Say("${one.curves} curves, ${one.straights} straights" + if (one.risers > 0) ", ${one.risers} risers" else "")
                Say((if (one.bothBoxes) "Both boxes" else "One box") + ", ${"%.1f".format(one.long)} by ${"%.1f".format(one.wide)} metres on the floor", color = Ink.dim)
                if (s.practice) Key(if (one.id == s.practiceLayout) "On in practice" else "Drive it in practice", Modifier.fillMaxWidth(), main = one.id != s.practiceLayout) { Hub.set(s.copy(practiceLayout = one.id)); back() }
                else Key("Built it? Scan it", Modifier.fillMaxWidth(), main = true, onClick = back)
                if (one.risers > 0) Say("Yellow: a riser under each end of the bridge.", color = Ink.yellow)
                if (one.rails.isNotEmpty()) Say("White edges: put rails here first.")
                Say("The start piece and ${Hub.spec.strip.name} count as straights. Use one start piece only.", color = Ink.dim)
            }
        }
    }
}

/** Drawn once and kept as a picture, so a page full of maps costs nothing while the scenery behind it moves. */
private fun Modifier.still() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }

@Composable
private fun Card(shape: Blueprint, on: Boolean, pick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val t = remember(shape.id) { shape.track() }
    Column(
        Modifier.marked(touch).fillMaxWidth().plate(Ink.asphalt).then(if (on) Modifier.border(4.dp, Ink.main, edge) else Modifier).startHere(on).clickable(touch, LocalIndication.current, role = Role.Button, onClick = pick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TrackMap(t, Modifier.fillMaxWidth().height(74.dp).still(), plan = Plan(shape.pieces(shape.raised), emptySet(), parts = false))
        Say(shape.name, Type.small, lines = 1)
    }
}

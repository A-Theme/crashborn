package com.trackrivals.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.trackrivals.game.CarModel
import com.trackrivals.game.Hub
import com.trackrivals.game.Progress

/** One thing on the shelf, whether item or upgrade. */
private class Ware(val id: String, val name: String, val level: Int, val text: String, val facts: String, val cost: Int?, val places: Int)

/** Where coins go: weapons, gadgets and upgrades for one kind of car, and what is fitted to it. */
@Composable
fun Workshop(m: CarModel, name: String, p: Progress, back: () -> Unit) {
    var shelf by rememberSaveable { mutableIntStateOf(0) }
    val c = Hub.career
    val spec = Hub.spec
    val f = p.car(m.id)
    val kit = c.kit(m, f)
    val fitted = c.fitted(m, f)
    Page("Workshop", back, Script.garage, 0.25f, actions = { Say("${p.coins} coins", Type.head, color = Ink.yellow) }) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.width(236.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CarPicture(m.id, "side", Modifier.fillMaxWidth(0.72f).aspectRatio(2.1f), name)
                Say(name, Type.title, lines = 1)
                val level = c.level(f)
                val next = spec.xpForLevel.getOrNull(level)
                val from = if (level == 0) 0 else spec.xpForLevel[level - 1]
                Say("Car level $level" + if (next != null) ", ${next - f.xp} points to level ${level + 1}" else ", the highest", Type.small)
                if (next != null) Bar((f.xp - from) / (next - from).toFloat(), Ink.yellow, Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Fitted("Weapons", kit.attack.map { spec.itemName(it) }, kit.stats.weaponSlots(m))
                Fitted("Gadgets", kit.support.map { spec.itemName(it) }, kit.stats.gadgetSlots(m))
                Fitted("Upgrades", fitted.map { spec.upgradeName(it) }, c.room(f), fitted.sumOf { it.slots })
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Pick(listOf(0 to "Weapons", 1 to "Gadgets", 2 to "Upgrades"), shelf, start = true) { shelf = it }
                val wares = if (shelf == 2) c.upgrades(m).map { Ware(it.id, spec.upgradeName(it), it.level, spec.upgradeText(it), "", it.cost, it.slots) }.sortedWith(compareBy({ it.name }, { it.level }))
                else c.items(m).filter { it.attack == (shelf == 0) }.filter { !it.starter || c.owns(m, f, it.id) }.map { Ware(it.id, spec.itemName(it), it.level, spec.itemBlurb(it), spec.itemFacts(it), it.cost, 0) }.sortedWith(compareBy({ it.name }, { it.level }))
                val on = (kit.items.map { it.id } + fitted.map { it.id }).toSet()
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (shelf == 2) item { Say("Each car level gives one more place for upgrades. You can swap them at any time.", Type.small) }
                    items(wares, key = { it.id }) { w -> Shelf(m, p, w, w.id in on, last = shelf < 2 && (if (shelf == 0) kit.attack else kit.support).size == 1) }
                }
            }
        }
    }
}

@Composable
private fun Fitted(what: String, names: List<String>, room: Int, used: Int = names.size) = Column {
    Say("$what, $used of $room", Type.head)
    Say(if (names.isEmpty()) "None yet" else names.joinToString(), Type.small)
}

@Composable
private fun Shelf(m: CarModel, p: Progress, w: Ware, on: Boolean, last: Boolean) {
    val c = Hub.career
    val f = p.car(m.id)
    Panel(Modifier.fillMaxWidth(), marked = on) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Say(w.name + (if (w.level > 1) ", level ${w.level}" else "") + (if (on) ", fitted" else ""), Type.head)
                Say(w.text + if (w.places > 1) ". Takes ${w.places} places." else "", Type.small)
                if (w.facts.isNotEmpty()) Say(w.facts, Type.small)
            }
            if (c.owns(m, f, w.id)) {
                val no = c.noFit(m, f, w.id)
                if (on) { if (last) Say("In use", Type.small, color = Ink.green) else Key("Take off") { Hub.remove(m, w.id) } }
                else if (no != null) Say(no, Type.small, color = Ink.yellow)
                else Key("Fit", main = true) { Hub.fit(m, w.id) }
            } else {
                val no = c.noSale(m, p, w.id)
                Column(horizontalAlignment = Alignment.End) {
                    // It stays in place when it cannot be bought, so the shelf reads the same and a controller can still pass over it.
                    Key("${w.cost} coins", main = no == null, dull = no != null) { if (no == null) Hub.buy(m, w.id) }
                    if (no != null) Say(no, Type.small, color = Ink.yellow)
                }
            }
        }
    }
}

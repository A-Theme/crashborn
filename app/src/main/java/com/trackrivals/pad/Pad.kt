package com.trackrivals.pad

import android.view.KeyEvent
import kotlin.math.abs

/** What a controller can do in a race. */
interface PadTarget {
    fun lane(dir: Int)
    /** @param n which weapon, counted from 0 */
    fun weapon(n: Int, down: Boolean)
    fun gadget(n: Int, down: Boolean)
    fun mark()
}

/**
 * Turns the buttons and sticks of one or more controllers into driving. Made for a pair of Joy-Cons, which Android sees as
 * two separate controllers, but any controller works. A stick pushed up or down moves the speed slider, and the slider
 * stays where it is when the stick is let go, just like on the screen.
 */
class Pad(private val to: PadTarget) {
    private class Stick { var push = 0f; var flicked = false }
    private val sticks = HashMap<Pair<Int, Int>, Stick>()
    private val held = HashSet<Pair<Int, Int>>()

    /** How hard the sticks and arrow buttons push the speed slider, from -1 to 1. */
    val push: Float get() = (sticks.values.sumOf { it.push.toDouble() }.toFloat() + (if (held.any { it.second == UP }) 1f else 0f) - (if (held.any { it.second == DOWN }) 1f else 0f)).coerceIn(-1f, 1f)

    /** @return false if this button does nothing in a race */
    fun key(device: Int, code: Int, down: Boolean): Boolean {
        val b = Button.of(code) ?: return false
        val k = device to code
        if (down) { if (!held.add(k)) return true } else if (!held.remove(k)) return true
        when (b) {
            Button.LANE_LEFT -> if (down) to.lane(-1)
            Button.LANE_RIGHT -> if (down) to.lane(1)
            Button.WEAPON, Button.WEAPON_2, Button.WEAPON_3 -> if (down || held.none { Button.of(it.second) == b }) to.weapon(b.ordinal - Button.WEAPON.ordinal, down)
            Button.GADGET, Button.GADGET_2, Button.GADGET_3 -> if (down || held.none { Button.of(it.second) == b }) to.gadget(b.ordinal - Button.GADGET.ordinal, down)
            Button.MARK -> if (down) to.mark()
            Button.FASTER, Button.SLOWER, Button.NOTHING -> Unit
        }
        return true
    }

    /** @param n which stick of this controller. Right and down are positive, as Android reports them. */
    fun stick(device: Int, n: Int, x: Float, y: Float) {
        val s = sticks.getOrPut(device to n) { Stick() }
        // A wide dead zone, because Joy-Con sticks wear and drift.
        s.push = if (abs(y) > DEAD && abs(y) >= abs(x)) -(abs(y) - DEAD) / (1 - DEAD) * (if (y > 0) 1 else -1) else 0f
        if (!s.flicked && abs(x) > FLICK && abs(x) > abs(y)) { s.flicked = true; to.lane(if (x > 0) 1 else -1) }
        else if (abs(x) < REARM) s.flicked = false
    }

    /** Lets go of everything one controller holds, because it went away, or of everything. */
    fun letGo(device: Int? = null) {
        held.filter { device == null || it.first == device }.forEach { key(it.first, it.second, false) }
        sticks.keys.removeAll { device == null || it.first == device }
    }

    companion object {
        const val DEAD = 0.30f
        const val FLICK = 0.70f
        const val REARM = 0.40f
        private const val UP = KeyEvent.KEYCODE_DPAD_UP
        private const val DOWN = KeyEvent.KEYCODE_DPAD_DOWN
        /** Seconds for the slider to go all the way with the stick fully pushed. */
        const val FULL_SWEEP_S = 0.8f
    }
}

/** Several buttons can hold the same weapon. It is let go when the last of them is. */
class Grip(private val act: (slot: Int, down: Boolean) -> Unit) {
    private val on = HashMap<Int, MutableSet<String>>()
    fun use(slot: Int, button: String, down: Boolean) {
        val by = on.getOrPut(slot) { HashSet() }
        if (down) { by.add(button); act(slot, true) } else if (by.remove(button) && by.isEmpty()) act(slot, false)
    }
}

/** Someone still hammering the weapon button when the race ends must not skip the results. Presses count again once the thumb has rested. */
class Rest {
    private var until = 0L
    fun raceOver(now: Long) { until = now + 900 }
    fun ready(now: Long): Boolean { if (now >= until) return true; until = maxOf(until, now + 700); return false }
}

/** What the app still has to do with a press: nothing, press what is marked, go back, or let Android have it. */
enum class Press { USED, SELECT, BACK, PASS }

/** Android's button names, and where they are on a pair of Joy-Cons. */
enum class Button(val label: String, vararg val codes: Int) {
    LANE_LEFT("one lane left", KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_DPAD_LEFT),              // L, or the left arrow button
    LANE_RIGHT("one lane right", KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_DPAD_RIGHT),           // R, or the right arrow button
    // A car with fewer weapons or gadgets uses the first one for the buttons that are left over.
    WEAPON("weapon", KeyEvent.KEYCODE_BUTTON_R2),                                                         // ZR
    WEAPON_2("weapon 2", KeyEvent.KEYCODE_BUTTON_B),                                                      // printed A
    WEAPON_3("weapon 3", KeyEvent.KEYCODE_BUTTON_A),                                                      // printed B
    GADGET("gadget", KeyEvent.KEYCODE_BUTTON_L2),                                                         // ZL
    GADGET_2("gadget 2", KeyEvent.KEYCODE_BUTTON_Y),                                                      // printed X
    GADGET_3("gadget 3", KeyEvent.KEYCODE_BUTTON_X),                                                      // printed Y
    FASTER("faster", KeyEvent.KEYCODE_DPAD_UP),
    SLOWER("slower", KeyEvent.KEYCODE_DPAD_DOWN),
    MARK("mark the test log", KeyEvent.KEYCODE_BUTTON_SELECT),                                            // minus
    /** Swallowed, so that a slip of the thumb cannot stop a race. */
    NOTHING("nothing", KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_MODE, KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR, KeyEvent.KEYCODE_BUTTON_C, KeyEvent.KEYCODE_BUTTON_Z);

    companion object {
        private val all = entries.flatMap { b -> b.codes.map { it to b } }.toMap()
        fun of(code: Int) = all[code]

        /** In the menus the button marked A selects and the one marked B goes back. Moving is left to Android, which repeats it while held. */
        fun menu(code: Int, nintendo: Boolean) = when (code) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> Press.PASS
            KeyEvent.KEYCODE_BUTTON_A -> if (nintendo) Press.BACK else Press.SELECT
            KeyEvent.KEYCODE_BUTTON_B -> if (nintendo) Press.SELECT else Press.BACK
            else -> Press.USED
        }

        /** What is printed on the button. Android swaps A with B and X with Y on Nintendo's controllers, to go by their place. */
        fun name(code: Int, nintendo: Boolean) = (if (nintendo) NINTENDO[code] else null) ?: when (code) {
            KeyEvent.KEYCODE_BUTTON_A -> "A"; KeyEvent.KEYCODE_BUTTON_B -> "B"; KeyEvent.KEYCODE_BUTTON_X -> "X"; KeyEvent.KEYCODE_BUTTON_Y -> "Y"
            KeyEvent.KEYCODE_BUTTON_L1 -> "L1"; KeyEvent.KEYCODE_BUTTON_R1 -> "R1"; KeyEvent.KEYCODE_BUTTON_L2 -> "L2"; KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
            KeyEvent.KEYCODE_DPAD_UP -> "Up"; KeyEvent.KEYCODE_DPAD_DOWN -> "Down"; KeyEvent.KEYCODE_DPAD_LEFT -> "Left"; KeyEvent.KEYCODE_DPAD_RIGHT -> "Right"
            KeyEvent.KEYCODE_BUTTON_THUMBL -> "Left stick"; KeyEvent.KEYCODE_BUTTON_THUMBR -> "Right stick"
            KeyEvent.KEYCODE_BUTTON_SELECT -> "Select"; KeyEvent.KEYCODE_BUTTON_START -> "Start"
            else -> "Button $code"
        }
        private val NINTENDO = mapOf(
            KeyEvent.KEYCODE_BUTTON_A to "B", KeyEvent.KEYCODE_BUTTON_B to "A", KeyEvent.KEYCODE_BUTTON_X to "Y", KeyEvent.KEYCODE_BUTTON_Y to "X",
            KeyEvent.KEYCODE_BUTTON_L1 to "L", KeyEvent.KEYCODE_BUTTON_R1 to "R", KeyEvent.KEYCODE_BUTTON_L2 to "ZL", KeyEvent.KEYCODE_BUTTON_R2 to "ZR",
            KeyEvent.KEYCODE_BUTTON_SELECT to "Minus", KeyEvent.KEYCODE_BUTTON_START to "Plus", KeyEvent.KEYCODE_BUTTON_MODE to "Capture",
        )
    }
}

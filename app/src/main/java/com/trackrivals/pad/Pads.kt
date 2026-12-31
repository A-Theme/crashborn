package com.trackrivals.pad

import android.content.Context
import android.hardware.input.InputManager
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import com.trackrivals.debug.Trace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * @param names the controllers that are connected now
 * @param last the button pressed most recently, for the test log screen
 * @param hands who would drive with which of them if two people play
 * @param pressedBy whose controller that button was on, and [presses] how many there have been
 */
data class PadView(val names: List<String> = emptyList(), val last: String? = null, val hands: List<Hands> = emptyList(), val pressedBy: Int = 0, val presses: Int = 0) {
    val short: List<String> get() = names.map { it.removePrefix("Nintendo Switch ").removePrefix("Nintendo ") }
    /** The other half of a pair of Joy-Cons, "left" or "right", if only one of them is here and nothing else is. */
    val missing: String? get() {
        val left = names.any { it.contains("Left Joy-Con") || it.contains("Joy-Con (L)") }; val right = names.any { it.contains("Right Joy-Con") || it.contains("Joy-Con (R)") }
        return if (names.size != 1) null else if (left) "right" else if (right) "left" else null
    }
}

/** Listens for controllers. All of it runs on the main thread. */
object Pads {
    private const val TAG = "TR/PAD"
    private const val NINTENDO = 0x057e
    private val _view = MutableStateFlow(PadView())
    val view: StateFlow<PadView> = _view
    /** One for each person who drives, and none outside a race. */
    private var pads: List<Pad> = emptyList()
    private val drivers = Drivers()
    private val pulled = HashSet<Pair<Int, Int>>()
    /** @param player 0, or 1 for the second person */
    fun push(player: Int = 0): Float = pads.getOrNull(player)?.push ?: 0f

    /** The race takes the controllers while it is on the screen. With nobody second, all of them drive the first player's car. */
    fun take(first: PadTarget?, second: PadTarget? = null) {
        pads.forEach { it.letGo() }; pulled.clear(); pads = listOfNotNull(first, second).map { Pad(it) }
        if (first == null) rest.raceOver(SystemClock.uptimeMillis())
    }
    private val rest = Rest()
    private fun padOf(device: Int) = pads.getOrNull(if (pads.size > 1) drivers.of(device) else 0)

    fun swap() { drivers.swap(); Trace.i(TAG, "event=controllers_swapped now=${drivers.hands.map { "${it.name}=${it.player + 1}" }}"); _view.value = _view.value.copy(hands = drivers.hands) }
    /** Two people are about to race. */
    fun tidy() { drivers.tidy(); _view.value = _view.value.copy(hands = drivers.hands) }

    private fun isPad(d: InputDevice?) = d != null && !d.isVirtual && (d.supportsSource(InputDevice.SOURCE_GAMEPAD) || d.supportsSource(InputDevice.SOURCE_JOYSTICK))

    fun watch(c: Context) {
        val m = c.getSystemService(InputManager::class.java) ?: return
        fun list(why: String) {
            val now = m.inputDeviceIds.map { m.getInputDevice(it) }.filter { isPad(it) }.map { it!! }
            val names = now.map { it.name }
            drivers.list(now.map { Device(it.id, it.descriptor, it.name) })
            if (names != _view.value.names || drivers.hands != _view.value.hands) { Trace.i(TAG, "event=controllers why=$why now=${now.map { "${it.name} ${"%04x:%04x".format(it.vendorId, it.productId)}" }}"); _view.value = _view.value.copy(names = names, hands = drivers.hands) }
        }
        m.registerInputDeviceListener(object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(id: Int) = list("added")
            override fun onInputDeviceChanged(id: Int) = list("changed")
            override fun onInputDeviceRemoved(id: Int) { pads.forEach { it.letGo(id) }; pulled.removeAll { it.first == id }; list("removed") }
        }, null)
        list("start")
    }

    /** The race uses every button itself. In the menus the answer says what a press should do. */
    fun key(e: KeyEvent): Press {
        val known = KeyEvent.isGamepadButton(e.keyCode) || (Button.of(e.keyCode) != null && isPad(e.device))
        if (!known) return Press.PASS
        val down = e.action == KeyEvent.ACTION_DOWN
        val nintendo = e.device?.vendorId == NINTENDO
        if (e.repeatCount == 0) {
            Trace.raw(TAG, "key=${KeyEvent.keyCodeToString(e.keyCode)} scan=${e.scanCode} down=$down from='${e.device?.name}'")
            if (down) _view.value = _view.value.copy(last = "${Button.name(e.keyCode, nintendo)} (in a race: ${Button.of(e.keyCode)?.label ?: "nothing"})", pressedBy = drivers.of(e.deviceId), presses = _view.value.presses + 1)
        }
        val p = padOf(e.deviceId)
        if (p != null) { if (e.repeatCount == 0) p.key(e.deviceId, e.keyCode, down); return Press.USED }
        val what = Button.menu(e.keyCode, nintendo)
        return if (what == Press.PASS || (down && e.repeatCount == 0 && rest.ready(SystemClock.uptimeMillis()))) what else Press.USED
    }

    fun move(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_MOVE || !e.isFromSource(InputDevice.SOURCE_JOYSTICK)) return false
        val p = padOf(e.deviceId) ?: return false                    // Android turns the stick and the arrows into moves
        p.stick(e.deviceId, 0, e.getAxisValue(MotionEvent.AXIS_X), e.getAxisValue(MotionEvent.AXIS_Y))
        // The right Joy-Con has only this second pair.
        p.stick(e.deviceId, 1, e.getAxisValue(MotionEvent.AXIS_Z), e.getAxisValue(MotionEvent.AXIS_RZ))
        hat(p, e, KeyEvent.KEYCODE_DPAD_LEFT, -e.getAxisValue(MotionEvent.AXIS_HAT_X)); hat(p, e, KeyEvent.KEYCODE_DPAD_RIGHT, e.getAxisValue(MotionEvent.AXIS_HAT_X))
        hat(p, e, KeyEvent.KEYCODE_DPAD_UP, -e.getAxisValue(MotionEvent.AXIS_HAT_Y)); hat(p, e, KeyEvent.KEYCODE_DPAD_DOWN, e.getAxisValue(MotionEvent.AXIS_HAT_Y))
        hat(p, e, KeyEvent.KEYCODE_BUTTON_L2, maxOf(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)))
        hat(p, e, KeyEvent.KEYCODE_BUTTON_R2, maxOf(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)))
        return true
    }

    /** Some controllers report arrows and triggers as positions instead of buttons. */
    private fun hat(p: Pad, e: InputEvent, code: Int, v: Float) {
        val k = e.deviceId to code
        if (v > 0.5f) { if (pulled.add(k)) p.key(e.deviceId, code, true) } else if (pulled.remove(k)) p.key(e.deviceId, code, false)
    }
}

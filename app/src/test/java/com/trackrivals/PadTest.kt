package com.trackrivals

import android.view.KeyEvent.KEYCODE_BUTTON_A
import android.view.KeyEvent.KEYCODE_BUTTON_B
import android.view.KeyEvent.KEYCODE_BUTTON_C
import android.view.KeyEvent.KEYCODE_BUTTON_L1
import android.view.KeyEvent.KEYCODE_BUTTON_L2
import android.view.KeyEvent.KEYCODE_BUTTON_R1
import android.view.KeyEvent.KEYCODE_BUTTON_R2
import android.view.KeyEvent.KEYCODE_BUTTON_SELECT
import android.view.KeyEvent.KEYCODE_BUTTON_START
import android.view.KeyEvent.KEYCODE_BUTTON_Z
import android.view.KeyEvent.KEYCODE_DPAD_UP
import android.view.KeyEvent.KEYCODE_VOLUME_UP
import com.trackrivals.pad.Button
import com.trackrivals.pad.Pad
import com.trackrivals.pad.PadTarget
import com.trackrivals.pad.PadView
import com.trackrivals.pad.Press
import com.trackrivals.pad.Rest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Two Joy-Cons are two controllers to Android: 1 is the left one here, 2 the right one. */
class PadTest {
    private val did = ArrayList<String>()
    private val pad = Pad(object : PadTarget {
        override fun lane(dir: Int) { did.add("lane $dir") }
        override fun weapon(n: Int, down: Boolean) { did.add("weapon $n $down") }
        override fun gadget(n: Int, down: Boolean) { did.add("gadget $n $down") }
        override fun mark() { did.add("mark") }
    })

    @Test fun shouldersChangeLanesOncePerPress() {
        pad.key(1, KEYCODE_BUTTON_L1, true); pad.key(1, KEYCODE_BUTTON_L1, true); pad.key(1, KEYCODE_BUTTON_L1, false)
        pad.key(2, KEYCODE_BUTTON_R1, true)
        assertEquals(listOf("lane -1", "lane 1"), did)
    }

    @Test fun weaponsAreHeldAsLongAsTheButton() {
        pad.key(2, KEYCODE_BUTTON_R2, true); pad.key(2, KEYCODE_BUTTON_R2, false)
        pad.key(1, KEYCODE_BUTTON_L2, true); pad.key(1, KEYCODE_BUTTON_L2, false)
        // Android calls the button printed A on a Joy-Con B.
        pad.key(2, KEYCODE_BUTTON_B, true); pad.key(2, KEYCODE_BUTTON_A, true)
        assertEquals(listOf("weapon 0 true", "weapon 0 false", "gadget 0 true", "gadget 0 false", "weapon 1 true", "weapon 2 true"), did)
    }

    @Test fun oneWeaponOnTwoButtonsIsLetGoWithTheLast() {
        val acts = ArrayList<String>()
        val g = com.trackrivals.pad.Grip { slot, down -> acts.add("$slot $down") }
        g.use(0, "ZR", true); g.use(0, "A", true); g.use(0, "ZR", false)
        assertEquals("still held by the other button", listOf("0 true", "0 true"), acts)
        g.use(0, "A", false); g.use(0, "A", false); g.use(1, "B", false)
        assertEquals(listOf("0 true", "0 true", "0 false"), acts)
    }

    @Test fun aWornStickThatDriftsDoesNothing() {
        pad.stick(1, 0, 0.22f, -0.25f)
        assertEquals(0f, pad.push, 0f); assertTrue(did.isEmpty())
    }

    @Test fun upIsFasterAndDownIsSlower() {
        pad.stick(1, 0, 0f, -1f); assertEquals(1f, pad.push, 0.001f)
        pad.stick(1, 0, 0f, 1f); assertEquals(-1f, pad.push, 0.001f)
        pad.stick(1, 0, 0f, 0f); assertEquals(0f, pad.push, 0f)
        pad.key(1, KEYCODE_DPAD_UP, true); assertEquals(1f, pad.push, 0f)
        pad.stick(2, 1, 0f, -1f); assertEquals("two sticks are not twice as fast", 1f, pad.push, 0f)
    }

    @Test fun oneFlickIsOneLane() {
        listOf(0.5f, 0.8f, 1f, 0.8f, 0.6f, 0.9f).forEach { pad.stick(2, 1, it, 0f) }
        assertEquals(listOf("lane 1"), did)
        pad.stick(2, 1, 0f, 0f); pad.stick(2, 1, -1f, 0.2f)
        assertEquals(listOf("lane 1", "lane -1"), did)
    }

    @Test fun aLostControllerLetsGo() {
        pad.stick(1, 0, 0f, -1f); pad.key(1, KEYCODE_BUTTON_L2, true); pad.key(2, KEYCODE_BUTTON_R2, true)
        pad.letGo(1)
        assertEquals(0f, pad.push, 0f)
        assertEquals("the other one goes on", listOf("gadget 0 true", "weapon 0 true", "gadget 0 false"), did)
    }

    @Test fun buttonsAreNamedAsPrinted() {
        assertEquals("ZR", Button.name(KEYCODE_BUTTON_R2, true)); assertEquals("R2", Button.name(KEYCODE_BUTTON_R2, false))
        assertEquals("the B of a Joy-Con is where others have A", "B", Button.name(KEYCODE_BUTTON_A, true)); assertEquals("A", Button.name(KEYCODE_BUTTON_A, false))
        Button.entries.flatMap { it.codes.toList() }.filter { it != KEYCODE_BUTTON_C && it != KEYCODE_BUTTON_Z }.forEach { assertFalse("$it has no name", Button.name(it, true).startsWith("Button")) }
    }

    @Test fun inTheMenusTheLettersDecide() {
        assertEquals("printed A", Press.SELECT, Button.menu(KEYCODE_BUTTON_B, true)); assertEquals("printed B", Press.BACK, Button.menu(KEYCODE_BUTTON_A, true))
        assertEquals(Press.SELECT, Button.menu(KEYCODE_BUTTON_A, false)); assertEquals(Press.BACK, Button.menu(KEYCODE_BUTTON_B, false))
        assertEquals("Android moves the frame", Press.PASS, Button.menu(KEYCODE_DPAD_UP, true))
        listOf(KEYCODE_BUTTON_L1, KEYCODE_BUTTON_R2, KEYCODE_BUTTON_START, KEYCODE_BUTTON_SELECT).forEach { assertEquals(Press.USED, Button.menu(it, true)) }
    }

    @Test fun hammeringThroughTheFinishDoesNotSkipTheResults() {
        val rest = Rest(); assertTrue("nothing to wait for before the first race", rest.ready(5))
        rest.raceOver(10_000)
        for (t in 10_050L..16_000L step 430) assertFalse("at $t", rest.ready(t))
        assertTrue("a second after the last press", rest.ready(16_900)); assertTrue(rest.ready(16_950))
    }

    @Test fun itSaysWhichJoyConIsMissing() {
        assertEquals("right", PadView(listOf("Nintendo Switch Left Joy-Con")).missing)
        assertEquals("left", PadView(listOf("Joy-Con (R)")).missing)
        assertEquals(null, PadView(listOf("Joy-Con (L)", "Joy-Con (R)")).missing)
        assertEquals("another controller is complete by itself", null, PadView(listOf("Pro Controller")).missing)
        assertEquals(null, PadView().missing)
        assertEquals(listOf("Left Joy-Con", "Pro Controller"), PadView(listOf("Nintendo Switch Left Joy-Con", "Nintendo Switch Pro Controller")).short)
    }

    @Test fun otherButtonsCannotStopARace() {
        assertTrue("plus is swallowed", pad.key(2, KEYCODE_BUTTON_START, true))
        assertFalse("volume still works", pad.key(2, KEYCODE_VOLUME_UP, true))
        assertTrue(did.isEmpty())
        pad.key(1, KEYCODE_BUTTON_SELECT, true)
        assertEquals(listOf("mark"), did)
    }
}

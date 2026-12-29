package com.trackrivals

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.trackrivals.game.Hub
import com.trackrivals.pad.Pads
import com.trackrivals.pad.Press
import com.trackrivals.sound.Ears
import com.trackrivals.ui.TrackRivals

class MainActivity : ComponentActivity() {
    private val needed = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Hub.search() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { TrackRivals(findCars = ::findCars) }
        window.insetsController?.apply { systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsets.Type.systemBars()) }
        if ((savedInstanceState == null || !Hub.searched) && !Hub.settings.value.practice && allowed()) Hub.search()
    }

    private fun allowed() = needed.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    private fun findCars() { if (allowed()) Hub.search() else ask.launch(needed) }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean = when (Pads.key(e)) {
        Press.PASS -> super.dispatchKeyEvent(e)
        Press.USED -> true
        // From the home screen there is nowhere to go back to, and B must not close the game.
        Press.BACK -> { if (onBackPressedDispatcher.hasEnabledCallbacks()) onBackPressedDispatcher.onBackPressed(); true }
        Press.SELECT -> {
            // After a touch nothing is marked. The first press only shows where you are.
            if (window.decorView.isInTouchMode) window.decorView.requestFocusFromTouch()
            else SystemClock.uptimeMillis().let { t -> for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) super.dispatchKeyEvent(KeyEvent(t, t, a, KeyEvent.KEYCODE_DPAD_CENTER, 0)) }
            true
        }
    }
    override fun dispatchGenericMotionEvent(e: MotionEvent) = Pads.move(e) || super.dispatchGenericMotionEvent(e)

    override fun onStart() { super.onStart(); Ears.awake(true); Hub.back() }
    override fun onStop() { super.onStop(); Ears.awake(false); Hub.leave() }
}

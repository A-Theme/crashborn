package com.trackrivals

import android.app.Application
import com.trackrivals.debug.Trace
import com.trackrivals.game.Hub
import com.trackrivals.pad.Pads
import com.trackrivals.sound.Ears

class App : Application() {
    override fun onCreate() { super.onCreate(); Trace.start(this); Hub.init(this); Ears.start(this); Pads.watch(this) }
}

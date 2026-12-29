package com.trackrivals.link

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.trackrivals.debug.Trace
import com.trackrivals.game.Hub

/**
 * Keeps Android from freezing the app while cars are connected (Samsung phones freeze an app about a second after it
 * leaves the screen, which looks like lost cars). From Electric Racer (Apache-2.0), changed.
 */
class CarService : Service() {
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CH, "Car connection", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, CH).setSmallIcon(com.trackrivals.R.drawable.ic_note)
            .setContentTitle(getString(com.trackrivals.R.string.app_name)).setContentText("Connected to your cars").setOngoing(true).build()
        try { startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) }
        catch (e: Exception) { Trace.w("TR/BLE", "event=service_refused", e); stopSelf() }
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int) = START_NOT_STICKY
    override fun onBind(i: Intent?): IBinder? = null

    /** The player swiped the game away. Without this the game would go on behind the home screen and hold on to the cars. */
    override fun onTaskRemoved(root: Intent?) = Hub.letGo()

    companion object {
        private const val CH = "cars"
        private val main = Handler(Looper.getMainLooper())

        /**
         * Ends once every car has let go. Android may freeze the game right after that, so not before the goodbyes are out.
         * On the main thread, where cars also learn that they are wanted, so opening the game again cannot slip in between.
         */
        fun stopAfterCars(c: Context, from: Long = SystemClock.elapsedRealtime()) {
            val waited = SystemClock.elapsedRealtime() - from
            when (Goodbye.next(Hub.realCars(), waited)) {
                Leaving.WAIT -> main.postDelayed({ stopAfterCars(c, from) }, Goodbye.LOOK_MS)
                Leaving.STAY -> Trace.i("TR/BLE", "event=opened_again after_ms=$waited")
                Leaving.GO -> { Trace.i("TR/BLE", "event=let_go after_ms=$waited still_there=${Hub.realCars().filter { it.state != LinkState.OFF }.map { it.id }}"); stop(c) }
            }
        }

        /**
         * A plain start, on purpose. The other kind, "start foreground service", is a promise to show the notice: if the service is
         * stopped first (practice switched on while a car connects) or Android refuses the notice, the whole game is closed for it.
         */
        fun ensure(c: Context) { try { c.startService(Intent(c, CarService::class.java)) } catch (e: Exception) { Trace.w("TR/BLE", "event=service_not_started", e) } }
        fun stop(c: Context) { c.stopService(Intent(c, CarService::class.java)) }
    }
}

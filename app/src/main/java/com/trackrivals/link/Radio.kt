package com.trackrivals.link

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import java.util.concurrent.ConcurrentHashMap
import com.trackrivals.debug.Trace

/** Finds real cars. From Electric Racer's Cars (Apache-2.0), changed. */
@SuppressLint("MissingPermission")
class Radio(private val app: Context, private val events: CarEvents, private val onFound: () -> Unit) {
    val cars = ConcurrentHashMap<String, BleCar>()
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var active: ScanCallback? = null
    /** Every car heard in the newest search, with its best signal. A connected car keeps quiet. */
    val heard = ConcurrentHashMap<String, Int>()

    private fun scanner() = (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner

    /** @return why the search could not start, or null if it is running */
    fun search(durationMs: Long): String? {
        val scanner = try { scanner() } catch (e: SecurityException) { return "Crashborn is not allowed to use Bluetooth. Allow Nearby devices in the phone's app settings." }
            ?: return "Bluetooth is off. Turn it on to find your cars."
        active?.let { runCatching { scanner.stopScan(it) } }
        heard.clear()
        val cb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) {
                heard.merge(r.device.address.takeLast(5), r.rssi, ::maxOf)
                val known = cars[r.device.address]
                val model = modelOf(r.scanRecord?.bytes)
                // The first advertisement can arrive without the model byte, so take a later one that has it.
                if (known == null || (known.model == null && model != null && known.state == LinkState.OFF && !known.wanted)) {
                    cars[r.device.address] = BleCar(app, r.device, model, events)
                    Trace.i("TR/BLE", "event=found addr_end=${r.device.address.takeLast(5)} model=$model rssi=${r.rssi}")
                    onFound()
                }
            }
            override fun onScanFailed(code: Int) { Trace.e("TR/BLE", "event=scan_failed code=$code") }
        }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(Uuids.SERVICE)).build()
        try {
            scanner.startScan(listOf(filter), ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb)
        } catch (e: Exception) { return "Bluetooth could not start searching. Turn Bluetooth off and on, then try again." }
        active = cb
        handler.postDelayed({ if (active === cb) { runCatching { scanner.stopScan(cb) }; active = null } }, durationMs)
        return null
    }

    /** Ends a search that is still running. */
    fun quiet() { active?.let { cb -> runCatching { scanner()?.stopScan(cb) } }; active = null }

    companion object {
        /** Manufacturer data is product id (2), reserved (1), model (1), identifier (4). */
        fun modelOf(raw: ByteArray?): Int? = raw?.let { adField(it, 0xff) }?.takeIf { it.size == 8 }?.get(3)?.toInt()?.and(0xff)

        /** Payload of the first field of [type] in a raw advertisement. Stops at the first damaged field. */
        internal fun adField(raw: ByteArray, type: Int): ByteArray? {
            var i = 0
            while (i + 1 < raw.size) {
                val len = raw[i].toInt() and 0xff
                if (len == 0 || i + len >= raw.size) break
                if ((raw[i + 1].toInt() and 0xff) == type) return raw.copyOfRange(i + 2, i + 1 + len)
                i += len + 1
            }
            return null
        }
    }
}

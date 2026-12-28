package com.trackrivals.link

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.trackrivals.debug.Trace

private const val TAG = "TR/BLE"

/**
 * One Bluetooth connection to one real car. From Electric Racer's CarLink (Apache-2.0), changed: a drop is retried until
 * the game no longer wants the car, a connection attempt that hangs is restarted, and no callback can throw.
 */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
class BleCar(private val ctx: Context, private val dev: BluetoothDevice, override val model: Int?, private val events: CarEvents) : CarPort {
    override val id: String = dev.address.replace(":", "").takeLast(4).lowercase()
    override val simulated = false
    @Volatile override var state = LinkState.OFF; private set
    @Volatile override var wanted = false; private set

    @Volatile override var why = ""; private set

    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var retry = 0
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private val queue = Outbox()
    private var busy = false
    @Volatile private var lastRxMs = 0L
    /** The game has heard that this car is connected. A car's first words can be faster than that, and would then be forgotten. */
    @Volatile private var announced = false

    private fun setState(s: LinkState, why: String = "") {
        val was = state
        if (s == LinkState.OFF) this.why = why
        state = s
        Trace.i(TAG, "event=conn car=$id state=$s $why".trim())
        if ((s == LinkState.READY) != (was == LinkState.READY)) events.onLink(this, s == LinkState.READY)
    }

    override fun connect() = onMain {
        wanted = true
        CarService.ensure(ctx)
        if (state == LinkState.OFF) open()
    }

    override fun disconnect() = onMain {
        wanted = false
        handler.removeCallbacks(reopen)
        if (state == LinkState.READY) send("disconnect", Cmd.disconnect())
        // Give the goodbye 150 ms to leave before the line closes.
        handler.postDelayed({ hangUp(HANG_UP_TRIES) }, 150)
    }

    /** Stopping the car and other messages may still be waiting in front of the goodbye, so this waits up to half a second more for them. */
    private fun hangUp(tries: Int) {
        if (wanted) return
        if (tries > 0 && state == LinkState.READY && synchronized(queue) { busy || queue.size > 0 }) { handler.postDelayed({ hangUp(tries - 1) }, 50); return }
        gatt?.disconnect()
        if (state != LinkState.READY) closed("released")
    }

    private fun onMain(f: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) f() else handler.post(f) }

    private val reopen = Runnable { if (wanted && state == LinkState.OFF) open() }

    private fun open() {
        setState(LinkState.CONNECTING)
        gatt = try { dev.connectGatt(ctx, false, cb, BluetoothDevice.TRANSPORT_LE) } catch (e: Exception) { Trace.w(TAG, "event=connect_error car=$id", e); null }
        handler.removeCallbacks(connectWatchdog)
        handler.postDelayed(connectWatchdog, CONNECT_TIMEOUT_MS)
    }

    private val connectWatchdog = Runnable { if (state == LinkState.CONNECTING) { gatt?.disconnect(); closed("connect_timeout") } }

    private fun closed(why: String) {
        handler.removeCallbacks(heartbeat)
        handler.removeCallbacks(writeWatchdog)
        handler.removeCallbacks(connectWatchdog)
        synchronized(queue) { queue.clear(); busy = false }
        writeChar = null
        gatt?.close(); gatt = null
        announced = false
        setState(LinkState.OFF, why)
        if (!wanted) return
        val delay = RETRY_MS[minOf(retry, RETRY_MS.lastIndex)]
        retry++
        Trace.i(TAG, "event=reconnect_scheduled car=$id attempt=$retry delay_ms=$delay")
        handler.removeCallbacks(reopen)
        handler.postDelayed(reopen, delay)
    }

    override fun send(name: String, bytes: ByteArray) {
        if (!Cmd.mayBeSent(bytes)) { Trace.e(TAG, "event=tx_refused car=$id cmd=$name raw=${Decode.hex(bytes)}"); return }
        if (state != LinkState.READY) return
        Trace.raw("TR/TX", "car=$id cmd=$name raw=${Decode.hex(bytes)}")
        synchronized(queue) { queue.add(name, bytes) }
        pump()
    }

    private fun pump() {
        val c = writeChar ?: return
        val next = synchronized(queue) {
            if (busy) return
            queue.next()?.also { busy = true } ?: return
        }
        c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        c.value = next.second
        handler.removeCallbacks(writeWatchdog)
        handler.postDelayed(writeWatchdog, WRITE_TIMEOUT_MS)
        if (gatt?.writeCharacteristic(c) != true) {
            handler.removeCallbacks(writeWatchdog)
            synchronized(queue) { busy = false; queue.back(next) }
            handler.postDelayed({ pump() }, 50)
        }
    }

    // A lost write callback would otherwise block this car's queue for good.
    private val writeWatchdog = Runnable { synchronized(queue) { busy = false }; pump() }

    // Finds a silently dead car far sooner than Bluetooth itself does.
    private val heartbeat = object : Runnable {
        override fun run() {
            if (state != LinkState.READY) return
            if (SystemClock.elapsedRealtime() - lastRxMs > HEARTBEAT_LOST_MS) { gatt?.disconnect(); closed("heartbeat_lost"); return }
            send("ping", Cmd.ping())
            try { gatt?.readRemoteRssi() } catch (e: Exception) { }            // only for the test log
            handler.postDelayed(this, HEARTBEAT_MS)
        }
    }

    private fun received(bytes: ByteArray?) {
        lastRxMs = SystemClock.elapsedRealtime()
        retry = 0                                                           // a car that links but never answers is tried less and less often
        val m = Decode.rx(bytes)
        Trace.raw("TR/RX", "car=$id $m raw=${Decode.hex(bytes)}")
        if (announced) events.onMessage(this, m) else handler.post { if (state == LinkState.READY) events.onMessage(this, m) }
    }

    private val cb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) = onMain {
            if (g !== gatt) { g.close(); return@onMain }                    // late news from a connection already given up
            if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices() else closed("gatt_status=$status")
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = onMain {
            if (g !== gatt) return@onMain
            val svc = g.getService(Uuids.SERVICE)
            val read = svc?.getCharacteristic(Uuids.READ)
            val cccd = read?.getDescriptor(Uuids.CCCD)
            writeChar = svc?.getCharacteristic(Uuids.WRITE)
            if (status != BluetoothGatt.GATT_SUCCESS || cccd == null || writeChar == null) { g.disconnect(); closed("service_missing"); return@onMain }
            g.setCharacteristicNotification(read, true)
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            g.writeDescriptor(cccd)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = onMain {
            if (g !== gatt) return@onMain
            if (status != BluetoothGatt.GATT_SUCCESS) { g.disconnect(); closed("notify status=$status"); return@onMain }
            handler.removeCallbacks(connectWatchdog)
            g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
            lastRxMs = SystemClock.elapsedRealtime()
            state = LinkState.READY                                        // send() needs it before the game hears of it
            send("sdk_mode", Cmd.sdkMode())
            Trace.i(TAG, "event=conn car=$id state=READY")
            events.onLink(this@BleCar, true)
            announced = true
            handler.postDelayed(heartbeat, HEARTBEAT_MS)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            handler.removeCallbacks(writeWatchdog)
            synchronized(queue) { busy = false }
            pump()
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) { if (status == BluetoothGatt.GATT_SUCCESS) { Trace.raw("TR/RX", "car=$id rssi=$rssi"); events.onSignal(this@BleCar, rssi) } }

        // Android 12 calls the first one, 13 and later the second.
        @Deprecated("Android 12") override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) = received(c.value)
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = received(value)
    }

    private companion object {
        const val WRITE_TIMEOUT_MS = 1_000L
        const val HANG_UP_TRIES = 10
        const val HEARTBEAT_MS = 2_000L
        const val HEARTBEAT_LOST_MS = 6_000L
        const val CONNECT_TIMEOUT_MS = 12_000L
        val RETRY_MS = longArrayOf(500, 1_000, 2_000, 4_000, 8_000)
    }
}

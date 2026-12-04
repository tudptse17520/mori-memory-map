package com.mori.memorymap.feature.friends.tap

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import com.mori.memorymap.feature.cloud.MoriFirestore
import java.io.Closeable
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Mori Tap without NFC (owner 2026-12-03: "thêm 2 cách mới"): Bluetooth when the two phones are nearly touching, and a
 * bump felt by both phones at the same moment in the same area. Either gives the other phone's one-use session code,
 * claimed exactly like an NFC read; both people still confirm in the review popup.
 */

/** Which of two phones that found each other claims (the other waits to be claimed): the smaller code. Pure. */
internal fun tapClaimsFirst(own: String, peer: String): Boolean = own < peer

/** The bump key: the two-second slot of [millis] ("x" is the one shared area; no location is used). Pure. */
internal fun bumpKey(millis: Long, slotOffset: Long = 0): String = "x-${millis / BUMP_SLOT_MILLIS + slotOffset}"

/**
 * The other phone's code among bumps read back: the one closest in server time to mine, within [BUMP_WINDOW_MILLIS];
 * null when none. [bumps] are (code, server millis). Pure.
 */
internal fun bumpPeer(own: String, bumps: List<Pair<String, Long>>): String? {
    val mine = bumps.filter { it.first == own }.maxOfOrNull { it.second } ?: return null
    return bumps.filter { it.first != own && abs(it.second - mine) <= BUMP_WINDOW_MILLIS }
        .minByOrNull { abs(it.second - mine) }?.first
}

internal const val BUMP_SLOT_MILLIS = 2_000L
internal const val BUMP_WINDOW_MILLIS = 1_500L
private const val BUMP_FORCE = 14f
private const val COMPANY_ID = 0xFFFF // Bluetooth SIG id reserved for tests: no company is named
private const val NEAR_RSSI = -55

/** Bluetooth: advertise my code and look for another Mori phone's, only when the signal says the phones nearly touch. */
internal class MoriTapBle(private val context: Context) {
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun supported(): Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
    fun enabled(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    fun permitted(): Boolean = permissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun permissions(): Array<String> = if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    /** Starts both directions; [onFound] once, on the main thread, with the other phone's code. */
    @Suppress("MissingPermission")
    fun start(token: String, onFound: (String) -> Unit): Closeable {
        val bt = adapter
        if (bt == null || !enabled() || !permitted()) return Closeable { }
        val main = Handler(Looper.getMainLooper())
        var done = false
        val seen = HashMap<String, Long>()
        val advertiser = runCatching { bt.bluetoothLeAdvertiser }.getOrNull()
        val scanner = runCatching { bt.bluetoothLeScanner }.getOrNull()
        val advertising = object : AdvertiseCallback() {}
        val scanning = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val data = result.scanRecord?.getManufacturerSpecificData(COMPANY_ID) ?: return
                if (data.size != MoriTapProtocol.TOKEN_SIZE || result.rssi < NEAR_RSSI) return
                val peer = MoriTapProtocol.tokenOf(data)
                if (peer == token) return
                val now = SystemClock.elapsedRealtime()
                val before = seen.put(peer, now)
                // Two strong readings within two seconds: the phones are really together, not passing by.
                if (before != null && now - before <= 2_000 && !done) {
                    done = true
                    main.post { onFound(peer) }
                }
            }
        }
        runCatching {
            advertiser?.startAdvertising(
                AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_LOW).setConnectable(false).setTimeout(0).build(),
                AdvertiseData.Builder().setIncludeDeviceName(false).setIncludeTxPowerLevel(false)
                    .addManufacturerData(COMPANY_ID, MoriTapProtocol.bytesOf(token)).build(),
                advertising)
        }
        runCatching {
            scanner?.startScan(listOf(ScanFilter.Builder().setManufacturerData(COMPANY_ID, ByteArray(0)).build()),
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanning)
        }
        return Closeable {
            done = true
            runCatching { advertiser?.stopAdvertising(advertising) }
            runCatching { scanner?.stopScan(scanning) }
        }
    }
}

/**
 * The bump: a sharp jolt (linear acceleration above 14 m/s², not a shake) writes my code with the server time under the
 * slot key, then reads the bumps of that slot and the slots beside it; the closest other bump in server time is the
 * other phone. No location is read or stored.
 */
internal class MoriTapBump(private val context: Context, private val scope: CoroutineScope) {
    fun supported(): Boolean = sensors()?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) != null ||
        sensors()?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null

    private fun sensors() = context.getSystemService(SensorManager::class.java)

    fun start(token: String, onBump: () -> Unit, onFound: (String) -> Unit): Closeable {
        val manager = sensors() ?: return Closeable { }
        val linear = manager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val sensor = linear ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return Closeable { }
        val gravity = FloatArray(3)
        var lastBump = 0L
        val peaks = ArrayDeque<Long>()
        var job: Job? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = if (linear != null) Triple(event.values[0], event.values[1], event.values[2]) else {
                    for (i in 0..2) gravity[i] = .9f * gravity[i] + .1f * event.values[i]
                    Triple(event.values[0] - gravity[0], event.values[1] - gravity[1], event.values[2] - gravity[2])
                }
                val force = sqrt(x * x + y * y + z * z)
                if (force < BUMP_FORCE) return
                val now = SystemClock.elapsedRealtime()
                peaks.addLast(now)
                while (peaks.isNotEmpty() && now - peaks.first() > 700) peaks.removeFirst()
                if (peaks.size > 3 || now - lastBump < 3_000) return // a shake, or the same bump again
                lastBump = now
                onBump()
                job?.cancel()
                job = scope.launch { match(token, System.currentTimeMillis())?.let(onFound) }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        return Closeable {
            manager.unregisterListener(listener)
            job?.cancel()
        }
    }

    private suspend fun match(token: String, at: Long): String? = runCatching {
        val bumps = MoriFirestore.get().collection("moriTapBumps")
        bumps.document(UUID.randomUUID().toString().replace("-", "").take(20))
            .set(mapOf("token" to token, "key" to bumpKey(at), "at" to FieldValue.serverTimestamp())).await()
        val keys = listOf(-1L, 0L, 1L).map { bumpKey(at, it) }
        repeat(3) {
            delay(900)
            val rows = bumps.whereIn("key", keys).limit(20).get(Source.SERVER).await().documents.mapNotNull { doc ->
                val code = doc.getString("token") ?: return@mapNotNull null
                val time = doc.getTimestamp("at")?.toDate()?.time ?: return@mapNotNull null
                code to time
            }
            bumpPeer(token, rows)?.let { return@runCatching it }
        }
        null
    }.getOrNull()
}

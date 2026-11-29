package com.mori.admin.wear

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

/**
 * The only door to the Mori Admin console on the laptop (admin/server). Plain http on the home Wi-Fi, a session
 * token from the 6-digit code, and the last summary kept on the watch so the tile and complication have something to
 * show while the laptop is away. Nothing here touches Firebase or real user data.
 */
class AdminApi(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("mori-admin", Context.MODE_PRIVATE)

    val address: String? get() = prefs.getString(KEY_ADDRESS, null)
    val isConnected: Boolean get() = address != null && prefs.getString(KEY_TOKEN, null) != null

    /** Signs in with the code the laptop printed. Keeps the address and the session token on success. */
    suspend fun connect(address: String, code: String) {
        val answer = call("POST", "/api/login", JSONObject().put("code", code), base = address, auth = false)
        prefs.edit().putString(KEY_ADDRESS, address).putString(KEY_TOKEN, answer.getString("token")).apply()
    }

    suspend fun summary(): Summary {
        val json = call("GET", "/api/watch")
        prefs.edit().putString(KEY_LAST, json.toString()).apply()
        notifySurfaces()
        return parseSummary(json, System.currentTimeMillis())
    }

    /** Keeps a summary read elsewhere (the real data) for the tile and complication, as if it came from here. */
    fun remember(s: Summary) {
        prefs.edit().putString(KEY_LAST, toJson(s).toString()).apply()
        notifySurfaces()
    }

    fun forgetLast() {
        prefs.edit().remove(KEY_LAST).apply()
        notifySurfaces()
    }

    /** The last summary the watch saw, or null before the first one. */
    fun lastSummary(): Summary? = prefs.getString(KEY_LAST, null)?.let {
        runCatching { parseSummary(JSONObject(it), prefs.getLong(KEY_LAST_AT, 0L)) }.getOrNull()
    }

    suspend fun setReport(id: String, status: String) {
        require(id.matches(Regex("[a-z]{1,4}\\d{1,8}")) && status in setOf("resolved", "dismissed", "open"))
        call("POST", "/api/reports/$id", JSONObject().put("status", status))
    }

    suspend fun setMaintenance(on: Boolean) {
        call("POST", "/api/settings", JSONObject().put("maintenance", on))
    }

    fun disconnect() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_LAST).apply()
        notifySurfaces()
    }

    /** Lets go of the Wi-Fi this watch asked for, if any. */
    fun release() {
        wifiCallback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        wifiCallback = null
        wifi = null
    }

    private fun notifySurfaces() {
        prefs.edit().putLong(KEY_LAST_AT, System.currentTimeMillis()).apply()
        runCatching { TileService.getUpdater(app).requestUpdate(AdminTileService::class.java) }
        runCatching {
            ComplicationDataSourceUpdateRequester
                .create(app, ComponentName(app, ReportsComplicationService::class.java))
                .requestUpdateAll()
        }
    }

    private val connectivity get() = app.getSystemService(ConnectivityManager::class.java)
    private var wifi: Network? = null
    private var wifiCallback: ConnectivityManager.NetworkCallback? = null

    /**
     * When the watch is on the phone's Bluetooth link, the laptop's local address may be out of reach; ask for the
     * watch's own Wi-Fi (no prompt, normal permission) and use it for the next tries.
     */
    private suspend fun requestWifi(): Network? = withTimeoutOrNull(8_000) {
        suspendCancellableCoroutine { cont ->
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    wifi = network
                    if (cont.isActive) cont.resume(network)
                }

                override fun onLost(network: Network) {
                    if (wifi == network) wifi = null
                }
            }
            wifiCallback = callback
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            runCatching { connectivity.requestNetwork(request, callback) }.onFailure { if (cont.isActive) cont.resume(null) }
        }
    }

    private suspend fun call(
        method: String,
        path: String,
        body: JSONObject? = null,
        base: String? = address,
        auth: Boolean = true,
    ): JSONObject {
        val host = base ?: throw AdminError.Session
        val url = URL("http://$host$path")
        return try {
            send(url, method, body, auth, wifi)
        } catch (e: IOException) {
            val network = wifi ?: if (wifiCallback == null) requestWifi() else null
            if (network == null) throw AdminError.Network
            try {
                send(url, method, body, auth, network)
            } catch (_: IOException) {
                throw AdminError.Network
            }
        }
    }

    private suspend fun send(url: URL, method: String, body: JSONObject?, auth: Boolean, network: Network?): JSONObject =
        withContext(Dispatchers.IO) {
            val conn = (network?.openConnection(url) ?: url.openConnection()) as HttpURLConnection
            try {
                conn.requestMethod = method
                conn.connectTimeout = 4_000
                conn.readTimeout = 6_000
                conn.setRequestProperty("Accept", "application/json")
                if (auth) prefs.getString(KEY_TOKEN, null)?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                when {
                    code in 200..299 -> JSONObject(text.ifEmpty { "{}" })
                    code == 401 && !auth -> throw AdminError.WrongCode
                    code == 401 -> {
                        prefs.edit().remove(KEY_TOKEN).apply()
                        throw AdminError.Session
                    }
                    code == 429 -> throw AdminError.Locked
                    else -> throw AdminError.Server
                }
            } finally {
                conn.disconnect()
            }
        }

    companion object {
        private const val KEY_ADDRESS = "address"
        private const val KEY_TOKEN = "token"
        private const val KEY_LAST = "last-summary"
        private const val KEY_LAST_AT = "last-summary-at"

        fun parseSummary(o: JSONObject, fetchedAt: Long): Summary {
            val goal = o.optJSONObject("goal") ?: JSONObject()
            return Summary(
                dau = o.optInt("dau"),
                dauChange = o.optDouble("dauChange", 0.0),
                signupsToday = o.optInt("signupsToday"),
                plusSubscribers = o.optInt("plusSubscribers"),
                mrr = if (o.isNull("mrr")) null else o.optLong("mrr"),
                crashFree = if (o.isNull("crashFree")) null else o.optDouble("crashFree", 0.0),
                openReports = o.optInt("openReports"),
                goalValue = goal.optInt("value"),
                goalTarget = goal.optInt("target"),
                spark = (o.optJSONArray("spark") ?: JSONArray()).let { a -> List(a.length()) { a.optInt(it) } },
                reports = (o.optJSONArray("reports") ?: JSONArray()).let { a ->
                    List(a.length()) {
                        val r = a.getJSONObject(it)
                        Report(r.optString("id"), r.optString("reason"), r.optString("kind"), r.optString("severity"), r.optLong("at"))
                    }
                },
                services = (o.optJSONArray("services") ?: JSONArray()).let { a ->
                    List(a.length()) {
                        val s = a.getJSONObject(it)
                        Service(s.optString("name"), s.optString("state"), s.optInt("latency"))
                    }
                },
                maintenance = o.optBoolean("maintenance"),
                fetchedAt = fetchedAt,
                live = o.optBoolean("live"),
            )
        }

        fun toJson(s: Summary): JSONObject = JSONObject()
            .put("dau", s.dau).put("dauChange", s.dauChange).put("signupsToday", s.signupsToday).put("plusSubscribers", s.plusSubscribers)
            .put("mrr", s.mrr ?: JSONObject.NULL).put("crashFree", s.crashFree ?: JSONObject.NULL).put("openReports", s.openReports)
            .put("goal", JSONObject().put("value", s.goalValue).put("target", s.goalTarget))
            .put("spark", JSONArray(s.spark))
            .put("reports", JSONArray(s.reports.map { JSONObject().put("id", it.id).put("reason", it.reason).put("kind", it.kind).put("severity", it.severity).put("at", it.at) }))
            .put("services", JSONArray(s.services.map { JSONObject().put("name", it.name).put("state", it.state).put("latency", it.latency) }))
            .put("maintenance", s.maintenance).put("live", s.live)
    }
}

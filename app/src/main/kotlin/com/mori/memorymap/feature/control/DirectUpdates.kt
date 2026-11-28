package com.mori.memorymap.feature.control

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.R
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

internal data class ApkRelease(val code: Int, val size: Long, val sha256: String) {
    fun isNewerThan(current: Int) = code > current && size in 1..192L * 1024 * 1024 &&
        sha256.matches(Regex("[a-f0-9]{64}"))
}

internal sealed interface UpdatePrompt {
    data object Allow : UpdatePrompt
    data class Confirm(val intent: Intent) : UpdatePrompt
    data object Retry : UpdatePrompt
}

/** Only the APK for this application, from its configured Hosting site, with its current production signer. */
internal object DirectUpdates {
    private val mutex = Mutex()
    private val mutablePrompt = MutableStateFlow<UpdatePrompt?>(null)
    val prompt = mutablePrompt.asStateFlow()
    private var lastCheck = 0L
    private const val HOUR = 3_600_000L
    private const val JOB = 2017

    @Suppress("DEPRECATION")
    fun enabled(context: Context): Boolean {
        if (!BuildConfig.DIRECT_UPDATES || BuildConfig.DEBUG) return false
        val pm = context.packageManager
        val installer = if (Build.VERSION.SDK_INT >= 30) {
            pm.getInstallSourceInfo(context.packageName).installingPackageName
        } else pm.getInstallerPackageName(context.packageName)
        return installer != "com.android.vending"
    }

    fun schedule(context: Context) {
        if (!enabled(context)) return
        val jobs = context.getSystemService(JobScheduler::class.java)
        if (jobs.getPendingJob(JOB) == null) jobs.schedule(
            JobInfo.Builder(JOB, ComponentName(context, UpdateJob::class.java))
                .setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setPeriodic(12 * HOUR).build()
        )
    }

    private fun prefs(c: Context) = c.getSharedPreferences("official-updates", Context.MODE_PRIVATE)
    private fun directory(c: Context) = File(c.noBackupFilesDir, "updates")
    fun later(c: Context) {
        prefs(c).edit().putLong("later", System.currentTimeMillis() + 24 * HOUR).apply()
        mutablePrompt.value = null
    }

    /** Called on IO. A stopped download only leaves a partial file, which the next attempt replaces. */
    suspend fun check(c: Context, force: Boolean = false): Boolean = mutex.withLock {
        if (!enabled(c)) return true
        val pref = prefs(c)
        val dir = directory(c)
        val now = System.currentTimeMillis()
        val installer = c.packageManager.packageInstaller
        val session = pref.getInt("session", -1)
        try {
            var cached = pref.getInt("ready", 0)
            if (cached <= BuildConfig.VERSION_CODE) {
                if (cached > 0) {
                    File(dir, "mori.apk").delete()
                    pref.edit().clear().apply()
                }
                cached = 0
            }
            if (cached == 0) {
                if (!force && now - lastCheck in 0 until HOUR) return true
                val base = "https://" + c.getString(R.string.project_id) + ".web.app/updates/"
                val json = request(base + "latest.json") { http ->
                    val bytes = ByteArray(4097)
                    val count = http.inputStream.use { input ->
                        var offset = 0
                        while (offset < bytes.size) {
                            val n = input.read(bytes, offset, bytes.size - offset)
                            if (n < 0) break
                            offset += n
                        }
                        offset
                    }
                    require(count < bytes.size)
                    JSONObject(String(bytes, 0, count, Charsets.UTF_8))
                }
                val release = ApkRelease(json.getInt("versionCode"), json.getLong("size"), json.getString("sha256"))
                if (release.code <= BuildConfig.VERSION_CODE) {
                    lastCheck = now
                    return true
                }
                require(release.isNewerThan(BuildConfig.VERSION_CODE))
                dir.mkdirs()
                val temp = File(dir, "download.part")
                val digest = MessageDigest.getInstance("SHA-256")
                val job = currentCoroutineContext()
                try {
                    download(URL(json.getString("url"))) { http ->
                        var count = 0L
                        http.inputStream.use { input -> temp.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                job.ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                count += n
                                require(count <= release.size)
                                output.write(buffer, 0, n)
                                digest.update(buffer, 0, n)
                            }
                        } }
                        require(count == release.size)
                    }
                    require(digest.digest().joinToString("") { "%02x".format(it) } == release.sha256)
                    require(matches(c, temp, release.code))
                    check(temp.renameTo(File(dir, "mori.apk")))
                    pref.edit().putInt("ready", release.code).remove("later").commit()
                    cached = release.code
                    lastCheck = now
                } finally { temp.delete() }
            }
            if (!force && pref.getLong("later", 0) > now) return true
            val file = File(dir, "mori.apk")
            if (!file.isFile || !matches(c, file, cached)) {
                pref.edit().remove("ready").apply()
                lastCheck = 0
                return false
            }
            if (!c.packageManager.canRequestPackageInstalls()) {
                mutablePrompt.value = UpdatePrompt.Allow
                return true
            }
            if (session >= 0 && installer.getSessionInfo(session) != null) {
                if (mutablePrompt.value is UpdatePrompt.Confirm ||
                    now - pref.getLong("submitted", 0) in 0 until 5 * 60_000L) return true
                installer.abandonSession(session)
            }
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(c.packageName)
                setSize(file.length())
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            try {
                installer.openSession(id).use { install ->
                    install.openWrite("base.apk", 0, file.length()).use { output ->
                        file.inputStream().use { it.copyTo(output) }
                        install.fsync(output)
                    }
                    val callback = Intent(c, UpdateResult::class.java).setAction(c.packageName + ".INSTALL_UPDATE")
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val pending = PendingIntent.getBroadcast(c, id, callback, flags)
                    pref.edit().putInt("session", id).putLong("submitted", now).commit()
                    mutablePrompt.value = null
                    install.commit(pending.intentSender)
                }
            } catch (e: Exception) {
                runCatching { installer.abandonSession(id) }
                throw e
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (force || pref.getInt("ready", 0) > 0) mutablePrompt.value = UpdatePrompt.Retry
            false
        }
    }

    private fun <T> download(url: URL, redirects: Int = 0, read: (HttpURLConnection) -> T): T {
        require(url.protocol == "https" && url.host.isNotBlank() && url.userInfo == null && redirects <= 3)
        return connection(url) { http ->
            if (http.responseCode in setOf(301, 302, 303, 307, 308)) {
                val target = URL(url, requireNotNull(http.getHeaderField("Location")))
                require(target.host == url.host || (url.host == "github.com" && target.host == "release-assets.githubusercontent.com"))
                download(target, redirects + 1, read)
            } else {
                kotlin.check(http.responseCode == 200)
                read(http)
            }
        }
    }

    private fun <T> request(url: String, read: (HttpURLConnection) -> T): T = connection(URL(url)) { http ->
        kotlin.check(http.responseCode == 200)
        read(http)
    }

    private fun <T> connection(url: URL, read: (HttpURLConnection) -> T): T {
        val connection = url.openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 30_000
            connection.useCaches = false
            connection.instanceFollowRedirects = false
            read(connection)
        } finally { connection.disconnect() }
    }

    @Suppress("DEPRECATION")
    private fun matches(c: Context, file: File, code: Int): Boolean {
        val pm = c.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val candidate = pm.getPackageArchiveInfo(file.path, flags) ?: return false
        fun signers(info: PackageInfo) = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners
            else info.signatures
        val expected = signers(pm.getPackageInfo(c.packageName, flags))?.toSet().orEmpty()
        return candidate.packageName == c.packageName && candidate.versionCode == code && expected.isNotEmpty() &&
            signers(candidate)?.toSet() == expected
    }

    @Suppress("DEPRECATION")
    fun result(c: Context, intent: Intent) {
        val pref = prefs(c)
        val session = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        if (session < 0 || session != pref.getInt("session", -1)) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            mutablePrompt.value = confirm?.let { UpdatePrompt.Confirm(it) } ?: UpdatePrompt.Retry
        } else {
            pref.edit().remove("session").apply()
            if (status == PackageInstaller.STATUS_SUCCESS) mutablePrompt.value = null
            else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) later(c)
            else {
                pref.edit().putLong("later", System.currentTimeMillis() + HOUR).apply()
                mutablePrompt.value = UpdatePrompt.Retry
            }
        }
    }
}

class UpdateResult : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = DirectUpdates.result(context, intent)
}

package com.mori.memorymap.feature.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asImageBitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.auth.ScriptedAuthRepository
import com.mori.memorymap.feature.profile.ProfileScreen
import com.mori.memorymap.feature.profile.ProfileViewModel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking

/**
 * The real Profile, Settings or Privacy screen (extra qaScreen: profile, settings, privacy) with a scripted test
 * account in memory: no memory store (an empty folder in the cache), no cloud, no real account. For the row icons.
 */
class IconsProbeActivity : ComponentActivity() {
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val auth = ScriptedAuthRepository("success", 0)
        runBlocking { auth.signIn("kiemthu.mori@example.com", "test") }
        val empty = File(cacheDir, "shared/icons-probe").also { it.mkdirs() }
        val screen = intent.getStringExtra("qaScreen") ?: "profile"
        // Mori+ as the app shows it (palette and welcome), so the preview switch can be tried here (qaPlus: start on).
        val plus = com.mori.memorymap.feature.plus.MoriPlusStatus.of(this)
        if (intent.hasExtra("qaPlus")) plus.setPreview(intent.getBooleanExtra("qaPlus", false))
        // qaDark: the dark palette for this probe only (no system or app setting is changed).
        if (intent.hasExtra("qaDark")) com.mori.memorymap.designsystem.MoriPalette.dark = intent.getBooleanExtra("qaDark", false)
        // qaIcon: apply the launcher icon for the current Mori+ state on an ordinary day (the script restores it after).
        if (intent.getBooleanExtra("qaIcon", false)) AndroidHolidayLauncherIcons(this).apply(HolidayTheme.None, plus.active.value)
        // Mori Admin's controls as the app shows them, from a made-up config/app (Firestore is not read here).
        when (screen) {
            "control-maintenance" -> com.mori.memorymap.feature.control.AppControlStore.preview(com.mori.memorymap.feature.control.AppControl(maintenance = true,
                maintenanceMessage = "Mori nâng cấp đồng bộ, khoảng 15 phút."))
            "control-update" -> com.mori.memorymap.feature.control.AppControlStore.preview(com.mori.memorymap.feature.control.AppControl(minVersionCode = 999))
            "control-announce" -> com.mori.memorymap.feature.control.AppControlStore.preview(com.mori.memorymap.feature.control.AppControl(announcement =
                com.mori.memorymap.feature.control.Announcement("probe-" + System.currentTimeMillis(), "Chào mừng bản mới",
                    "Mori vừa có trang quản trị mới và nhiều cải tiến.", plusOnly = false)))
            "control-paused" -> com.mori.memorymap.feature.control.AppControlStore.preview(com.mori.memorymap.feature.control.AppControl(flags = mapOf("world3d" to false)))
        }
        setContent {
            val plusOn by plus.active.collectAsState()
            val welcomed by plus.welcomed.collectAsState()
            androidx.compose.runtime.SideEffect { com.mori.memorymap.designsystem.MoriPalette.plus = plusOn }
            MoriFoundationTheme {
              androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                when (screen) {
                    "settings" -> SettingsScreen(SettingsViewModel(auth, empty, "0.0-probe", work), onBack = {}, onOpen = {},
                        onSignedOut = {})
                    // The birthday celebration with a made-up name and age (no stored birthday is read or written).
                    "birthday" -> com.mori.memorymap.feature.profile.BirthdayCelebration("Mai Kiểm Thử", 25, onDismiss = ::finish,
                        onCamera = ::finish)
                    "plus" -> com.mori.memorymap.feature.passport.MoriPlusScreen(onBack = ::finish, onOpen = {})
                    "control-maintenance", "control-update", "control-announce", "control-paused" -> {
                        com.mori.memorymap.feature.passport.MoriPlusScreen(onBack = ::finish, onOpen = {})
                        com.mori.memorymap.feature.control.AppControlLayer(androidx.compose.ui.Modifier.fillMaxSize())
                    }
                    // Legendary flames with a made-up best streak (qaBest); captures only, the choice is not tapped.
                    "flames" -> com.mori.memorymap.feature.plus.FlameLegendScreen(
                        com.mori.memorymap.feature.plus.FlameLegendStore.of(this@IconsProbeActivity), intent.getIntExtra("qaBest", 40), onBack = ::finish)
                    // Made-up memories at public city centres (no photos): the stamps of the passport.
                    "passport" -> com.mori.memorymap.feature.passport.PassportScreen(
                        com.mori.memorymap.feature.passport.PassportViewModel(SyntheticMemories, work), onBack = ::finish)
                    // Time capsules (Mori+) on made-up memories and a painted stand-in photo; nothing is stored.
                    "capsule", "capsule-ready" -> com.mori.memorymap.feature.plus.CapsuleDetail(syntheticCapsule(screen == "capsule-ready"),
                        onBack = ::finish, onOpened = ::finish, onCancel = {}, photo = standInPhoto())
                    "capsule-sheet" -> com.mori.memorymap.feature.plus.SealCapsuleSheet(syntheticCapsule(false), onSeal = { _, _ -> }, onClose = {})
                    "capsule-seal" -> com.mori.memorymap.feature.plus.SealCeremony(standInPhoto(), "Mở vào ngày 12/11/2027", onDone = {})
                    "capsule-open" -> com.mori.memorymap.feature.plus.OpenCeremony(standInPhoto(), syntheticCapsule(true), onDone = {})
                    "constellation" -> com.mori.memorymap.feature.plus.ConstellationScreen(SyntheticMemories, onOpen = {}, onBack = ::finish)
                    // "Widget ký ức" drawn from its real RemoteViews on painted photos (nothing on the home screen).
                    "widget" -> WidgetProbe(PaintedMemories(cacheDir))
                    // The spoken-note card without and with a note (made-up wave; nothing recorded, no permission asked).
                    "voice" -> androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()
                        .background(com.mori.memorymap.designsystem.MoriColorPrimitives.background).padding(16.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                        com.mori.memorymap.feature.plus.voice.VoiceNoteCard(com.mori.memorymap.feature.memory.Memory("v0", 0, "v0.jpg"),
                            { null }, onSave = { _, _, _, _ -> }, onRemove = {})
                        com.mori.memorymap.feature.plus.voice.VoiceNoteCard(com.mori.memorymap.feature.memory.Memory("v1", 0, "v1.jpg",
                            voice = com.mori.memorymap.feature.memory.VoiceNote("v1.m4a", 23_000, "234567898765432345678987654323456789876543234567")),
                            { null }, onSave = { _, _, _, _ -> }, onRemove = {})
                    }
                    "trips" -> com.mori.memorymap.feature.plus.trips.TripsScreen(TripMemories(PaintedMemories(cacheDir)), onOpen = {}, onBack = ::finish)
                    // The 3D memory world (space-time thread) on the same painted photos.
                    "world" -> com.mori.memorymap.feature.plus.world.WorldScreen(PaintedMemories(cacheDir), onOpen = {}, onBack = ::finish)
                    // The firefly jar on the same painted photos.
                    "jar" -> com.mori.memorymap.feature.plus.jar.FireflyJarScreen(PaintedMemories(cacheDir), onOpen = {}, onBack = ::finish)
                    "capsule-shelf" -> com.mori.memorymap.feature.plus.CapsuleShelfScreen(CapsuleMemories, onOpen = {}, onBack = ::finish)
                    "privacy" -> PrivacyScreen(ProfileViewModel(auth, work), onBack = {}, onSignedOut = {}, onCloseFriends = {},
                        onBlocked = {}, onExport = {})
                    else -> ProfileScreen(ProfileViewModel(auth, work), onSelect = {}, onNavigate = {}, onSignedOut = {})
                }
                if (plusOn && !welcomed && intent.getBooleanExtra("qaWelcome", false))
                    com.mori.memorymap.feature.plus.MoriPlusWelcome(onDone = plus::markWelcomed)
              }
            }
        }
    }

    override fun onDestroy() {
        work.cancel()
        super.onDestroy()
    }
}

/** Made-up memories at public city centres for the passport probe; no photo files, nothing stored. */
private object SyntheticMemories : com.mori.memorymap.feature.memory.MemoryRepository {
    private val places = listOf(10.7769 to 106.7009, 11.9404 to 108.4583, 21.0278 to 105.8342, 16.0544 to 108.2022,
        16.4637 to 107.5909, 10.0452 to 105.7469, 12.2388 to 109.1967, 35.6762 to 139.6503)
    override val memories = kotlinx.coroutines.flow.MutableStateFlow<List<com.mori.memorymap.feature.memory.Memory>?>(
        places.mapIndexed { i, (lat, lon) ->
            com.mori.memorymap.feature.memory.Memory("p$i", 1_700_000_000_000L + i * 86_400_000L * 40, "p$i.jpg",
                location = com.mori.memorymap.feature.memory.MemoryLocation(lat, lon, 5f))
        })
    override val saved = kotlinx.coroutines.flow.MutableSharedFlow<com.mori.memorymap.feature.memory.Memory>()
    override suspend fun save(draft: com.mori.memorymap.feature.memory.MemoryDraft) =
        com.mori.memorymap.feature.memory.MemorySaveResult.NotAvailable
    override fun photo(memory: com.mori.memorymap.feature.memory.Memory): java.io.File? = null
}

/** A made-up memory in a capsule: asleep 152 days more, or due (its day passed). */
private fun syntheticCapsule(ready: Boolean) = com.mori.memorymap.feature.memory.Memory("c", 1_700_000_000_000L, "c.jpg",
    title = "Ký ức kiểm thử", location = com.mori.memorymap.feature.memory.MemoryLocation(11.9404, 108.4583, 5f), placeName = "Đà Lạt",
    capsule = com.mori.memorymap.feature.memory.Capsule(System.currentTimeMillis() - 200L * 86_400_000L,
        System.currentTimeMillis() + if (ready) -60_000L else 152L * 86_400_000L + 4 * 3_600_000L))

/** A painted stand-in for a photo (warm gradient, a sun): no real image is read. */
private fun standInPhoto(): androidx.compose.ui.graphics.ImageBitmap {
    val bitmap = android.graphics.Bitmap.createBitmap(600, 720, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bitmap)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 720f, 0xFFFFB37A.toInt(), 0xFF7A4BD8.toInt(), android.graphics.Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, 600f, 720f, p)
    p.shader = null; p.color = 0xFFFFF0C8.toInt(); c.drawCircle(300f, 300f, 90f, p)
    p.color = 0xFF3A2A5A.toInt(); c.drawRect(0f, 520f, 600f, 720f, p)
    return bitmap.asImageBitmap()
}

/** Made-up capsules: two asleep, one opened. */
private object CapsuleMemories : com.mori.memorymap.feature.memory.MemoryRepository {
    private val now = System.currentTimeMillis()
    override val memories = kotlinx.coroutines.flow.MutableStateFlow<List<com.mori.memorymap.feature.memory.Memory>?>(listOf(
        com.mori.memorymap.feature.memory.Memory("a", now, "a.jpg", capsule = com.mori.memorymap.feature.memory.Capsule(now, now + 40L * 86_400_000L)),
        com.mori.memorymap.feature.memory.Memory("b", now, "b.jpg", placeName = "Đà Lạt",
            location = com.mori.memorymap.feature.memory.MemoryLocation(11.94, 108.45, 5f),
            capsule = com.mori.memorymap.feature.memory.Capsule(now, null, atPlace = true)),
        com.mori.memorymap.feature.memory.Memory("c", now, "c.jpg", title = "Sinh nhật năm ấy",
            capsule = com.mori.memorymap.feature.memory.Capsule(now - 400L * 86_400_000L, now - 35L * 86_400_000L, openedAtMillis = now - 30L * 86_400_000L)),
    ))
    override val saved = kotlinx.coroutines.flow.MutableSharedFlow<com.mori.memorymap.feature.memory.Memory>()
    override suspend fun save(draft: com.mori.memorymap.feature.memory.MemoryDraft) =
        com.mori.memorymap.feature.memory.MemorySaveResult.NotAvailable
    override fun photo(memory: com.mori.memorymap.feature.memory.Memory): java.io.File? = null
}

/** Made-up memories at public city centres with photos painted in the cache (colours and a sun, no real image). */
private class PaintedMemories(cache: java.io.File) : com.mori.memorymap.feature.memory.MemoryRepository {
    private val dir = java.io.File(cache, "shared/games-probe").also { it.mkdirs() }
    private val places = listOf(10.7769 to 106.7009, 11.9404 to 108.4583, 21.0278 to 105.8342, 16.0544 to 108.2022,
        16.4637 to 107.5909, 10.0452 to 105.7469, 12.2388 to 109.1967, 20.9599 to 107.0425)
    private val tones = intArrayOf(0xFFFFB37A.toInt(), 0xFF7AC8FF.toInt(), 0xFF9BE37A.toInt(), 0xFFF27AB8.toInt(),
        0xFFB89BFF.toInt(), 0xFFFFE07A.toInt(), 0xFF7AF2D8.toInt(), 0xFFFF8A7A.toInt())
    override val memories = kotlinx.coroutines.flow.MutableStateFlow<List<com.mori.memorymap.feature.memory.Memory>?>(
        places.mapIndexed { i, (lat, lon) ->
            val file = java.io.File(dir, "g$i.jpg")
            if (!file.exists()) {
                val b = android.graphics.Bitmap.createBitmap(320, 320, android.graphics.Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(b); c.drawColor(tones[i])
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF6E0.toInt() }
                c.drawCircle(80f + i * 22f, 110f, 46f, p)
                p.color = 0x553A2A5A; c.drawRect(0f, 230f, 320f, 320f, p)
                file.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
            }
            com.mori.memorymap.feature.memory.Memory("g$i", 1_700_000_000_000L + i * 86_400_000L * 50, file.name,
                location = com.mori.memorymap.feature.memory.MemoryLocation(lat, lon, 5f))
        })
    override val saved = kotlinx.coroutines.flow.MutableSharedFlow<com.mori.memorymap.feature.memory.Memory>()
    override suspend fun save(draft: com.mori.memorymap.feature.memory.MemoryDraft) =
        com.mori.memorymap.feature.memory.MemorySaveResult.NotAvailable
    override fun photo(memory: com.mori.memorymap.feature.memory.Memory): java.io.File? = java.io.File(dir, memory.photoFile).takeIf { it.exists() }
}

/** The home-screen widget, built exactly as the launcher gets it, in two sizes and with no memories. */
@androidx.compose.runtime.Composable
private fun WidgetProbe(memories: com.mori.memorymap.feature.memory.MemoryRepository) {
    val all by memories.memories.collectAsState()
    val list = all.orEmpty()
    val zone = java.time.ZoneId.systemDefault()
    val pick = com.mori.memorymap.feature.plus.widget.widgetPick(list, java.time.LocalDate.now(zone), zone)
    val photo = pick?.let { memories.photo(it.memory) }?.let { com.mori.memorymap.feature.plus.widget.MemoryWidget.photoFor(it) }
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()
        .background(androidx.compose.ui.graphics.Color(0xFF8FA3B8)),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
        for ((w, h, withPick) in listOf(Triple(170, 170, true), Triple(340, 170, true), Triple(170, 170, false))) {
            androidx.compose.ui.viewinterop.AndroidView(factory = { ctx ->
                val views = com.mori.memorymap.feature.plus.widget.MemoryWidget.views(ctx, if (withPick) pick else null,
                    if (withPick) photo else null, if (withPick) 12 else 0)
                android.widget.FrameLayout(ctx).also { frame -> frame.addView(views.apply(ctx, frame)) }
            }, modifier = androidx.compose.ui.Modifier.padding(top = 24.dp).size(w.dp, h.dp))
        }
    }
}

/** Made-up days for "Chuyến đi tự động": home in Ho Chi Minh City, a Da Lat–Nha Trang trip and a Ha Noi–Ha Long one. */
private class TripMemories(private val base: PaintedMemories) : com.mori.memorymap.feature.memory.MemoryRepository {
    private fun at(day: Int, hour: Int) = 1_760_000_000_000L + day * 86_400_000L + hour * 3_600_000L
    private fun m(id: String, day: Int, hour: Int, photo: Int, lat: Double, lon: Double, place: String) =
        com.mori.memorymap.feature.memory.Memory(id, at(day, hour), "g$photo.jpg",
            location = com.mori.memorymap.feature.memory.MemoryLocation(lat, lon, 5f), placeName = place)
    override val memories = kotlinx.coroutines.flow.MutableStateFlow<List<com.mori.memorymap.feature.memory.Memory>?>(buildList {
        for (d in listOf(1, 3, 4, 12, 14, 15, 30, 32, 33)) add(m("home$d", d, 9, 0, 10.7769, 106.7009, "Phường Bến Nghé, Thành phố Hồ Chí Minh"))
        add(m("dl1", 6, 10, 1, 11.9404, 108.4583, "Phường 1, Thành phố Đà Lạt"))
        add(m("dl2", 6, 17, 6, 11.9500, 108.4400, "Phường 3, Thành phố Đà Lạt"))
        add(m("dl3", 7, 8, 1, 11.9300, 108.4700, "Phường 10, Thành phố Đà Lạt"))
        add(m("nt1", 8, 15, 6, 12.2388, 109.1967, "Phường Lộc Thọ, Thành phố Nha Trang"))
        add(m("hn1", 20, 9, 2, 21.0278, 105.8342, "Phường Hàng Trống, Thành phố Hà Nội"))
        add(m("hl1", 21, 11, 7, 20.9599, 107.0425, "Phường Bãi Cháy, Thành phố Hạ Long"))
        add(m("hl2", 21, 18, 4, 20.9100, 107.1800, "Vịnh Hạ Long, Quảng Ninh"))
    })
    override val saved = kotlinx.coroutines.flow.MutableSharedFlow<com.mori.memorymap.feature.memory.Memory>()
    override suspend fun save(draft: com.mori.memorymap.feature.memory.MemoryDraft) =
        com.mori.memorymap.feature.memory.MemorySaveResult.NotAvailable
    override fun photo(memory: com.mori.memorymap.feature.memory.Memory): java.io.File? {
        base.memories.value // the painted photos are made when the base list is built
        return base.photo(memory)
    }
}

package com.mori.memorymap.feature.qa

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.mori.memorymap.feature.auth.*
import com.mori.memorymap.feature.cloud.*
import com.mori.memorymap.feature.friends.*
import com.mori.memorymap.feature.gallery.*
import com.mori.memorymap.feature.memory.*
import com.mori.memorymap.feature.settings.AppearanceStore
import com.mori.memorymap.feature.profile.ProfileExtrasStore
import com.mori.memorymap.feature.streak.StreakDayStore
import com.mori.memorymap.feature.streak.ReminderStore
import com.mori.memorymap.feature.streak.StreakServices
import com.mori.memorymap.navigation.MoriHostEnvironment
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/** All local app stores below the test root; system intents are observed without opening another app. */
class QaFileContext(base: Context, val root: File) : ContextWrapper(base) {
    var externalActions = 0
    override fun getApplicationContext(): Context = this
    override fun getFilesDir(): File = File(root, "files")
    override fun getCacheDir(): File = File(root, "cache")
    override fun getDir(name: String, mode: Int): File = File(root, "app-$name").also { it.mkdirs() }
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        baseContext.getSharedPreferences("ui20-qa-$name", mode)
    override fun startActivity(intent: Intent) { externalActions++ }
    override fun startActivity(intent: Intent, options: android.os.Bundle?) { externalActions++ }
    override fun checkSelfPermission(permission: String): Int = when (permission) {
        Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        Manifest.permission.READ_EXTERNAL_STORAGE -> PackageManager.PERMISSION_GRANTED
        Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_MEDIA_LOCATION -> PackageManager.PERMISSION_DENIED
        else -> super.checkSelfPermission(permission)
    }
}

data class QaReadiness(val starting: Boolean = false, val ready: Boolean = false, val failureClass: String? = null)

/** Real app repositories against two named Emulator SDK sessions; default owner Auth is never signed in/out. */
class Ui20QaSession(application: Application) : AndroidViewModel(application) {
    val root = File(application.cacheDir, "shared/ui20-runtime")
    val context = QaFileContext(application, root)
    private val mutable = MutableStateFlow(QaReadiness())
    val state = mutable.asStateFlow()
    lateinit var auth: AuthRepository
    lateinit var cloud: CloudServices
    lateinit var local: MemoryStores
    lateinit var appearance: AppearanceStore
    lateinit var environment: MoriHostEnvironment
    lateinit var peer: FriendsRepository
    lateinit var authA: FirebaseAuth
    lateinit var authB: FirebaseAuth
    var pairId: String? = null; private set
    var firstMemoryId: String? = null; private set
    var sharedId: String? = null; private set
    private val backendWork = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        if (mutable.value.starting || mutable.value.ready) return
        mutable.value = QaReadiness(starting = true)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { prepare() }
                mutable.value = QaReadiness(ready = true)
            } catch (failure: CancellationException) { throw failure
            } catch (failure: Exception) {
                val code = when (failure) {
                    is com.google.firebase.auth.FirebaseAuthException -> failure.errorCode
                    is com.google.firebase.firestore.FirebaseFirestoreException -> failure.code.name
                    else -> ""
                }
                val source = failure.stackTrace.firstOrNull { it.className.startsWith("com.mori.memorymap") }
                mutable.value = QaReadiness(failureClass = failure.javaClass.simpleName +
                    (if (code.isEmpty()) "" else ":$code") + (source?.let { " ${it.fileName}:${it.lineNumber}" } ?: ""))
            }
        }
    }

    private suspend fun prepare() {
        val application = getApplication<Application>()
        check(QaFirebaseApps.isolated(application))
        check(listOf("debug-auth-emulator", "debug-firestore-emulator").all { File(application.filesDir, it).readText().trim() == "localhost" })
        root.mkdirs()
        context.filesDir.mkdirs(); context.cacheDir.mkdirs()
        val original = File(root, "owner-appearance")
        if (!original.exists()) original.writeText(runCatching {
            File(application.filesDir, AppearanceStore.FILE_NAME).readText()
        }.getOrDefault("System"))
        appearance = AppearanceStore(File(context.filesDir, "appearance"))
        val captures = CaptureStore(File(context.cacheDir, "capture"))
        val memories = LocalMemoryRepository(File(context.filesDir, "memories"), captures)
        memories.load()
        val pictures = File(context.cacheDir, "synthetic").also { it.mkdirs() }
        val files = (0..7).map { index -> File(pictures, "test-$index.jpg").also { file ->
            if (!file.exists()) {
                val bitmap = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.rgb(220 - index * 12, 170 + index * 7, 130 + index * 9))
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 60f }
                canvas.drawText("UI20 ${index + 1}", 80f, 400f, paint)
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it)) }
                bitmap.recycle()
            }
        } }
        if (memories.memories.value.orEmpty().isEmpty()) {
            val today = LocalDate.now()
            repeat(36) { i ->
                val at = today.minusDays(i.toLong() * 10).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val sources = files.take(if (i == 0) 5 else 1).map { file -> ImportSource("${i}-${file.name}") { file.inputStream() } }
                check(memories.import(ImportDraft(sources, at, "Ký ức kiểm ${i + 1}", note = "Dữ liệu tổng hợp UI20")) is ImportResult.Saved)
            }
        }
        firstMemoryId = memories.memories.value.orEmpty().firstOrNull()?.id
        val consent = object : PlaceNameConsentStore {
            override fun get() = PlaceNameConsent.Denied
            override fun set(consent: PlaceNameConsent) = Unit
        }
        val places = PlaceNamer(memories, PlaceNameSource { _, _ -> null }, backendWork, store = consent)
        local = MemoryStores(memories, captures, places)
        val appA = QaFirebaseApps.app(context, "ui20-person-a")
        val appB = QaFirebaseApps.app(context, "ui20-person-b")
        authA = FirebaseAuth.getInstance(appA); authB = FirebaseAuth.getInstance(appB)
        if (!File(root, "social-seeded").exists()) {
            authA.signOut(); authB.signOut()
        }
        for ((sdk, name) in listOf(authA to "UI20 kiểm", authB to "Bạn kiểm UI20")) {
            if (sdk.currentUser == null) {
                // Generated only in memory, passed once to the Emulator, never printed, placed in UI or reports.
                sdk.createUserWithEmailAndPassword("${UUID.randomUUID()}@example.invalid", UUID.randomUUID().toString()+"Aa7!").await()
            }
            File(root, "owned-test-ids").appendText(checkNotNull(sdk.currentUser).uid + "\n")
            sdk.currentUser!!.updateProfile(com.google.firebase.auth.UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
        }
        val dbA = FirebaseFirestore.getInstance(appA); val dbB = FirebaseFirestore.getInstance(appB)
        val trace = CloudLocalState(File(context.filesDir, "cloud"))
        val uid = { authA.currentUser?.uid }
        val friends = FirestoreFriendsRepository(uid, { "UI20 kiểm" }, trace::markUsed, firestore = { dbA })
        peer = FirestoreFriendsRepository({ authB.currentUser?.uid }, { "Bạn kiểm UI20" }, {}, firestore = { dbB })
        pairId = pairOf(checkNotNull(authA.currentUser).uid, checkNotNull(authB.currentUser).uid)
        if (!File(root, "social-seeded").exists()) {
            val invite = friends.createInvite() as FriendsResult.Ok<Invite>
            check(peer.redeem(invite.value.code) is RedeemResult.Sent)
            check(friends.accept(checkNotNull(pairId)) is FriendsResult.Ok)
            val target = (peer.overview() as FriendsResult.Ok<FriendsOverview>).value.friends.first()
            check(peer.share(target, ShareDraft("ui20-shared", "Ký ức kiểm được chia sẻ", "Dữ liệu tổng hợp", System.currentTimeMillis(), null,
                null, null, thumbnail = files.first().readBytes().takeIf { it.size <= MAX_THUMBNAIL_BYTES })) is FriendsResult.Ok)
            File(root, "social-seeded").writeText("seeded")
        }
        sharedId = (friends.overview() as? FriendsResult.Ok<FriendsOverview>)?.value?.received?.firstOrNull()?.id
        val sync = CloudSync(memories, { FirestoreCloudMemoryStore { dbA } }, trace, uid, backendWork).also { it.start() }
        cloud = CloudServices(sync, trace, uid, FirestoreCloudAccountData(FirestoreCloudMemoryStore { dbA }, { dbA }), friends,
            ShareRevocations(File(context.filesDir, "revocations"), friends, { true }), backendWork,
            chat = FirestoreChatRepository(uid, { dbA }), safety = FirestoreSocialSafetyRepository(uid, trace::markUsed, { dbA }))
        val realAuth = FirebaseAuthRepository(FirebaseAuthGateway(authA), GoogleIdTokenSource { throw AuthGatewayException("credential-cancelled") })
        auth = object : AuthRepository by realAuth {
            // SDK sessions are real Emulator sessions; account UI never exposes the generated test address.
            override suspend fun account(): AuthAccount? = realAuth.account()?.copy(email = null)
        }
        val library = object : PhotoLibrary {
            override suspend fun page(offset: Int, limit: Int): List<LibraryPhoto> = files.mapIndexed { i, file ->
                LibraryPhoto(i.toLong(), FileProvider.getUriForFile(application, application.packageName+".share", file).toString(),
                    System.currentTimeMillis() - i * 86_400_000L, "image/jpeg")
            }.drop(offset).take(limit)
            override suspend fun facts(photo: LibraryPhoto, withLocation: Boolean) = PhotoFacts(photo.takenAtMillis, null)
            override fun source(photo: LibraryPhoto) = ImportSource(photo.uri) { files[photo.id.toInt()].inputStream() }
            override fun thumbnail(photo: LibraryPhoto, px: Int) =
                com.mori.memorymap.feature.capture.decodeSampled(files[photo.id.toInt()], px)
        }
        val profile = ProfileExtrasStore(File(context.filesDir, "profile")).also { it.load() }
        val streak = StreakServices(StreakDayStore(File(context.filesDir, StreakDayStore.RELATIVE_PATH)).also { it.load() },
            ReminderStore(File(context.filesDir, "streak/reminders")), {}, { false },
            { pair -> StreakDayStore(File(context.filesDir, "streak/chat-$pair.log")).also { it.load() } })
        environment = MoriHostEnvironment({ cloud }, { local }, { appearance }, { streak }, { profile }, library)
    }

    override fun onCleared() { backendWork.cancel(); super.onCleared() }
}

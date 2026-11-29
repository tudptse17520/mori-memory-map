package com.mori.memorymap.audit

import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.cloud.*
import com.mori.memorymap.feature.friends.*
import com.mori.memorymap.feature.memory.*
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Audit reproducers. Expected behavior follows the current contracts; production is intentionally unchanged. */
class AuditRegressionTest {
    private val root = Files.createTempDirectory("mori-audit-regression").toFile()
    private val captures = CaptureStore(File(root, "captures"))
    private val memories = LocalMemoryRepository(File(root, "memories"), captures, io = Dispatchers.Unconfined)
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val drafts = object : DraftStore {
        private val values = mutableMapOf<String, String>()
        override fun get(field: String) = values[field]
        override fun set(field: String, value: String) { values[field] = value }
    }

    @After
    fun cleanup() {
        work.cancel()
        root.deleteRecursively()
    }

    @Test
    fun videoSaveMustNotQualifyForPhotoStreak() = runBlocking {
        memories.load()
        val clip = captures.newVideoFile().apply { writeText("synthetic clip bytes") }
        val poster = captures.posterFor(clip).apply { writeText("synthetic poster bytes") }
        var photoQualifications = 0
        // This is the callback wired to photo.recordCapture by both production preview/editor host branches.
        val vm = MemoryComposerViewModel(poster.name, captures, memories, drafts, work,
            onCaptureSaved = { photoQualifications++ }, clipLength = { 4_200L })
        vm.save(withDetails = false)
        assertNotNull(vm.state.value.saved?.videoFile)
        assertEquals("UI20.F and state contract exclude video from Photo Streak", 0, photoQualifications)
    }

    @Test
    fun addToMemoryMustNotAcknowledgeAVideoAsOnlyItsPoster() = runBlocking {
        memories.load()
        val first = captures.newFile().apply { writeText("existing photo") }
        val target = (memories.save(MemoryDraft(first.name, 1L)) as MemorySaveResult.Saved).memory
        val clip = captures.newVideoFile().apply { writeText("synthetic clip bytes") }
        val poster = captures.posterFor(clip).apply { writeText("synthetic poster bytes") }
        // Until a complete video append is supported, a safe rejection must retain the draft for another action.
        val accepted = memories.addPhoto(target.id, poster.name)
        val updated = memories.memories.value!!.single()
        val videoPreserved = memories.video(updated)?.readText() == "synthetic clip bytes"
        assertFalse("do not show success for an append that loses the actual clip", accepted && !videoPreserved)
        if (!accepted) {
            assertNotNull(captures.existing(poster.name))
            assertNotNull(captures.videoFor(poster.name))
        }
    }

    @Test
    fun chatAcknowledgementMustRetainTextTypedAfterSendStarted() = runBlocking {
        val acknowledgement = CompletableDeferred<FriendsResult<Unit>>()
        val chat = object : ChatRepository {
            override fun messages(pairId: String, limit: Long) = flowOf<ChatFeed>(ChatFeed.Ready(emptyList()))
            override suspend fun send(pairId: String, text: String): FriendsResult<Unit> = acknowledgement.await()
        }
        val people = object : FriendsRepository {
            override suspend fun overview() = FriendsResult.Ok(FriendsOverview())
            override suspend fun createInvite() = error("unused")
            override suspend fun redeem(input: String) = error("unused")
            override suspend fun accept(pairId: String) = error("unused")
            override suspend fun remove(pairId: String) = error("unused")
            override suspend fun share(friend: Friend, draft: ShareDraft) = error("unused")
            override suspend fun revoke(shareId: String) = error("unused")
            override suspend fun setHidden(shareId: String, hidden: Boolean) = error("unused")
            override suspend fun revokeSharesOf(memoryId: String) = error("unused")
        }
        val vm = ChatViewModel(chat, people, "audit_a_b", scope = work)
        vm.draft.edit { append("First message") }
        vm.send()
        vm.draft.edit { replace(0, length, "Next unsent message") }
        acknowledgement.complete(FriendsResult.Ok(Unit))
        assertEquals("the composer remains editable while sending", "Next unsent message", vm.draft.text.toString())
    }

    @Test
    fun aLateCloudReadMustNotPopulateTheDeviceAfterAccountSwitch() = runBlocking {
        File(root, "memories").mkdirs()
        memories.load()
        var currentAccount: String? = "audit_a"
        val readStarted = CompletableDeferred<Unit>()
        val response = CompletableDeferred<List<CloudMemory>>()
        val cloud = object : CloudMemoryStore {
            override suspend fun list(uid: String): List<CloudMemory> {
                readStarted.complete(Unit)
                return response.await()
            }
            override suspend fun put(uid: String, memory: CloudMemory) = error("no local upload expected")
            override suspend fun delete(uid: String, id: String) = error("no deletion expected")
            override suspend fun deleteAll(uid: String) = error("no deletion expected")
        }
        val local = CloudLocalState(File(root, "cloud"))
        val sync = CloudSync(memories, { cloud }, local, { currentAccount }, work)
        sync.setEnabled(true)
        val pass = work.async { sync.syncOnce() }
        readStarted.await()
        currentAccount = "audit_b"
        response.complete(listOf(Memory("private_a", 1L, "private_a.jpg", title = "Synthetic A-only metadata").toCloud()))
        pass.await()
        assertFalse("A's late response must not enter the shared local store in B's session",
            memories.memories.value.orEmpty().any { it.id == "private_a" })
    }
}

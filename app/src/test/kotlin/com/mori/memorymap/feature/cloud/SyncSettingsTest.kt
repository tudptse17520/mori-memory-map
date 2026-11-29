package com.mori.memorymap.feature.cloud

import com.mori.memorymap.R
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI16 D1/D2: the sync screen's state and texts, and the cloud cleanup before account deletion. */
class SyncSettingsTest {
    private val dir: File = Files.createTempDirectory("mori-sync-settings").toFile()
    private val module = File(System.getProperty("user.dir"))

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private class Control(var signedIn: Boolean = true) : CloudSyncControl {
        var on = false
        override val status = MutableStateFlow<SyncStatus>(SyncStatus.Off)
        override fun isEnabled() = on && signedIn
        override fun setEnabled(on: Boolean): Boolean {
            if (!signedIn) return false
            this.on = on
            status.value = if (on) SyncStatus.Syncing else SyncStatus.Off
            return true
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun offByDefaultOnOnlyByTheUserAndRefusedWithoutASession() {
        val control = Control()
        val vm = SyncSettingsViewModel(control, scope)
        assertEquals(SyncSettingsUiState(enabled = false, status = SyncStatus.Off), vm.state.value)
        vm.setEnabled(true)
        assertTrue(vm.state.value.enabled)
        assertEquals(SyncStatus.Syncing, vm.state.value.status)
        vm.setEnabled(false)
        assertFalse(vm.state.value.enabled)
        val guest = SyncSettingsViewModel(Control(signedIn = false), scope)
        guest.setEnabled(true)
        assertFalse(guest.state.value.enabled)
        assertTrue(guest.state.value.refused)
    }

    @Test
    fun theStatusLineSaysWhatHappened() {
        assertEquals(R.string.sync_status_off, syncStatusText(SyncStatus.Off))
        assertEquals(R.string.sync_status_syncing, syncStatusText(SyncStatus.Syncing))
        assertEquals(R.string.sync_status_synced, syncStatusText(SyncStatus.Synced(1)))
        assertEquals(R.string.sync_status_waiting, syncStatusText(SyncStatus.Waiting(CloudFailure.Offline, 5_000)))
        assertEquals(R.string.sync_status_denied, syncStatusText(SyncStatus.Waiting(CloudFailure.PermissionDenied, 0)))
        assertEquals(R.string.sync_status_failed, syncStatusText(SyncStatus.Waiting(CloudFailure.Other, 0)))
        // What the screen promises, checked against strings.xml: metadata only, no photo, only the account owner.
        val strings = File(module, "src/main/res/values/strings.xml").readText()
        assertTrue(strings.contains("vị trí làm tròn khoảng 1 km và số ảnh. Ảnh không rời máy."))
        assertTrue(strings.contains("<string name=\"sync_who_body\">Chỉ bạn, khi đăng nhập tài khoản này.</string>"))
        assertTrue(strings.contains("<string name=\"sync_status_off\">Tắt</string>"))
    }

    private class Data(var fail: Boolean = false) : CloudAccountData {
        val deleted = mutableListOf<String>()
        override suspend fun deleteAll(uid: String) {
            if (fail) throw CloudStoreException(CloudFailure.Offline)
            deleted += uid
        }
    }

    @Test
    fun accountDeletionCleansTheCloudFirst() = runBlocking {
        val local = CloudLocalState(File(dir, "cloud"))
        val control = Control()
        val data = Data()
        // No account: nothing to clean.
        assertTrue(cleanCloudBeforeAccountDeletion(null, local, control, data))
        assertEquals(emptyList<String>(), data.deleted)
        // UI21 B13: an account this device never marked as using the cloud is still cleaned (its profile and signals,
        // and whatever another device wrote). Before the fix nothing was deleted and the documents outlived the account.
        assertTrue(cleanCloudBeforeAccountDeletion("uidN", local, control, data))
        assertEquals(listOf("uidN"), data.deleted)
        data.deleted.clear()
        // Used (sync on): sync stops, everything is deleted, nothing of the account is kept here.
        local.setEnabled("uidA", true)
        control.setEnabled(true)
        assertTrue(cleanCloudBeforeAccountDeletion("uidA", local, control, data))
        assertEquals(listOf("uidA"), data.deleted)
        assertFalse(control.isEnabled())
        assertFalse(local.wasUsed("uidA"))
        // Friends only (marked used) and the deletion fails: false (the account stays) and sync is as it was.
        local.markUsed("uidB")
        control.setEnabled(true)
        assertFalse(cleanCloudBeforeAccountDeletion("uidB", local, control, Data(fail = true)))
        assertTrue(control.isEnabled())
        assertTrue(local.wasUsed("uidB"))
    }
}

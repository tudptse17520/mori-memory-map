package com.mori.memorymap.feature.settings

import com.mori.memorymap.feature.auth.AuthAccount
import com.mori.memorymap.feature.auth.AuthRepository
import com.mori.memorymap.feature.auth.AuthResult
import com.mori.memorymap.navigation.AppNavigator
import com.mori.memorymap.navigation.AppRoute
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI14 C: Support 45 Settings rows, their real lines and who can reach the screen. */
class SettingsTest {
    @Test
    fun theRowsFollowFigmaOrderAndReactions() {
        assertEquals(listOf("Account", "Sync", "Appearance", "Notifications", "AutoFind", "Location", "PlaceNames", "Import", "Privacy", "Storage",
            "Help", "About"), SettingsRow.entries.map { it.name })
        val targets = SettingsRow.entries.associateWith { it.target }
        assertEquals(SettingsTarget.Import, targets[SettingsRow.Import])
        assertEquals(SettingsTarget.Appearance, targets[SettingsRow.Appearance])
        assertEquals(SettingsTarget.Reminders, targets[SettingsRow.Notifications])
        assertEquals(SettingsTarget.Permissions, targets[SettingsRow.Location])
        assertEquals(SettingsTarget.Privacy, targets[SettingsRow.Privacy])
        assertEquals(SettingsTarget.Sync, targets[SettingsRow.Sync]) // UI16 D1 (inferred row)
        assertEquals(SettingsTarget.Help, targets[SettingsRow.Help]) // UI20 5: Support / Help + FAQ
        assertEquals(SettingsTarget.About, targets[SettingsRow.About])
        for (row in listOf(SettingsRow.Account, SettingsRow.PlaceNames, SettingsRow.AutoFind, SettingsRow.Storage)) {
            assertEquals(row.name, SettingsTarget.None, targets[row])
        }
    }

    @Test
    fun storageIsTheRealSizeWrittenLikeFigma() {
        val dir = Files.createTempDirectory("mori-settings").toFile()
        try {
            assertEquals(0, directorySize(File(dir, "missing")))
            File(dir, "photos").mkdirs()
            File(dir, "photos/a.jpg").writeBytes(ByteArray(1500))
            File(dir, "index.json").writeBytes(ByteArray(548))
            assertEquals(2048, directorySize(dir))
        } finally {
            dir.deleteRecursively()
        }
        assertEquals("512 B", formatStorage(512))
        assertEquals("2.0 KB", formatStorage(2048))
        assertEquals("2.4 GB", formatStorage((2.4 * 1024 * 1024 * 1024).toLong()))
        assertEquals("1.5 MB", formatStorage(1_572_864))
    }

    private class Auth(val account: AuthAccount?) : AuthRepository {
        var signedOut = false
        override suspend fun register(name: String, email: String, password: CharSequence) = AuthResult.Success
        override suspend fun signIn(email: String, password: CharSequence) = AuthResult.Success
        override suspend fun signInWithGoogle() = AuthResult.Success
        override suspend fun requestPasswordReset(email: String) = AuthResult.Success
        override fun hasActiveSession() = account != null && !signedOut
        override suspend fun account() = account
        override fun signOut() { signedOut = true }
    }

    @Test
    fun theViewModelShowsTheAccountTheSizeAndTheVersionAndSignsOut() {
        val dir = Files.createTempDirectory("mori-settings").toFile()
        try {
            File(dir, "index.json").writeBytes(ByteArray(10))
            val auth = Auth(AuthAccount("Mori", "mori.test@example.com"))
            val vm = SettingsViewModel(auth, dir, "0.1.0", CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                io = Dispatchers.Unconfined)
            assertEquals("mori.test@example.com", vm.state.value.email)
            assertEquals(10L, vm.state.value.storageBytes)
            assertEquals("0.1.0", vm.state.value.version)
            vm.signOut()
            assertTrue(auth.signedOut)
            assertTrue(vm.state.value.signedOut)
            val noEmail = SettingsViewModel(Auth(AuthAccount("Mori", null)), dir, "0.1.0",
                CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), io = Dispatchers.Unconfined)
            assertNull(noEmail.state.value.email)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aGuestNeverReachesSettings() {
        assertTrue(AppRoute.Settings.implemented)
        assertTrue(AppRoute.Settings.requiresSession)
        // A saved stack with Settings is not restored without a live session (it starts over at Onboarding).
        val restored = AppNavigator.decode(listOf("MemoryMap", "Profile", "Settings"), sessionActive = false)
        assertEquals(listOf(AppRoute.Onboarding), restored.stack.map { it.route })
        val signedIn = AppNavigator.decode(listOf("MemoryMap", "Profile", "Settings"), sessionActive = true)
        assertEquals(AppRoute.Settings, signedIn.top.route)
        // The guest's "Cá nhân" tab leads to Login, never Profile (so never to Settings).
        assertEquals(AppRoute.Login, AppNavigator.profileEntry(sessionActive = false))
    }
}

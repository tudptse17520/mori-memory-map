package com.mori.memorymap.feature.profile

import com.mori.memorymap.feature.auth.AuthAccount
import com.mori.memorymap.feature.auth.AuthRepository
import com.mori.memorymap.feature.auth.AuthResult
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val joined = LocalDate.of(2026, 10, 28).atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun theHeaderShowsOnlyWhatTheProviderHas() {
        assertEquals(ProfileHeader("TT", "Tên Kiểm Thử", "t@example.com", 2026),
            profileHeaderOf(AuthAccount("  Tên Kiểm Thử ", "t@example.com", joined), zone))
        assertEquals(ProfileHeader("MA", "Mai", "m@example.com", null), profileHeaderOf(AuthAccount("Mai", "m@example.com"), zone))
        // No display name (e.g. the name update failed): the email is the name, shown once, no invented name.
        assertEquals(ProfileHeader("A", "a@example.com", null, 2026), profileHeaderOf(AuthAccount(null, "a@example.com", joined), zone))
        assertEquals(ProfileHeader("", "", null, null), profileHeaderOf(AuthAccount(" ", null), zone))
    }

    private class FakeRepository(var session: Boolean) : AuthRepository {
        var signedOut = 0
        override suspend fun register(name: String, email: String, password: CharSequence) = AuthResult.Success
        override suspend fun signIn(email: String, password: CharSequence) = AuthResult.Success
        override suspend fun signInWithGoogle() = AuthResult.Success
        override suspend fun requestPasswordReset(email: String) = AuthResult.Success
        override fun hasActiveSession() = session
        override suspend fun account() = if (session) AuthAccount("Mai", "m@example.com") else null
        override fun signOut() {
            signedOut++
            session = false
        }
    }

    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private suspend fun until(condition: () -> Boolean) = withTimeout(2_000) { while (!condition()) delay(5) }

    @Test
    fun aSessionShowsTheRealAccountAndSignOutEndsIt() = runBlocking {
        val repository = FakeRepository(session = true)
        val viewModel = ProfileViewModel(repository, scope())
        until { viewModel.state.value is ProfileState.Ready }
        assertEquals("Mai", (viewModel.state.value as ProfileState.Ready).header.name)
        viewModel.signOut()
        assertEquals(ProfileState.SignedOut, viewModel.state.value)
        assertEquals(1, repository.signedOut)
        assertFalse(repository.hasActiveSession())
        assertNull(repository.account())
    }

    @Test
    fun withoutASessionTheProfileShowsNothingAndLeaves() = runBlocking {
        val viewModel = ProfileViewModel(FakeRepository(session = false), scope())
        until { viewModel.state.value != ProfileState.Loading }
        assertEquals(ProfileState.SignedOut, viewModel.state.value)
    }
}

package com.mori.memorymap.feature.profile

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import com.mori.memorymap.feature.auth.AuthAccount
import com.mori.memorymap.feature.auth.AuthError
import com.mori.memorymap.feature.auth.AuthGateway
import com.mori.memorymap.feature.auth.AuthGatewayException
import com.mori.memorymap.feature.auth.FirebaseAuthRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI08 C2: Profile → "Xoá tài khoản" → Confirm → Verify → provider, on the real repository and a fake provider. */
class DeleteAccountTest {
    /** Provider double: one signed-in account, scripted failures per operation, an optional gate on deletion. */
    private class FakeGateway(var user: AuthAccount?) : AuthGateway {
        val fail = mutableMapOf<String, String>()
        val calls = mutableListOf<String>()
        var gate: CompletableDeferred<Unit>? = null
        override val hasUser get() = user != null
        override val sessionUid get() = user?.let { "account" }
        override val account get() = user

        private suspend fun op(name: String) {
            calls += name
            fail[name]?.let { throw AuthGatewayException(it) }
        }

        override suspend fun createUser(email: String, password: String) = Unit
        override suspend fun updateDisplayName(name: String) = Unit
        override suspend fun signIn(email: String, password: String) = Unit
        override suspend fun signInWithGoogleIdToken(idToken: String) = false
        override suspend fun sendPasswordReset(email: String) = Unit
        override suspend fun reload() = Unit
        override suspend fun reauthenticateWithPassword(password: String) = op("reauth:$password")
        override suspend fun reauthenticateWithGoogleIdToken(idToken: String) = op("reauthGoogle")
        override suspend fun deleteUser() {
            op("delete")
            gate?.await()
            user = null
        }

        override fun signOut() {
            user = null
        }
    }

    private val mai = AuthAccount("Mai", "m@example.com", hasPassword = true)
    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private suspend fun until(condition: () -> Boolean) = withTimeout(2_000) { while (!condition()) delay(5) }

    private suspend fun verifyStep(gateway: FakeGateway, scope: CoroutineScope = scope()): ProfileViewModel {
        val viewModel = ProfileViewModel(FirebaseAuthRepository(gateway, { "token" }), scope)
        until { viewModel.state.value is ProfileState.Ready }
        viewModel.startDeletion()
        until { viewModel.deletion.value.step == DeletionStep.Confirm }
        viewModel.continueDeletion()
        until { viewModel.deletion.value.step == DeletionStep.Verify }
        return viewModel
    }

    @Test
    fun theRightPasswordDeletesTheAccountAndLeavesForTheGuestMap() = runBlocking {
        val gateway = FakeGateway(mai)
        val viewModel = verifyStep(gateway)
        assertTrue(viewModel.deletion.value.hasPassword)
        assertFalse("an empty password is not sent", viewModel.confirmDeletion())
        viewModel.deletionPassword.setTextAndPlaceCursorAtEnd("pw-1")
        assertTrue(viewModel.confirmDeletion())
        until { viewModel.state.value == ProfileState.SignedOut }
        assertEquals(listOf("reauth:pw-1", "delete"), gateway.calls)
        assertFalse(gateway.hasUser)
        assertEquals("the password is not kept", "", viewModel.deletionPassword.text.toString())
        until { viewModel.deletion.value.step == DeletionStep.Closed }
    }

    @Test
    fun failuresKeepTheSessionAndSayWhy() = runBlocking {
        val cases = listOf("reauth:bad" to ("wrong-password" to AuthError.InvalidCredentials),
            "delete" to ("requires-recent-login" to AuthError.RecentLoginRequired),
            "reauth:pw" to ("network-request-failed" to AuthError.Network))
        for ((operation, failure) in cases) {
            val gateway = FakeGateway(mai).apply { fail[operation] = failure.first }
            val viewModel = verifyStep(gateway)
            viewModel.deletionPassword.setTextAndPlaceCursorAtEnd(operation.substringAfter("reauth:", "pw"))
            viewModel.confirmDeletion()
            until { viewModel.deletion.value.submit.error != null }
            assertEquals(operation, failure.second, viewModel.deletion.value.submit.error)
            assertTrue(operation, gateway.hasUser)
            assertTrue(operation, viewModel.state.value is ProfileState.Ready)
            assertEquals("the dialog stays for another try", DeletionStep.Verify, viewModel.deletion.value.step)
        }
    }

    @Test
    fun aDoubleTapSendsOneRequestAndTheDialogCannotCloseWhileDeleting() = runBlocking {
        val gateway = FakeGateway(mai).apply { gate = CompletableDeferred() }
        val viewModel = verifyStep(gateway)
        viewModel.deletionPassword.setTextAndPlaceCursorAtEnd("pw-1")
        assertTrue(viewModel.confirmDeletion())
        assertFalse("second tap refused", viewModel.confirmDeletion())
        until { "delete" in gateway.calls && viewModel.deletion.value.submit.submitting }
        viewModel.dismissDeletion()
        delay(50)
        assertEquals(DeletionStep.Verify, viewModel.deletion.value.step)
        assertTrue(viewModel.deletion.value.submit.submitting)
        gateway.gate!!.complete(Unit)
        until { viewModel.state.value == ProfileState.SignedOut }
        assertEquals(1, gateway.calls.count { it == "delete" })
    }

    @Test
    fun aLateResultAfterTheScreenIsGoneIsDropped() = runBlocking {
        val gateway = FakeGateway(mai).apply { gate = CompletableDeferred() }
        val scope = scope()
        val viewModel = verifyStep(gateway, scope)
        viewModel.deletionPassword.setTextAndPlaceCursorAtEnd("pw-1")
        viewModel.confirmDeletion()
        until { "delete" in gateway.calls && viewModel.deletion.value.submit.submitting }
        scope.cancel() // the Profile entry was removed (ViewModel cleared)
        gateway.gate!!.complete(Unit)
        delay(50)
        assertTrue("no state change after the entry is gone", viewModel.state.value is ProfileState.Ready)
        assertTrue(viewModel.deletion.value.submit.submitting)
    }

    @Test
    fun aGoogleAccountConfirmsWithGoogleAndCancellingTheDialogSendsNothing() = runBlocking {
        val gateway = FakeGateway(AuthAccount("G", "g@example.com", hasPassword = false))
        val viewModel = verifyStep(gateway)
        assertFalse(viewModel.deletion.value.hasPassword)
        viewModel.dismissDeletion()
        until { viewModel.deletion.value.step == DeletionStep.Closed }
        assertEquals(emptyList<String>(), gateway.calls)
        viewModel.startDeletion()
        viewModel.continueDeletion()
        assertTrue(viewModel.confirmDeletion())
        until { viewModel.state.value == ProfileState.SignedOut }
        assertEquals(listOf("reauthGoogle", "delete"), gateway.calls)
    }

    @Test
    fun aSessionTheProviderRejectsDuringDeletionEndsLocally() = runBlocking {
        val gateway = FakeGateway(mai).apply { fail["reauth:pw"] = "user-disabled" }
        val viewModel = verifyStep(gateway)
        viewModel.deletionPassword.setTextAndPlaceCursorAtEnd("pw")
        viewModel.confirmDeletion()
        until { viewModel.state.value == ProfileState.SignedOut }
        assertFalse(gateway.hasUser)
    }
}

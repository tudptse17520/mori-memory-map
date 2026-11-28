package com.mori.memorymap.feature.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseAuthRepositoryTest {
    /** Provider double: a session store plus scripted failures per operation (normalized codes). */
    private class FakeGateway : AuthGateway {
        var user: AuthAccount? = null
        val fail = mutableMapOf<String, String>()
        var nameFailures = 0
        var gate: CompletableDeferred<Unit>? = null
        var retainAccountOnCreate = false
        val calls = mutableListOf<String>()
        override val hasUser get() = user != null
        override val sessionUid get() = user?.email
        override val account get() = user

        private suspend fun op(name: String) {
            calls += name
            gate?.await()
            fail[name]?.let { throw AuthGatewayException(it) }
        }

        override suspend fun createUser(email: String, password: String) {
            op("create")
            if (!retainAccountOnCreate) user = AuthAccount(null, email)
        }

        override suspend fun updateDisplayName(name: String) {
            calls += "name"
            if (nameFailures > 0) { nameFailures--; throw AuthGatewayException("network-request-failed") }
            user = user?.copy(displayName = name)
        }

        override suspend fun signIn(email: String, password: String) {
            op("signIn"); user = AuthAccount("Mai", email)
        }

        override suspend fun signInWithGoogleIdToken(idToken: String): Boolean {
            op("google:$idToken"); user = AuthAccount("G", "g@example.com")
            return false
        }

        override suspend fun sendPasswordReset(email: String) = op("reset")
        override suspend fun reload() = op("reload")
        override suspend fun reauthenticateWithPassword(password: String) = op("reauth:$password")
        override suspend fun reauthenticateWithGoogleIdToken(idToken: String) = op("reauthGoogle:$idToken")
        override suspend fun deleteUser() {
            op("delete"); user = null
        }

        override fun signOut() {
            user = null
        }
    }

    private val gateway = FakeGateway()
    private var googleFailure: String? = null
    private val repository = FirebaseAuthRepository(gateway, {
        googleFailure?.let { throw AuthGatewayException(it) } ?: "token-1"
    })

    @Test
    fun registrationDoesNotTreatThePreviousAccountAsTheNewOne() = runBlocking {
        val old = AuthAccount("Old profile", "old@example.com")
        gateway.user = old
        gateway.retainAccountOnCreate = true
        assertEquals(AuthResult.Failure(AuthError.UnexpectedAccount),
            repository.register("New profile", "new@example.com", "password"))
        assertEquals(old, gateway.user)
        assertFalse("name" in gateway.calls)

        repository.signOut()
        gateway.retainAccountOnCreate = false
        assertEquals(AuthResult.Success, repository.register("New profile", "new@example.com", "password"))
        assertEquals("new@example.com", repository.sessionUid())
        assertEquals("New profile", repository.account()?.displayName)
    }

    @Test
    fun signOutClearsTheGoogleStateAndTheNextSignInUsesTheExplicitPicker() = runBlocking {
        var cleared = 0
        val source = object : GoogleIdTokenSource {
            override suspend fun idToken(): String = error("Sign-in requires explicit account selection")
            override suspend fun chooseAccount() = "selected-account"
            override fun onSignOut() { cleared++ }
        }
        val auth = FirebaseAuthRepository(gateway, source)
        auth.signOut()
        assertEquals(1, cleared)
        assertEquals(AuthResult.Success, auth.signInWithGoogle())
        assertTrue("google:selected-account" in gateway.calls)
    }

    @Test
    fun theErrorTableMapsEveryProviderCodeAndHidesWhetherAnEmailExists() {
        val table = mapOf(
            "network-request-failed" to AuthError.Network,
            "internal-error" to AuthError.ServiceUnavailable, "app-not-authorized" to AuthError.ServiceUnavailable,
            "operation-not-allowed" to AuthError.ServiceUnavailable,
            "invalid-credential" to AuthError.InvalidCredentials, "wrong-password" to AuthError.InvalidCredentials,
            "user-not-found" to AuthError.InvalidCredentials, "invalid-email" to AuthError.InvalidCredentials,
            "user-disabled" to AuthError.InvalidCredentials,
            "email-already-in-use" to AuthError.AccountExists, "too-many-requests" to AuthError.RateLimited,
            "credential-cancelled" to AuthError.Cancelled, "no-credential" to AuthError.NotConfigured,
            "not-configured" to AuthError.NotConfigured, "credential-unavailable" to AuthError.ServiceUnavailable,
            "requires-recent-login" to AuthError.RecentLoginRequired, // UI08 C2
            "something-new" to AuthError.ServiceUnavailable,
        )
        table.forEach { (code, error) -> assertEquals(code, error, authErrorFor(code)) }
        assertEquals("wrong-password", normalizeFirebaseCode("ERROR_WRONG_PASSWORD"))
        assertEquals("email-already-in-use", normalizeFirebaseCode("ERROR_EMAIL_ALREADY_IN_USE"))
        assertEquals("requires-recent-login", normalizeFirebaseCode("ERROR_REQUIRES_RECENT_LOGIN"))
        assertEquals("internal-error", normalizeFirebaseCode(null))
        assertEquals("internal-error", normalizeFirebaseCode("  "))
    }

    @Test
    fun signInSucceedsOnlyAfterTheProviderAndFailuresAreTyped() = runBlocking {
        assertFalse(repository.hasActiveSession())
        gateway.fail["signIn"] = "invalid-credential"
        assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), repository.signIn("a@example.com", "x"))
        assertFalse(repository.hasActiveSession())
        gateway.fail["signIn"] = "network-request-failed"
        assertEquals(AuthResult.Failure(AuthError.Network), repository.signIn("a@example.com", "x"))
        gateway.fail.clear()
        assertEquals(AuthResult.Success, repository.signIn("a@example.com", "x"))
        assertTrue(repository.hasActiveSession())
        assertEquals(AuthAccount("Mai", "a@example.com"), repository.account())
    }

    @Test
    fun aResultOnlyCountsWhenTheProviderAnswersLate() = runBlocking {
        gateway.gate = CompletableDeferred()
        val pending = async { repository.signIn("a@example.com", "x") }
        yield()
        assertFalse("no session before the provider confirmed", repository.hasActiveSession())
        gateway.gate!!.complete(Unit)
        assertEquals(AuthResult.Success, pending.await())
        assertTrue(repository.hasActiveSession())
    }

    @Test
    fun registrationKeepsTheAccountWhenOnlyTheNameFailsAndRetriesTheName() = runBlocking {
        gateway.fail["create"] = "email-already-in-use"
        assertEquals(AuthResult.Failure(AuthError.AccountExists), repository.register("Mai", "a@example.com", "x"))
        assertFalse(repository.hasActiveSession())
        gateway.fail.clear()
        gateway.nameFailures = 2 // first attempt + immediate retry fail; the next profile read succeeds
        assertEquals(AuthResult.Success, repository.register("Mai", "a@example.com", "x"))
        assertTrue(repository.hasActiveSession())
        assertNull("the provider has no name yet: nothing typed is shown", gateway.account?.displayName)
        assertEquals(2, gateway.calls.count { it == "name" })
        assertEquals("Mai", repository.account()?.displayName)
    }

    @Test
    fun googleMapsPickerOutcomesAndSignsInWithTheIdToken() = runBlocking {
        googleFailure = "credential-cancelled"
        assertEquals(AuthResult.Failure(AuthError.Cancelled), repository.signInWithGoogle())
        googleFailure = "no-credential"
        assertEquals(AuthResult.Failure(AuthError.NotConfigured), repository.signInWithGoogle())
        assertFalse(repository.hasActiveSession())
        googleFailure = null
        assertEquals(AuthResult.Success, repository.signInWithGoogle())
        assertTrue("google:token-1" in gateway.calls)
    }

    @Test
    fun resetStaysNeutralAndSignOutEndsOnlyTheSession() = runBlocking {
        assertEquals(AuthResult.Success, repository.requestPasswordReset("nobody@example.com"))
        gateway.fail["reset"] = "too-many-requests"
        assertEquals(AuthResult.Failure(AuthError.RateLimited), repository.requestPasswordReset("a@example.com"))
        repository.signIn("a@example.com", "x")
        repository.signOut()
        assertFalse(repository.hasActiveSession())
        assertNull(repository.account())
    }

    @Test
    fun passwordResetIsNeutralForAnUnknownAddressOnlyAndRealFailuresStayFailures() = runBlocking {
        // UI09 B: an address without an account looks exactly like a sent link, with or without enumeration protection.
        gateway.fail["reset"] = "user-not-found"
        assertEquals(AuthResult.Success, repository.requestPasswordReset("nobody@example.com"))
        val failures = mapOf("network-request-failed" to AuthError.Network, "too-many-requests" to AuthError.RateLimited,
            "internal-error" to AuthError.ServiceUnavailable, "operation-not-allowed" to AuthError.ServiceUnavailable)
        for ((code, error) in failures) {
            gateway.fail["reset"] = code
            assertEquals(code, AuthResult.Failure(error), repository.requestPasswordReset("a@example.com"))
        }
        // Sign-in keeps its mapping: an unknown account is still "wrong email or password".
        gateway.fail["signIn"] = "user-not-found"
        assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), repository.signIn("nobody@example.com", "x"))
        assertFalse(repository.hasActiveSession())
        gateway.fail["create"] = "user-not-found"
        assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), repository.register("N", "n@example.com", "x"))
        assertEquals(AuthError.InvalidCredentials, authErrorFor("user-not-found"))
    }

    @Test
    fun aRejectedSessionSignsOutLocallyOnceAndOtherFailuresKeepIt() = runBlocking {
        for (code in listOf("user-token-expired", "invalid-user-token", "user-disabled", "user-not-found")) {
            gateway.fail.clear()
            repository.signIn("a@example.com", "x")
            gateway.fail["reload"] = code
            assertNull(code, repository.account())
            assertFalse(code, repository.hasActiveSession())
            // Asked again (e.g. a second screen): no session, no further provider call, still null.
            val calls = gateway.calls.size
            assertNull(repository.account())
            assertEquals(calls, gateway.calls.size)
        }
        gateway.fail.clear()
        repository.signIn("a@example.com", "x")
        gateway.fail["reload"] = "network-request-failed"
        assertEquals("offline keeps the stored account", AuthAccount("Mai", "a@example.com"), repository.account())
        assertTrue(repository.hasActiveSession())
        assertEquals(SESSION_GONE_CODES, setOf("user-token-expired", "invalid-user-token", "user-disabled", "user-not-found"))
    }

    @Test
    fun deletionReauthenticatesThenDeletesAndOnlyThenEndsTheSession() = runBlocking {
        repository.signIn("a@example.com", "x")
        gateway.calls.clear()
        assertEquals(AuthResult.Success, repository.deleteAccount("pw-1"))
        assertEquals(listOf("reauth:pw-1", "delete"), gateway.calls)
        assertFalse(repository.hasActiveSession())
        // Google account (no password): the ID token from the picker proves who is signed in.
        repository.signInWithGoogle()
        gateway.calls.clear()
        assertEquals(AuthResult.Success, repository.deleteAccount(null))
        assertEquals(listOf("reauthGoogle:token-1", "delete"), gateway.calls)
    }

    @Test
    fun cloudDataThatCannotBeDeletedKeepsTheAccount() = runBlocking {
        repository.signIn("a@example.com", "x")
        gateway.calls.clear()
        var cleaned = 0
        // UI16 D2: the cleanup runs after the re-authentication, before the deletion; false keeps the account.
        assertEquals(AuthResult.Failure(AuthError.CloudDataNotDeleted),
            repository.deleteAccount("pw-1") { cleaned++; false })
        assertEquals(listOf("reauth:pw-1"), gateway.calls)
        assertEquals(1, cleaned)
        assertTrue(repository.hasActiveSession())
        gateway.calls.clear()
        assertEquals(AuthResult.Success, repository.deleteAccount("pw-1") { cleaned++; gateway.calls += "cleanup"; true })
        assertEquals(listOf("reauth:pw-1", "cleanup", "delete"), gateway.calls)
        // A failed re-authentication never reaches the cleanup.
        repository.signIn("a@example.com", "x")
        gateway.fail["reauth:bad"] = "wrong-password"
        assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), repository.deleteAccount("bad") { cleaned++; true })
        assertEquals(2, cleaned)
    }

    @Test
    fun aFailedDeletionKeepsTheSessionAndIsTyped() = runBlocking {
        repository.signIn("a@example.com", "x")
        val cases = mapOf("reauth:bad" to ("wrong-password" to AuthError.InvalidCredentials),
            "delete" to ("requires-recent-login" to AuthError.RecentLoginRequired),
            "reauth:pw" to ("network-request-failed" to AuthError.Network))
        for ((operation, failure) in cases) {
            gateway.fail.clear()
            gateway.fail[operation] = failure.first
            val password = operation.substringAfter("reauth:", "pw")
            assertEquals(operation, AuthResult.Failure(failure.second), repository.deleteAccount(password))
            assertTrue("$operation keeps the session", repository.hasActiveSession())
        }
        gateway.fail.clear()
        googleFailure = "credential-cancelled"
        assertEquals(AuthResult.Failure(AuthError.Cancelled), repository.deleteAccount(null))
        assertTrue(repository.hasActiveSession())
        // A session the provider rejects ends locally, as in account().
        googleFailure = null
        gateway.fail["reauth:pw"] = "user-disabled"
        assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), repository.deleteAccount("pw"))
        assertFalse(repository.hasActiveSession())
    }
}

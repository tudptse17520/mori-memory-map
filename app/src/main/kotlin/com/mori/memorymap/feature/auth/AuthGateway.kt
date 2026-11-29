package com.mori.memorymap.feature.auth

/**
 * The signed-in account as the provider reports it (no token, no uid in the UI layer). [hasPassword]: the account can
 * sign in with email + password, so deleting it re-authenticates with the password (else with Google).
 */
data class AuthAccount(
    val displayName: String?,
    val email: String?,
    val createdAtMillis: Long? = null,
    val hasPassword: Boolean = true,
    val phoneOnly: Boolean = false,
)

/**
 * A provider failure reduced to its normalized code ("wrong-password", "network-request-failed", "credential-cancelled"…).
 * Never carries the provider's message: it can contain the email or other request data.
 */
class AuthGatewayException(val code: String) : Exception()

/**
 * Thin seam over the account provider (production: Firebase Authentication, [FirebaseAuthGateway]) so that
 * [FirebaseAuthRepository] runs on the JVM with a fake. Every operation completes only after the provider confirmed it,
 * and fails with [AuthGatewayException]. [account] and [hasUser] read the provider's own session store at call time.
 */
interface AuthGateway {
    val hasUser: Boolean
    val sessionUid: String?
    val account: AuthAccount?

    suspend fun createUser(email: String, password: String)
    suspend fun updateDisplayName(name: String)
    suspend fun signIn(email: String, password: String)
    suspend fun signInWithGoogleIdToken(idToken: String): Boolean
    suspend fun sendPasswordReset(email: String)

    /** Asks the provider whether the stored user is still valid (fails with the provider code otherwise). */
    suspend fun reload()

    /** Proves again who is signed in, right before a sensitive operation (account deletion). */
    suspend fun reauthenticateWithPassword(password: String)
    suspend fun requireRecentPhoneSignIn() { throw AuthGatewayException("requires-recent-login") }
    suspend fun reauthenticateWithGoogleIdToken(idToken: String)

    /** Deletes the signed-in account at the provider (permanent); the provider ends the session with it. */
    suspend fun deleteUser()
    fun signOut()
}

/**
 * Google ID token from the system account picker (production: Credential Manager, hosted by the current Activity).
 * Fails with [AuthGatewayException] ("credential-cancelled", "no-credential", "credential-unavailable", "not-configured").
 */
fun interface GoogleIdTokenSource {
    suspend fun idToken(): String

    /** An explicit sign-in must offer account selection, including accounts used for the first time. */
    suspend fun chooseAccount(): String = idToken()

    /** Clears the credential provider's current sign-in state without removing system accounts. */
    fun onSignOut() {}
}

/**
 * AuthError for a normalized provider code (UI05.4 D2). Pure. Every wrong-credential variant collapses into
 * [AuthError.InvalidCredentials] so the screens never reveal whether an email has an account.
 */
fun authErrorFor(code: String): AuthError = when (code) {
    "network-request-failed" -> AuthError.Network
    "internal-error", "app-not-authorized", "operation-not-allowed", "credential-unavailable",
    "credential-invalid" -> AuthError.ServiceUnavailable
    "invalid-credential", "wrong-password", "user-not-found", "invalid-email", "user-disabled",
    "user-mismatch", "user-token-expired", "invalid-user-token" -> AuthError.InvalidCredentials
    "email-already-in-use", "account-exists-with-different-credential", "credential-already-in-use" ->
        AuthError.AccountExists
    "unexpected-account" -> AuthError.UnexpectedAccount
    "too-many-requests" -> AuthError.RateLimited
    "requires-recent-login" -> AuthError.RecentLoginRequired
    "credential-cancelled" -> AuthError.Cancelled
    "no-credential", "not-configured" -> AuthError.NotConfigured
    else -> AuthError.ServiceUnavailable
}

/**
 * Codes meaning the stored session no longer belongs to a usable account (token revoked or expired, account disabled or
 * deleted): the app signs out locally (UI07 B3). Network and other failures keep the session.
 */
val SESSION_GONE_CODES = setOf("user-token-expired", "invalid-user-token", "user-disabled", "user-not-found")

/** Firebase Android `errorCode` ("ERROR_WRONG_PASSWORD") → the normalized form ("wrong-password"). Pure. */
fun normalizeFirebaseCode(errorCode: String?): String =
    errorCode?.trim()?.lowercase()?.removePrefix("error_")?.replace('_', '-')?.takeIf { it.isNotEmpty() }
        ?: "internal-error"

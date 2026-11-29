package com.mori.memorymap.feature.auth

/** Typed authentication failures the screens can explain. */
sealed interface AuthError {
    data object Network : AuthError
    data object ServiceUnavailable : AuthError
    data object InvalidCredentials : AuthError
    data object AccountExists : AuthError
    data object UnexpectedAccount : AuthError
    data object Cancelled : AuthError
    data object RateLimited : AuthError

    /** The provider wants a fresh sign-in before a sensitive operation (account deletion): sign in again first. */
    data object RecentLoginRequired : AuthError

    /** No approved backend / provider is configured in this build: the operation cannot run at all. */
    data object NotConfigured : AuthError

    /** UI16 D2: the account's cloud data could not be deleted, so the account was kept (try again). */
    data object CloudDataNotDeleted : AuthError
}

sealed interface AuthResult {
    /** Only after a real acknowledgement from the provider. Carries no token: sessions belong to a repository. */
    data object Success : AuthResult

    /** The provider created a new account while signing in. */
    data object AccountCreated : AuthResult

    data class Failure(val error: AuthError) : AuthResult
}

/**
 * Account operations behind the auth screens (docs/architecture.md: Session/Auth repository; provider not chosen).
 * Passwords are passed as the user typed them (never trimmed or transformed) and must not be stored or logged.
 */
interface AuthRepository {
    suspend fun register(name: String, email: String, password: CharSequence): AuthResult

    suspend fun signIn(email: String, password: CharSequence): AuthResult

    /** Google sign-in through the system account picker (an Activity-hosted flow, supplied by the host). */
    suspend fun signInWithGoogle(): AuthResult

    suspend fun requestPasswordReset(email: String): AuthResult

    /**
     * Whether a real, provider-backed session exists right now. Navigation restoration asks this before showing any
     * route that needs a session; a restored route or a local flag is never proof of sign-in. A real provider must
     * answer from its own session store (and SessionEntry must resolve it before Main, docs/navigation-contract.md).
     */
    fun hasActiveSession(): Boolean

    /** Provider identity for account-scoped state. Presentation routes never use the address as an identifier. */
    fun sessionUid(): String? = null

    /** The signed-in account from the provider (display name, email), or null without a session. */
    suspend fun account(): AuthAccount? = null

    /**
     * I.2 "Chỉnh sửa hồ sơ" (owner request 2026-11-04): the account's display name at the provider. Success only after
     * the provider confirmed it.
     */
    suspend fun updateDisplayName(name: String): AuthResult = AuthResult.Failure(AuthError.NotConfigured)

    /** Ends the provider session (never deletes data kept on this device). No session: nothing to do. */
    fun signOut() {}

    /**
     * Deletes the signed-in account permanently after proving again who is signed in: with [password] when given,
     * else with Google. Success only after the provider confirmed the deletion; the session ends with it. Memories kept
     * on this device are not touched. Without a configured provider: [AuthError.NotConfigured]. [beforeDelete] runs after
     * the re-authentication and before the deletion (UI16 D2: the account's cloud data); false keeps the account and
     * fails with [AuthError.CloudDataNotDeleted].
     */
    suspend fun deleteAccount(password: CharSequence?, beforeDelete: suspend () -> Boolean = { true }): AuthResult =
        AuthResult.Failure(AuthError.NotConfigured)
}

/**
 * Repository without a configured provider (tests, harness defaults; production used it until UI06): every operation
 * honestly reports
 * [AuthError.NotConfigured] at once. No network call, no fake account, no fake success.
 */
object UnconfiguredAuthRepository : AuthRepository {
    private val notConfigured = AuthResult.Failure(AuthError.NotConfigured)

    override suspend fun register(name: String, email: String, password: CharSequence) = notConfigured

    override suspend fun signIn(email: String, password: CharSequence) = notConfigured

    override suspend fun signInWithGoogle() = notConfigured

    override suspend fun requestPasswordReset(email: String) = notConfigured

    override fun hasActiveSession() = false
}

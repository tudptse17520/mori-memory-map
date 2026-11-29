package com.mori.memorymap.feature.auth

/**
 * [AuthRepository] on Firebase Authentication (owner decision UI06): email/password and Google through [gateway],
 * Google ID tokens from [google]. Success only after the provider confirmed; failures are mapped with [authErrorFor]
 * and never carry provider messages. Passwords are handed to the provider once and kept nowhere.
 *
 * Registration: if the account was created but setting its display name failed, the registration did succeed (the
 * provider has the account and a session): it reports Success, retries the name once at once and otherwise when the
 * profile is read next ([account]); until then the profile shows what the provider has, never the typed name.
 */
class FirebaseAuthRepository(
    private val gateway: AuthGateway,
    private val google: GoogleIdTokenSource,
) : AuthRepository {
    private data class PendingName(val uid: String, val name: String)

    @Volatile
    private var pendingName: PendingName? = null

    override suspend fun register(name: String, email: String, password: CharSequence): AuthResult = run {
        val previous = gateway.sessionUid
        gateway.createUser(email, password.toString())
        val uid = requireEmailSession(email)
        if (uid == previous) throw AuthGatewayException("unexpected-account")
        pendingName = PendingName(uid, name)
        repeat(2) { retryPendingName() } // the first attempt and one retry; a later profile read tries again
    }

    override suspend fun signIn(email: String, password: CharSequence): AuthResult = run {
        gateway.signIn(email, password.toString())
        requireEmailSession(email)
    }

    override suspend fun signInWithGoogle(): AuthResult = try {
        val token = google.chooseAccount()
        val created = gateway.signInWithGoogleIdToken(token)
        if (gateway.sessionUid == null) throw AuthGatewayException("unexpected-account")
        if (created) AuthResult.AccountCreated else AuthResult.Success
    } catch (failure: AuthGatewayException) {
        AuthResult.Failure(authErrorFor(failure.code))
    }

    /**
     * Always neutral for an address without an account (owner decision UI09 B, was UI08.8 #3): `user-not-found` gives the
     * same "link sent" outcome as a real request, so the screen never reveals whether an email has an account, whatever
     * the project's "email enumeration protection" setting. Nothing is sent in that case (the provider sent nothing).
     * Network, rate-limit and service failures stay failures: they are never turned into a success. Only this path is
     * neutral; sign-in, registration and deletion keep their mapping.
     */
    override suspend fun requestPasswordReset(email: String): AuthResult = run {
        try {
            gateway.sendPasswordReset(email)
        } catch (failure: AuthGatewayException) {
            if (failure.code != "user-not-found") throw failure
        }
    }

    override fun hasActiveSession(): Boolean = gateway.hasUser
    override fun sessionUid(): String? = gateway.sessionUid

    /**
     * The account after asking the provider whether the stored session is still valid. A revoked/expired token, a
     * disabled or deleted account ([SESSION_GONE_CODES]) signs out locally and answers null, so the screen returns to
     * the guest Memory Map once (no loop: nothing there asks again). Offline or other failures keep the stored account.
     */
    override suspend fun account(): AuthAccount? {
        val uid = gateway.sessionUid ?: return null
        try {
            gateway.reload()
        } catch (failure: AuthGatewayException) {
            if (failure.code in SESSION_GONE_CODES) {
                if (gateway.sessionUid == uid) signOut()
                return null
            }
        }
        if (gateway.sessionUid != uid) return null
        retryPendingName()
        return gateway.account.takeIf { gateway.sessionUid == uid }
    }

    /**
     * Account deletion (UI08 C2, technical addition): re-authenticate (password, else a Google ID token), then delete.
     * Firebase ends the session with the account; the local sign-out only makes sure. A rejected session
     * ([SESSION_GONE_CODES]) signs out locally as in [account]; any other failure keeps the session as it was.
     */
    override suspend fun deleteAccount(password: CharSequence?, beforeDelete: suspend () -> Boolean): AuthResult = try {
        val uid = gateway.sessionUid ?: throw AuthGatewayException("user-not-found")
        if (password != null) gateway.reauthenticateWithPassword(password.toString())
        else if (gateway.account?.phoneOnly == true) gateway.requireRecentPhoneSignIn()
        else {
            val token = google.chooseAccount()
            if (gateway.sessionUid != uid) throw AuthGatewayException("unexpected-account")
            gateway.reauthenticateWithGoogleIdToken(token)
        }
        if (gateway.sessionUid != uid) throw AuthGatewayException("unexpected-account")
        // UI16 D2: the cloud data goes first; if it cannot, the account stays (and so does the session).
        if (!beforeDelete()) throw CloudCleanupFailed
        if (gateway.sessionUid != uid) throw AuthGatewayException("unexpected-account")
        gateway.deleteUser()
        signOut()
        AuthResult.Success
    } catch (_: CloudCleanupFailed) {
        AuthResult.Failure(AuthError.CloudDataNotDeleted)
    } catch (failure: AuthGatewayException) {
        if (failure.code in SESSION_GONE_CODES) signOut()
        AuthResult.Failure(authErrorFor(failure.code))
    }

    private object CloudCleanupFailed : Exception() {
        private fun readResolve(): Any = CloudCleanupFailed
    }

    /** Ends the provider session only; memories kept on this device are not touched. */
    override suspend fun updateDisplayName(name: String): AuthResult = run {
        gateway.updateDisplayName(name.trim())
        pendingName = null
    }

    override fun signOut() {
        pendingName = null
        gateway.signOut()
        google.onSignOut()
    }

    private fun requireEmailSession(email: String): String {
        val uid = gateway.sessionUid
        if (uid == null || !email.equals(gateway.account?.email, ignoreCase = true)) {
            throw AuthGatewayException("unexpected-account")
        }
        return uid
    }

    private suspend fun retryPendingName() {
        val pending = pendingName ?: return
        if (gateway.sessionUid != pending.uid) return
        // Not a failure of the operation that called this: the account exists. A later read tries again.
        try {
            gateway.updateDisplayName(pending.name)
            if (pendingName === pending) pendingName = null
        } catch (_: AuthGatewayException) {
        }
    }

    private suspend fun run(operation: suspend () -> Unit): AuthResult = try {
        operation()
        AuthResult.Success
    } catch (failure: AuthGatewayException) {
        AuthResult.Failure(authErrorFor(failure.code))
    }
}

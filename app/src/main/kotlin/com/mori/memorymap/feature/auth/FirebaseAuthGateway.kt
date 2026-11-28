package com.mori.memorymap.feature.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.mori.memorymap.R
import java.lang.ref.WeakReference
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * [AuthGateway] on Firebase Authentication. FirebaseInitProvider initialises Firebase before any Activity, and
 * `FirebaseAuth` restores the signed-in user from its own local store when created, so [hasUser] answers synchronously
 * and correctly when navigation restoration asks. Exceptions become normalized codes only (no messages, no data).
 */
class FirebaseAuthGateway(private val auth: FirebaseAuth = FirebaseAuth.getInstance()) : AuthGateway {
    init {
        auth.useAppLanguage() // reset emails in the device language
    }

    override val sessionUid: String? get() = auth.currentUser?.takeUnless { it.isAnonymous }?.uid
    override val hasUser: Boolean get() = sessionUid != null

    override val account: AuthAccount?
        get() = auth.currentUser?.takeUnless { it.isAnonymous }?.let {
            AuthAccount(it.displayName?.takeIf(String::isNotBlank), it.email, it.metadata?.creationTimestamp,
                hasPassword = it.providerData.any { info -> info.providerId == EmailAuthProvider.PROVIDER_ID },
                phoneOnly = it.providerData.any { info -> info.providerId == "phone" } &&
                    it.providerData.none { info -> info.providerId == "google.com" || info.providerId == "password" })
        }

    override suspend fun createUser(email: String, password: String) {
        call { requireAccount(auth.createUserWithEmailAndPassword(email, password).await().user, email) }
    }

    override suspend fun updateDisplayName(name: String) {
        val user = auth.currentUser ?: throw AuthGatewayException("user-not-found")
        call { user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await() }
    }

    override suspend fun signIn(email: String, password: String) {
        call { requireAccount(auth.signInWithEmailAndPassword(email, password).await().user, email) }
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): Boolean = call {
        val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        requireAccount(result.user)
        result.additionalUserInfo?.isNewUser == true
    }

    private fun requireAccount(user: FirebaseUser?, email: String? = null) {
        if (user == null || user.isAnonymous || sessionUid != user.uid ||
            (email != null && !email.equals(user.email, ignoreCase = true))) {
            throw AuthGatewayException("unexpected-account")
        }
    }

    override suspend fun sendPasswordReset(email: String) {
        call { auth.sendPasswordResetEmail(email).await() }
    }

    override suspend fun reload() {
        val user = auth.currentUser ?: throw AuthGatewayException("user-not-found")
        call { user.reload().await() }
    }

    override suspend fun reauthenticateWithPassword(password: String) {
        val user = auth.currentUser ?: throw AuthGatewayException("user-not-found")
        val email = user.email ?: throw AuthGatewayException("invalid-credential")
        call { user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await() }
    }

    override suspend fun reauthenticateWithGoogleIdToken(idToken: String) {
        val user = auth.currentUser ?: throw AuthGatewayException("user-not-found")
        call { user.reauthenticate(GoogleAuthProvider.getCredential(idToken, null)).await() }
    }

    override suspend fun requireRecentPhoneSignIn() {
        val user = auth.currentUser ?: throw AuthGatewayException("user-not-found")
        call {
            val token = user.getIdToken(true).await()
            val age = System.currentTimeMillis() / 1_000 - token.authTimestamp
            if (token.signInProvider != "phone" || age !in 0..120) throw AuthGatewayException("requires-recent-login")
        }
    }

    override suspend fun deleteUser() {
        val user = auth.currentUser ?: throw AuthGatewayException("user-not-found")
        call { user.delete().await() }
    }

    override fun signOut() = auth.signOut()

    private suspend fun <T> call(block: suspend () -> T): T {
        try {
            return block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw AuthGatewayException(firebaseCodeOf(failure))
        }
    }
}

/** Normalized code of a Firebase failure (class and error code only; the message is never read). */
internal fun firebaseCodeOf(failure: Exception): String = when (failure) {
    is AuthGatewayException -> failure.code
    is FirebaseNetworkException -> "network-request-failed"
    is FirebaseTooManyRequestsException -> "too-many-requests"
    is FirebaseAuthException -> normalizeFirebaseCode(failure.errorCode)
    else -> "internal-error"
}

/**
 * The Activity currently hosting the app, for flows the system must show over it (Credential Manager). Held weakly
 * and cleared on destroy, so no ViewModel or repository keeps an Activity alive.
 */
object HostActivity {
    @Volatile
    private var current: WeakReference<Activity>? = null

    fun attach(activity: Activity) {
        current = WeakReference(activity)
    }

    fun detach(activity: Activity) {
        if (current?.get() === activity) current = null
    }

    fun get(): Activity? = current?.get()?.takeUnless { it.isFinishing || it.isDestroyed }
}

/**
 * Google ID token through Credential Manager's "Sign in with Google" option (the explicit button flow of Login
 * 42:1241). No nonce (UI07 B1): a Credential Manager nonce only helps when the app's own server checks it against the
 * ID token; Firebase's GoogleAuthProvider.getCredential(idToken, accessToken) takes no nonce and Mori has no server.
 * The server client ID is the Web client the google-services plugin generates from app/google-services.json
 * (`default_web_client_id`); nothing is hardcoded. Requires Google Play services on the device.
 */
class CredentialManagerGoogleSource(
    private val activity: () -> Activity?,
    private val webClientId: (Context) -> String = { it.getString(R.string.default_web_client_id) },
) : GoogleIdTokenSource {
    private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var signOutReset: Job? = null

    override fun onSignOut() {
        val context = activity()?.applicationContext ?: return
        signOutReset?.cancel()
        signOutReset = cleanup.launch { clearState(context) }
    }

    override suspend fun chooseAccount(): String {
        val host = activity() ?: throw AuthGatewayException("credential-unavailable")
        if (signOutReset == null) clearState(host.applicationContext) else signOutReset?.join()
        signOutReset = null
        return idToken()
    }

    private suspend fun clearState(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
            // The explicit picker below remains available if a provider cannot clear its session.
        }
    }

    override suspend fun idToken(): String {
        val host = activity() ?: throw AuthGatewayException("credential-unavailable")
        val clientId = webClientId(host).takeIf { it.isNotBlank() } ?: throw AuthGatewayException("not-configured")
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
            .build()
        val credential = try {
            CredentialManager.create(host).getCredential(host, request).credential
        } catch (_: GetCredentialCancellationException) {
            throw AuthGatewayException("credential-cancelled")
        } catch (_: NoCredentialException) {
            throw AuthGatewayException("no-credential")
        } catch (_: GetCredentialException) {
            throw AuthGatewayException("credential-unavailable")
        }
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw AuthGatewayException("credential-invalid")
        }
        return try {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } catch (_: GoogleIdTokenParsingException) {
            throw AuthGatewayException("credential-invalid")
        }
    }
}

/** The app's account repository: one per process (Firebase keeps one session per app). */
object AuthServices {
    val repository: AuthRepository by lazy {
        FirebaseAuthRepository(FirebaseAuthGateway(), CredentialManagerGoogleSource(HostActivity::get))
    }
}

package com.mori.memorymap.feature.auth

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Restorable non-secret drafts (name, email) of one back-stack entry. Passwords are never written here: they live only
 * in the form ViewModel's memory and are lost with it (process death, leaving the screen).
 */
interface DraftStore {
    operator fun get(field: String): String?
    operator fun set(field: String, value: String)
}

/** Field errors shown under each input + the shared submit state. */
@Immutable
data class AuthFormUiState(
    val errors: Map<String, FieldError> = emptyMap(),
    val submit: SubmitState = SubmitState(),
)

/** Production scope of the form ViewModels (the usual viewModelScope); tests pass their own. */
internal fun mainScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/**
 * Shared plumbing: text states, draft mirroring, error clearing on edit, one submit at a time. [scope] becomes
 * viewModelScope and is cancelled when the owning back-stack entry is cleared.
 */
abstract class AuthFormViewModel(private val drafts: DraftStore, scope: CoroutineScope) : ViewModel(scope) {
    private val fieldErrors = MutableStateFlow<Map<String, FieldError>>(emptyMap())
    internal val controller = SubmitController(viewModelScope)

    val uiState: StateFlow<AuthFormUiState> = combine(fieldErrors, controller.state, ::AuthFormUiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AuthFormUiState())

    /** A field whose (non-secret) text is mirrored to the draft store. */
    protected fun draftField(key: String): TextFieldState = TextFieldState(drafts[key].orEmpty()).also { state ->
        watch(key, state) { drafts[key] = it }
    }

    /** A secret field: memory only. */
    protected fun secretField(key: String): TextFieldState = TextFieldState().also { watch(key, it) {} }

    private val fields = mutableMapOf<String, TextFieldState>()

    /**
     * Hash of each field's text when the form was last checked (a hash, so no extra copy of a password is kept). An
     * emission equal to it is not an edit since then and keeps the errors / status of that check.
     */
    @Volatile
    private var checked: Map<String, Int> = emptyMap()

    private fun watch(key: String, state: TextFieldState, onText: (String) -> Unit) {
        fields[key] = state
        // Compared with the value at creation, not "skip the first emission": when the collector subscribes after an
        // edit (a dispatcher that is not immediate), its first emission is already the edited text and must count.
        var last = state.text.toString()
        viewModelScope.launch {
            snapshotFlow { state.text.toString() }.filter { it != last }.collect { text ->
                last = text
                onText(text)
                // A late emission of the text that was checked is not an edit made after the check.
                if (checked[key] == text.hashCode()) return@collect
                if (key in fieldErrors.value) fieldErrors.value -= key
                controller.clearError()
            }
        }
    }

    /** Applies [errors]; runs [operation] only when there are none. Returns whether it was started. */
    protected fun submitIfValid(errors: Map<String, FieldError?>, operation: suspend () -> AuthResult): Boolean {
        if (controller.state.value.submitting) return false
        checked = fields.mapValues { it.value.text.toString().hashCode() }
        val found = errors.filterValues { it != null }.mapValues { it.value!! }
        fieldErrors.value = found
        if (found.isNotEmpty()) return false
        return controller.submit(operation)
    }

    fun successHandled() = controller.successHandled()
}

class LoginViewModel(
    private val repository: AuthRepository,
    drafts: DraftStore,
    scope: CoroutineScope = mainScope(),
) : AuthFormViewModel(drafts, scope) {
    val email = draftField(EMAIL)
    val password = secretField(PASSWORD)

    fun submit(): Boolean {
        // Values are captured now: the fields are read-only while the request runs.
        val address = AuthValidation.normalizedEmail(email.text)
        val secret = password.text
        return submitIfValid(
            mapOf(EMAIL to AuthValidation.email(email.text), PASSWORD to AuthValidation.existingPassword(secret)),
        ) { repository.signIn(address, secret) }.also { if (it) lastWasGoogle = false }
    }

    /** Which sign-in the current status belongs to (the "not configured" message differs). */
    var lastWasGoogle by mutableStateOf(false)
        private set

    /** Google needs no form fields; it shares the one-at-a-time rule with the password sign-in. */
    fun submitGoogle(): Boolean = submitIfValid(emptyMap()) { repository.signInWithGoogle() }
        .also { if (it) lastWasGoogle = true }

    companion object {
        const val EMAIL = "email"
        const val PASSWORD = "password"
    }
}

class RegisterViewModel(
    private val repository: AuthRepository,
    drafts: DraftStore,
    scope: CoroutineScope = mainScope(),
) : AuthFormViewModel(drafts, scope) {
    val name = draftField(NAME)
    val email = draftField(EMAIL)
    val password = secretField(PASSWORD)
    val confirmation = secretField(CONFIRMATION)

    fun submit(): Boolean {
        val displayName = name.text.toString().trim()
        val address = AuthValidation.normalizedEmail(email.text)
        val secret = password.text
        return submitIfValid(
            mapOf(
                NAME to AuthValidation.name(name.text),
                EMAIL to AuthValidation.email(email.text),
                PASSWORD to AuthValidation.newPassword(secret),
                CONFIRMATION to AuthValidation.confirmation(secret, confirmation.text),
            ),
        ) { repository.register(displayName, address, secret) }
    }

    companion object {
        const val NAME = "name"
        const val EMAIL = "email"
        const val PASSWORD = "password"
        const val CONFIRMATION = "confirmation"
    }
}

class ForgotPasswordViewModel(
    private val repository: AuthRepository,
    drafts: DraftStore,
    scope: CoroutineScope = mainScope(),
) : AuthFormViewModel(drafts, scope) {
    val email = draftField(EMAIL)

    /** The address of the request that is running or was confirmed (the link-sent screen shows it). */
    var requestedEmail: String? = null
        private set

    fun submit(): Boolean {
        val address = AuthValidation.normalizedEmail(email.text)
        return submitIfValid(mapOf(EMAIL to AuthValidation.email(email.text))) {
            repository.requestPasswordReset(address)
        }.also { if (it) requestedEmail = address }
    }

    companion object {
        const val EMAIL = "email"
    }
}

/**
 * Support 7b Reset link sent 42:1295 for the confirmed address [email]. "Gửi lại liên kết" repeats the real request
 * (one at a time; a late result after leaving is dropped with the entry). Nothing is assumed sent without a confirmed
 * result from the repository.
 */
class ResetLinkSentViewModel(
    private val repository: AuthRepository,
    val email: String,
    scope: CoroutineScope = mainScope(),
) : ViewModel(scope) {
    private val controller = SubmitController(viewModelScope)
    val state: StateFlow<SubmitState> = controller.state

    fun resend(): Boolean = controller.submit { repository.requestPasswordReset(email) }
}

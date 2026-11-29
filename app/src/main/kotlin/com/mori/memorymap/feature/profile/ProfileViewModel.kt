package com.mori.memorymap.feature.profile

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.AuthAccount
import com.mori.memorymap.feature.auth.AuthRepository
import com.mori.memorymap.feature.auth.SubmitController
import com.mori.memorymap.feature.auth.SubmitState
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What I.1 Profile 34:1487 can show from the signed-in account only (no stats, collections or photos: no data). */
@Immutable
data class ProfileHeader(val initials: String, val name: String, val email: String?, val joinedYear: Int?)

@Immutable
sealed interface ProfileState {
    data object Loading : ProfileState

    /** No session (signed out elsewhere, or a restored entry without one): the host leaves this screen. */
    data object SignedOut : ProfileState

    data class Ready(val header: ProfileHeader) : ProfileState
}

/** Account deletion (UI08 C2): Confirm states the consequences, Verify proves the account again and deletes. */
enum class DeletionStep { Closed, Confirm, Verify }

/** [hasPassword]: Verify asks for the password; otherwise it re-authenticates with Google. */
@Immutable
data class DeletionState(
    val step: DeletionStep = DeletionStep.Closed,
    val hasPassword: Boolean = true,
    val submit: SubmitState = SubmitState(),
    val phoneOnly: Boolean = false,
)

/**
 * Header of the profile from the provider's account: the display name (else the email), the email under it, and the
 * year the account was created. Initials: first letters of the first and last name words, else the email's first
 * letter. Pure.
 */
internal fun profileHeaderOf(account: AuthAccount, zone: ZoneId = ZoneId.systemDefault()): ProfileHeader {
    val name = account.displayName?.trim()?.takeIf { it.isNotEmpty() }
    val words = name?.split(Regex("\\s+")).orEmpty()
    val initials = when {
        words.size >= 2 -> "${words.first().first()}${words.last().first()}"
        words.size == 1 -> words.first().take(2)
        else -> account.email?.firstOrNull()?.toString().orEmpty()
    }.uppercase()
    val year = account.createdAtMillis?.let { Instant.ofEpochMilli(it).atZone(zone).year }
    return ProfileHeader(initials, name ?: account.email.orEmpty(), account.email?.takeIf { name != null }, year)
}

/**
 * I.1 Profile state from the real session. [signOut] ends the provider session only; memories kept on this device stay.
 * Account deletion (technical addition, owner decision UI08.8) runs through a [SubmitController]: one request at a
 * time, and a result arriving after this entry is gone is dropped. The password lives in [deletionPassword] (memory
 * only, never saved or logged) and is cleared when the dialog closes or the deletion succeeds. The dialog cannot be
 * closed while the provider is deleting: an irreversible request is never silently abandoned.
 */
class ProfileViewModel(
    private val repository: AuthRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    /** UI16 D2: deletes the account's cloud data after re-authentication; false keeps the account. */
    private val cloudCleanup: suspend () -> Boolean = { true },
) : ViewModel(scope) {
    private val mutable = MutableStateFlow<ProfileState>(ProfileState.Loading)
    val state: StateFlow<ProfileState> = mutable.asStateFlow()

    val deletionPassword = TextFieldState()
    private val deletionSubmit = SubmitController(viewModelScope)
    private val step = MutableStateFlow(DeletionStep.Closed)
    private var hasPassword = true
    private var phoneOnly = false
    val deletion: StateFlow<DeletionState> = combine(step, deletionSubmit.state) { step, submit ->
        DeletionState(step, hasPassword, submit, phoneOnly)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DeletionState())

    init {
        viewModelScope.launch {
            val account = if (repository.hasActiveSession()) repository.account() else null
            hasPassword = account?.hasPassword ?: true
            phoneOnly = account?.phoneOnly == true
            mutable.update { current ->
                if (current == ProfileState.SignedOut) current
                else account?.let { ProfileState.Ready(profileHeaderOf(it)) } ?: ProfileState.SignedOut
            }
        }
        viewModelScope.launch {
            deletionSubmit.state.collect { submit ->
                when {
                    submit.succeeded -> {
                        deletionPassword.clearText()
                        step.value = DeletionStep.Closed
                        mutable.value = ProfileState.SignedOut
                    }
                    // The provider rejected the session itself (disabled, deleted elsewhere): signed out locally.
                    submit.error != null && !repository.hasActiveSession() -> {
                        deletionPassword.clearText()
                        step.value = DeletionStep.Closed
                        mutable.value = ProfileState.SignedOut
                    }
                }
            }
        }
    }

    fun signOut() {
        repository.signOut()
        mutable.value = ProfileState.SignedOut
    }

    fun startDeletion() {
        if (mutable.value is ProfileState.Ready && step.value == DeletionStep.Closed) step.value = DeletionStep.Confirm
    }

    fun continueDeletion() {
        if (step.value == DeletionStep.Confirm) step.value = DeletionStep.Verify
    }

    /** Refused while the provider is deleting (see the class comment). */
    fun dismissDeletion() {
        if (deletionSubmit.state.value.submitting) return
        deletionSubmit.cancel()
        deletionPassword.clearText()
        step.value = DeletionStep.Closed
    }

    /** Verify: re-authenticate (password typed, else Google) and delete. A second tap while running is refused. */
    fun confirmDeletion(): Boolean {
        if (step.value != DeletionStep.Verify) return false
        val password = if (hasPassword) deletionPassword.text.toString() else null
        if (password != null && password.isEmpty()) return false
        return deletionSubmit.submit { repository.deleteAccount(password, cloudCleanup) }
    }
}

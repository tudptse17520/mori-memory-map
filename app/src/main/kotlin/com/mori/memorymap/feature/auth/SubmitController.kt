package com.mori.memorymap.feature.auth

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Idle → Submitting → (Idle with [error]) or [succeeded]. */
@Immutable
data class SubmitState(
    val submitting: Boolean = false,
    val error: AuthError? = null,
    val succeeded: Boolean = false,
    val newAccount: Boolean = false,
)

/**
 * One asynchronous account operation at a time for one form. A second submit while one is running is refused
 * (double tap, IME Done + button). Every run carries a generation: [cancel] (field edited, screen left) bumps it, so a
 * result that arrives late is dropped instead of updating a form that has moved on. The owning ViewModel's scope is
 * cancelled when its back-stack entry is removed, which also drops the result.
 */
internal class SubmitController(private val scope: CoroutineScope) {
    private val mutable = MutableStateFlow(SubmitState())
    val state: StateFlow<SubmitState> = mutable.asStateFlow()
    private var generation = 0
    private var job: Job? = null

    /** Returns false when refused because an operation is already running. */
    fun submit(operation: suspend () -> AuthResult): Boolean {
        if (!scope.isActive || mutable.value.submitting) return false
        val run = ++generation
        mutable.value = SubmitState(submitting = true)
        job = scope.launch {
            val result = try {
                operation()
            } catch (cancelled: CancellationException) {
                // A provider may cancel while the owner is still alive. Allow another attempt,
                // but never publish a failure/success for cancellation or a destroyed entry.
                if (scope.isActive && run == generation) mutable.value = SubmitState()
                throw cancelled
            } catch (_: IOException) {
                AuthResult.Failure(AuthError.Network)
            } catch (_: Exception) {
                // Provider/SDK operational failures. Fatal JVM Errors deliberately propagate.
                // Do not expose exception messages (they can contain credentials/provider data).
                AuthResult.Failure(AuthError.ServiceUnavailable)
            }
            // A non-cooperative SDK may return from NonCancellable after its owner was cleared.
            currentCoroutineContext().ensureActive()
            scope.coroutineContext.ensureActive()
            if (run != generation) return@launch
            mutable.value = when (result) {
                AuthResult.Success -> SubmitState(succeeded = true)
                AuthResult.AccountCreated -> SubmitState(succeeded = true, newAccount = true)
                is AuthResult.Failure -> SubmitState(error = result.error)
            }
        }
        return true
    }

    /** Drops any running operation's result and returns to idle (keeps nothing of the previous outcome). */
    fun cancel() {
        generation++
        job?.cancel()
        job = null
        mutable.value = SubmitState()
    }

    /** The host acted on [SubmitState.succeeded]; clear it so it is not acted on again. */
    fun successHandled() {
        if (mutable.value.succeeded) mutable.value = SubmitState()
    }

    fun clearError() {
        if (mutable.value.error != null && !mutable.value.submitting) mutable.value = mutable.value.copy(error = null)
    }
}

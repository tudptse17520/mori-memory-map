package com.mori.memorymap.feature.more

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.AuthRepository
import com.mori.memorymap.feature.auth.AuthResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Edit profile steps: the name is shown as saved only after the provider confirmed it. */
enum class EditProfileStep { Loading, Editing, Saving, Saved, Failed }

data class EditProfileUiState(val step: EditProfileStep = EditProfileStep.Loading, val problem: NameProblem? = null,
                              val email: String? = null)

/**
 * I.2 Profile / Edit 165:467 (owner request 2026-11-04): the display name of the signed-in account. One save at a time.
 */
class EditProfileViewModel(
    private val auth: AuthRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    val name = TextFieldState()
    private val local = MutableStateFlow(EditProfileUiState())
    val state: StateFlow<EditProfileUiState> = local.asStateFlow()

    init {
        viewModelScope.launch {
            val account = auth.account()
            name.setTextAndPlaceCursorAtEnd(account?.displayName.orEmpty())
            local.value = EditProfileUiState(EditProfileStep.Editing, email = account?.email)
        }
    }

    fun save() {
        val current = local.value
        if (current.step == EditProfileStep.Saving || current.step == EditProfileStep.Loading) return
        val problem = nameProblem(name.text.toString())
        if (problem != null) {
            local.value = current.copy(problem = problem, step = EditProfileStep.Editing)
            return
        }
        local.value = current.copy(step = EditProfileStep.Saving, problem = null)
        viewModelScope.launch {
            val ok = auth.updateDisplayName(name.text.toString().trim()) is AuthResult.Success
            local.value = local.value.copy(step = if (ok) EditProfileStep.Saved else EditProfileStep.Failed)
        }
    }
}

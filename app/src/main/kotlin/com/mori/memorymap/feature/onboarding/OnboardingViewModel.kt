package com.mori.memorymap.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Onboarding state holder. Only the stage is saved (process restoration returns to the same page and never replays
 * the splash once it has passed); a pending exit is a one-shot request and is not restored. [progress] (owner
 * decision UI03.8 #4) only decides where the splash leads: a device that has finished or skipped Onboarding goes to the
 * guest Memory Map; any exit from the pages records that. It is never a session.
 */
class OnboardingViewModel(
    private val saved: SavedStateHandle,
    private val progress: OnboardingProgress = NoOnboardingProgress,
    private val sessionActive: () -> Boolean = { false },
) : ViewModel() {
    private var marked = false
    private val controller = OnboardingController(viewModelScope, OnboardingUiState(stage = restoredStage()),
        returning = { sessionActive() }) {
        saved[KEY_STAGE] = when (val stage = it.stage) {
            OnboardingStage.Splash -> SPLASH
            OnboardingStage.Film -> FILM
            is OnboardingStage.Page -> stage.index
        }
        if (it.exit != null && !marked) {
            marked = true
            viewModelScope.launch { progress.markSeen() }
        }
    }

    val state: StateFlow<OnboardingUiState> = controller.state

    init {
        viewModelScope.launch {
            if (!sessionActive() && !progress.hasSeenFilm()) controller.onEvent(OnboardingEvent.ShowFilm)
        }
    }

    fun restart() = controller.restart()

    fun onSplashShown() = controller.onSplashShown()

    fun onEvent(event: OnboardingEvent) {
        val inFilm = state.value.stage == OnboardingStage.Film && state.value.exit == null
        controller.onEvent(event)
        if (inFilm && (state.value.stage != OnboardingStage.Film || state.value.exit != null)) {
            viewModelScope.launch { progress.markFilmSeen() }
        }
    }

    private fun restoredStage(): OnboardingStage {
        val index = saved.get<Int>(KEY_STAGE) ?: SPLASH
        return when (index) {
            FILM -> OnboardingStage.Film
            in 0 until OnboardingStage.PAGE_COUNT -> OnboardingStage.Page(index)
            else -> OnboardingStage.Splash
        }
    }

    companion object {
        /** Factory for the Activity scope with the device's [OnboardingProgress]. */
        fun factory(progress: OnboardingProgress, sessionActive: () -> Boolean = { false }): ViewModelProvider.Factory =
            viewModelFactory { initializer { OnboardingViewModel(createSavedStateHandle(), progress, sessionActive) } }

        private const val KEY_STAGE = "onboarding.stage"
        private const val SPLASH = -1
        private const val FILM = -2
    }
}

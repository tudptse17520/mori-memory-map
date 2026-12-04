package com.mori.memorymap.feature.onboarding

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Destinations outside the onboarding flow (Figma 10 — Prototype Flows reactions). Map, Register and Login are the
 * next milestone: the flow only emits these typed requests; it never shows a fake destination or a signed-in state.
 */
enum class OnboardingExit {
    /** Leave the introduction and check the current session. */
    Skip,

    /** CTA "Bắt đầu" on page 3 → A.5 Register 32:159. */
    Register,

    /** Ghost "Đăng nhập" on page 3 → Login 42:1241. */
    Login,

    /** Returning from a previously completed introduction. */
    Returning,

    /** The first-use introduction is complete or was skipped. */
    AccountSetup,
}

/** Splash A.1 32:33, then pages A.2 32:48 / A.3 32:85 / A.4 32:122. */
@Immutable
sealed interface OnboardingStage {
    data object Splash : OnboardingStage
    data object Film : OnboardingStage

    data class Page(val index: Int) : OnboardingStage {
        init {
            require(index in 0 until PAGE_COUNT)
        }
    }

    companion object {
        const val PAGE_COUNT = 3
    }
}

/**
 * A navigation request for the host. [serial] makes every request distinct, so a request equal to the one just handled
 * is still delivered (and a late acknowledgement of an older request cannot clear a newer one).
 */
@Immutable
data class OnboardingExitRequest(val exit: OnboardingExit, val serial: Int)

/** [exit]: a pending request; consumed once with [OnboardingEvent.ExitHandled] carrying its serial. */
@Immutable
data class OnboardingUiState(
    val stage: OnboardingStage = OnboardingStage.Splash,
    val exit: OnboardingExitRequest? = null,
    val exitSerial: Int = 0,
    val firstAccount: Boolean = false,
)

/**
 * User and timer events. Page actions carry the page they were rendered on: an action from a page that is no
 * longer current (second tap of a rapid double tap, a tap on the outgoing page during the transition) is ignored.
 */
sealed interface OnboardingEvent {
    data object ShowFilm : OnboardingEvent
    data object FilmFinished : OnboardingEvent
    data object FilmSkipped : OnboardingEvent
    data object SplashElapsed : OnboardingEvent

    /** The splash timer of a device that has already seen Onboarding. */
    data object SplashElapsedReturning : OnboardingEvent
    data class Continue(val fromPage: Int) : OnboardingEvent
    data class Secondary(val fromPage: Int) : OnboardingEvent
    data object Back : OnboardingEvent
    data class ExitHandled(val serial: Int) : OnboardingEvent
}

internal object OnboardingReducer {
    private const val LAST = OnboardingStage.PAGE_COUNT - 1

    fun reduce(state: OnboardingUiState, event: OnboardingEvent): OnboardingUiState {
        if (event is OnboardingEvent.ExitHandled) {
            return if (state.exit?.serial == event.serial) state.copy(exit = null) else state
        }
        // One navigation request at a time: nothing else happens until the host handled it.
        if (state.exit != null) return state
        val stage = state.stage
        val lastExit = if (state.firstAccount) OnboardingExit.AccountSetup else OnboardingExit.Login
        return when (event) {
            OnboardingEvent.ShowFilm ->
                if (stage == OnboardingStage.Splash) state.copy(stage = OnboardingStage.Film) else state
            OnboardingEvent.FilmFinished ->
                if (stage == OnboardingStage.Film) state.copy(stage = OnboardingStage.Page(0)) else state
            OnboardingEvent.FilmSkipped ->
                if (stage == OnboardingStage.Film) state.request(lastExit) else state
            OnboardingEvent.SplashElapsed ->
                if (stage == OnboardingStage.Splash) state.copy(stage = OnboardingStage.Page(0)) else state
            OnboardingEvent.SplashElapsedReturning ->
                if (stage == OnboardingStage.Splash) state.request(OnboardingExit.Returning) else state
            is OnboardingEvent.Continue -> when {
                stage != OnboardingStage.Page(event.fromPage) -> state
                event.fromPage < LAST -> state.copy(stage = OnboardingStage.Page(event.fromPage + 1))
                else -> state.request(lastExit)
            }
            is OnboardingEvent.Secondary -> when {
                stage != OnboardingStage.Page(event.fromPage) -> state
                state.firstAccount -> state.request(OnboardingExit.AccountSetup)
                event.fromPage < LAST -> state.request(OnboardingExit.Skip)
                else -> state.request(OnboardingExit.Register)
            }
            OnboardingEvent.Back -> when {
                stage == OnboardingStage.Film -> state.request(lastExit)
                stage is OnboardingStage.Page && stage.index > 0 -> state.copy(stage = OnboardingStage.Page(stage.index - 1))
                state.firstAccount -> state.request(OnboardingExit.AccountSetup)
                else -> state
            }
            is OnboardingEvent.ExitHandled -> state
        }
    }

    private fun OnboardingUiState.request(exit: OnboardingExit) =
        copy(exit = OnboardingExitRequest(exit, exitSerial + 1), exitSerial = exitSerial + 1)

    /** Back on page 1 (and during the splash) leaves the flow through the system; the splash is never re-entered. */
    fun handlesBack(state: OnboardingUiState): Boolean =
        state.exit == null && (state.firstAccount || state.stage == OnboardingStage.Film ||
            (state.stage as? OnboardingStage.Page)?.index?.let { it > 0 } == true)
}

/**
 * Owns the state and the single splash timer. The timer starts when the splash is first shown (not at process start,
 * so the system splash does not eat into it, and not again on recomposition, recreation or foreground return).
 * [onState] persists every new state (saved state in production). A page action (Continue / Secondary) within
 * [actionGuardMillis] of the previous accepted one is dropped: a rapid double tap is one intent. This also covers the
 * second tap landing on the next page's CTA (the action buttons persist across pages), which the page check in the
 * reducer cannot see (UI01 runtime finding). Back and the splash timer are not throttled.
 */
internal class OnboardingController(
    private val scope: CoroutineScope,
    initial: OnboardingUiState,
    private val splashMillis: Long = SPLASH_MILLIS,
    private val actionGuardMillis: Long = ACTION_GUARD_MILLIS,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val returning: suspend () -> Boolean = { false },
    private val onState: (OnboardingUiState) -> Unit = {},
) {
    private val mutable = MutableStateFlow(initial)
    val state: StateFlow<OnboardingUiState> = mutable.asStateFlow()
    private var timer: Job? = null
    private var lastActionAt: Long? = null

    fun startNewAccount() {
        timer?.cancel()
        timer = null
        lastActionAt = null
        mutable.value = OnboardingUiState(stage = OnboardingStage.Film, firstAccount = true)
        onState(mutable.value)
    }

    fun onSplashShown() {
        if (mutable.value.stage != OnboardingStage.Splash || timer != null) return
        timer = scope.launch {
            delay(splashMillis)
            onEvent(if (returning()) OnboardingEvent.SplashElapsedReturning else OnboardingEvent.SplashElapsed)
        }
    }

    fun onEvent(event: OnboardingEvent) {
        val old = mutable.value
        val new = OnboardingReducer.reduce(old, event)
        if (new == old) return
        if (event is OnboardingEvent.Continue || event is OnboardingEvent.Secondary) {
            val time = now()
            val last = lastActionAt
            if (last != null && time - last < actionGuardMillis) return
            lastActionAt = time
        }
        mutable.value = new
        onState(new)
    }

    companion object {
        /** Splash A.1 reaction: AFTER_TIMEOUT 1.2 s. */
        // 1.2 s until 2026-11-17; the logo now puts itself together first (owner request), so the splash holds longer.
        const val SPLASH_MILLIS = 1_900L

        /** Two page-action taps closer than this are one intent (double-tap window). */
        const val ACTION_GUARD_MILLIS = 500L
    }
}

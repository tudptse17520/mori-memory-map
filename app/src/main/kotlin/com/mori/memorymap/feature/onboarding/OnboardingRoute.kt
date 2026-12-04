package com.mori.memorymap.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.mori.memorymap.designsystem.MoriMotion

/**
 * Splash + onboarding flow host. [onExit] receives each typed exit request exactly once (then it is acknowledged);
 * the caller owns what happens next. Back steps through the pages; on page 1 and during the splash it is left to the
 * system, and the splash is never on the back stack.
 */
@Composable
fun OnboardingRoute(viewModel: OnboardingViewModel, onExit: (OnboardingExit) -> Unit) {
    val state by viewModel.state.collectAsState()
    state.exit?.let { request ->
        // Keyed by the request (with its serial): a repeated exit of the same kind is a new request.
        LaunchedEffect(request) {
            onExit(request.exit)
            viewModel.onEvent(OnboardingEvent.ExitHandled(request.serial))
        }
    }
    BackHandler(enabled = OnboardingReducer.handlesBack(state)) { viewModel.onEvent(OnboardingEvent.Back) }
    OnboardingFlow(state.stage, viewModel::onSplashShown, viewModel::onEvent, state.firstAccount)
}

/** Splash → onboarding uses the shared SMART_ANIMATE rule; the frame background is common and stays put. */
@Composable
internal fun OnboardingFlow(stage: OnboardingStage, onSplashShown: () -> Unit, onEvent: (OnboardingEvent) -> Unit,
    firstAccount: Boolean) {
    Box(Modifier.fillMaxSize().auroraBackground()) {
        AnimatedContent(stage, transitionSpec = {
            fadeIn(MoriMotion.smartAnimate()) togetherWith fadeOut(MoriMotion.smartAnimate())
        }, contentKey = { if (it is OnboardingStage.Page) "pages" else it }, label = "onboardingStage") { shown ->
            // The outgoing screen stays visible during the fade but leaves the semantics tree at once.
            val outgoing = transition.targetState != EnterExitState.Visible
            Box(if (outgoing) Modifier.clearAndSetSemantics {} else Modifier) {
                when (shown) {
                    OnboardingStage.Splash -> SplashScreen(onSplashShown)
                    OnboardingStage.Film -> MoriFirstFilm(
                        onFinish = { onEvent(OnboardingEvent.FilmFinished) },
                        onSkip = { onEvent(OnboardingEvent.FilmSkipped) },
                    )
                    is OnboardingStage.Page -> OnboardingScreen(shown.index, onEvent, firstAccount = firstAccount)
                }
            }
        }
    }
}

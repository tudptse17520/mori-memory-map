package com.mori.memorymap.feature.onboarding

import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingFlowTest {
    private fun page(index: Int) = OnboardingUiState(OnboardingStage.Page(index))

    private fun reduce(state: OnboardingUiState, vararg events: OnboardingEvent) =
        events.fold(state) { s, e -> OnboardingReducer.reduce(s, e) }

    @Test
    fun splashLeadsToTheFirstPageOnlyOnce() {
        val first = reduce(OnboardingUiState(), OnboardingEvent.SplashElapsed)
        assertEquals(page(0), first)
        // A late second timer event must not move the user on.
        assertEquals(page(0), reduce(first, OnboardingEvent.SplashElapsed))
        // Page actions are ignored while the splash is shown.
        assertEquals(OnboardingUiState(), reduce(OnboardingUiState(), OnboardingEvent.Continue(0)))
    }

    @Test
    fun firstFilmFinishesAtIntroductionAndIgnoresAnOldSplashTimer() {
        val film = reduce(OnboardingUiState(), OnboardingEvent.ShowFilm, OnboardingEvent.SplashElapsed)
        assertEquals(OnboardingStage.Film, film.stage)
        val firstPage = reduce(film, OnboardingEvent.FilmFinished, OnboardingEvent.FilmSkipped)
        assertEquals(page(0), firstPage)
    }

    @Test
    fun firstFilmSkipOrBackLeadsToLogin() {
        val film = reduce(OnboardingUiState(), OnboardingEvent.ShowFilm)
        assertTrue(OnboardingReducer.handlesBack(film))
        for (event in listOf(OnboardingEvent.FilmSkipped, OnboardingEvent.Back)) {
            val skipped = reduce(film, event, OnboardingEvent.FilmFinished)
            assertEquals(OnboardingExit.Login, skipped.exit?.exit)
        }
    }

    @Test
    fun newAccountIntroductionFinishesOrSkipsToSetup() {
        val film = OnboardingUiState(OnboardingStage.Film, firstAccount = true)
        assertEquals(OnboardingExit.AccountSetup, reduce(film, OnboardingEvent.FilmSkipped).exit?.exit)
        val first = reduce(film, OnboardingEvent.FilmFinished)
        assertEquals(OnboardingStage.Page(0), first.stage)
        assertTrue(OnboardingReducer.handlesBack(first))
        assertEquals(OnboardingExit.AccountSetup, reduce(first, OnboardingEvent.Back).exit?.exit)
        val last = reduce(first, OnboardingEvent.Continue(0), OnboardingEvent.Continue(1))
        assertEquals(OnboardingExit.AccountSetup, reduce(last, OnboardingEvent.Continue(2)).exit?.exit)
        assertEquals(OnboardingExit.AccountSetup, reduce(last, OnboardingEvent.Secondary(2)).exit?.exit)
    }

    @Test
    fun continueWalksThroughThePagesThenRequestsLogin() {
        val last = reduce(page(0), OnboardingEvent.Continue(0), OnboardingEvent.Continue(1))
        assertEquals(page(2), last)
        val login = reduce(last, OnboardingEvent.Continue(2))
        assertEquals(OnboardingStage.Page(2), login.stage)
        assertEquals(OnboardingExit.Login, login.exit?.exit)
    }

    @Test
    fun secondaryActionsSkipTheIntroOrOpenRegistration() {
        assertEquals(OnboardingExit.Skip, reduce(page(0), OnboardingEvent.Secondary(0)).exit?.exit)
        assertEquals(OnboardingExit.Skip, reduce(page(1), OnboardingEvent.Secondary(1)).exit?.exit)
        assertEquals(OnboardingExit.Register, reduce(page(2), OnboardingEvent.Secondary(2)).exit?.exit)
        // Skipping does not change the page and is not a login.
        assertEquals(OnboardingStage.Page(0), reduce(page(0), OnboardingEvent.Secondary(0)).stage)
    }

    @Test
    fun rapidDoubleTapAdvancesOnePage() {
        // Both taps were dispatched from page 0 before it recomposed.
        assertEquals(page(1), reduce(page(0), OnboardingEvent.Continue(0), OnboardingEvent.Continue(0)))
        // A tap on the outgoing page during the transition is ignored too.
        assertEquals(page(1), reduce(page(1), OnboardingEvent.Secondary(0)))
    }

    @Test
    fun onlyOneExitIsPendingUntilTheHostHandledIt() {
        val pending = reduce(page(0), OnboardingEvent.Secondary(0))
        assertEquals(pending, reduce(pending, OnboardingEvent.Secondary(0), OnboardingEvent.Continue(0),
            OnboardingEvent.Back))
        val serial = pending.exit!!.serial
        // A stale acknowledgement does not clear the current request.
        assertEquals(pending, reduce(pending, OnboardingEvent.ExitHandled(serial - 1)))
        val handled = reduce(pending, OnboardingEvent.ExitHandled(serial))
        assertNull(handled.exit)
        assertEquals(OnboardingStage.Page(1), reduce(handled, OnboardingEvent.Continue(0)).stage)
    }

    @Test
    fun aRepeatedExitOfTheSameKindIsADistinctRequest() {
        // Regression (UI01 runtime): an equal request right after the handled one must not look unchanged to the host.
        val first = reduce(page(0), OnboardingEvent.Secondary(0))
        val second = reduce(first, OnboardingEvent.ExitHandled(first.exit!!.serial), OnboardingEvent.Secondary(0))
        assertEquals(OnboardingExit.Skip, second.exit?.exit)
        assertTrue(second.exit != first.exit)
    }

    @Test
    fun exitTapsInsideTheDoubleTapWindowAreOneRequest() {
        var clock = 1_000L
        val requests = mutableListOf<OnboardingExitRequest>()
        val controller = OnboardingController(CoroutineScope(Job()), page(0), actionGuardMillis = 500, now = { clock }) {
            it.exit?.let(requests::add)
        }
        controller.onEvent(OnboardingEvent.Secondary(0))
        controller.onEvent(OnboardingEvent.ExitHandled(requests.last().serial))
        clock += 120 // second tap of a double tap, after the host already handled the first
        controller.onEvent(OnboardingEvent.Secondary(0))
        assertEquals(1, requests.size)
        clock += 600 // a deliberate later tap
        controller.onEvent(OnboardingEvent.Secondary(0))
        assertEquals(2, requests.size)
        controller.onEvent(OnboardingEvent.ExitHandled(requests.last().serial))
        clock += 600
        controller.onEvent(OnboardingEvent.Continue(0))
        assertEquals(OnboardingStage.Page(1), controller.state.value.stage)
    }

    @Test
    fun aDoubleTapOnContinueAdvancesOnePageEvenAfterThePageChanged() {
        // Regression (UI01 runtime): the second tap arrives after recomposition and hits the next page's CTA.
        var clock = 1_000L
        val controller = OnboardingController(CoroutineScope(Job()), page(0), actionGuardMillis = 500, now = { clock })
        controller.onEvent(OnboardingEvent.Continue(0))
        clock += 150
        controller.onEvent(OnboardingEvent.Continue(1))
        assertEquals(OnboardingStage.Page(1), controller.state.value.stage)
        // Back is never throttled; a deliberate later tap proceeds.
        controller.onEvent(OnboardingEvent.Back)
        assertEquals(OnboardingStage.Page(0), controller.state.value.stage)
        clock += 600
        controller.onEvent(OnboardingEvent.Continue(0))
        assertEquals(OnboardingStage.Page(1), controller.state.value.stage)
    }

    @Test
    fun backStepsThroughPagesAndLeavesTheFirstPageToTheSystem() {
        assertEquals(page(1), reduce(page(2), OnboardingEvent.Back))
        assertEquals(page(0), reduce(page(2), OnboardingEvent.Back, OnboardingEvent.Back))
        assertEquals(page(0), reduce(page(0), OnboardingEvent.Back))
        assertTrue(OnboardingReducer.handlesBack(page(2)))
        assertTrue(OnboardingReducer.handlesBack(page(1)))
        assertFalse(OnboardingReducer.handlesBack(page(0)))
        // The splash is never returned to and never intercepts Back.
        assertFalse(OnboardingReducer.handlesBack(OnboardingUiState()))
    }

    @Test
    fun splashTimerRunsOnceAcrossRepeatedShows() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        val saved = mutableListOf<OnboardingUiState>()
        val controller = OnboardingController(scope, OnboardingUiState(), splashMillis = 50) { saved += it }
        // Recomposition, recreation and foreground return call this again.
        repeat(3) { controller.onSplashShown() }
        assertEquals(OnboardingStage.Splash, controller.state.value.stage)
        delay(400)
        controller.onSplashShown()
        delay(150)
        assertEquals(listOf(page(0)), saved)
        assertEquals(page(0), controller.state.value)
        scope.cancel()
    }

    @Test
    fun restoredPageDoesNotStartTheSplashTimer() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        val saved = mutableListOf<OnboardingUiState>()
        val controller = OnboardingController(scope, page(1), splashMillis = 10) { saved += it }
        controller.onSplashShown()
        delay(100)
        assertEquals(page(1), controller.state.value)
        assertTrue(saved.isEmpty())
        scope.cancel()
    }

    @Test
    fun aReturningDeviceGoesFromTheSplashToTheGuestMapOnlyAfterTheSplash() {
        val returning = reduce(OnboardingUiState(), OnboardingEvent.SplashElapsedReturning)
        assertEquals(OnboardingExit.Returning, returning.exit?.exit)
        assertEquals(OnboardingStage.Splash, returning.stage)
        // On a page (restored after process death) the late timer does nothing.
        assertEquals(page(2), reduce(page(2), OnboardingEvent.SplashElapsedReturning))
    }

    @Test
    fun theSplashAsksTheProgressAndAnyExitRecordsItOnce() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        var asked = 0
        val returning = OnboardingController(scope, OnboardingUiState(), splashMillis = 10,
            returning = { asked++; true })
        returning.onSplashShown()
        delay(300)
        assertEquals(OnboardingExit.Returning, returning.state.value.exit?.exit)
        assertEquals(1, asked)
        val first = OnboardingController(scope, OnboardingUiState(), splashMillis = 10, returning = { false })
        first.onSplashShown()
        delay(300)
        assertEquals(page(0), first.state.value)
        scope.cancel()
    }
}

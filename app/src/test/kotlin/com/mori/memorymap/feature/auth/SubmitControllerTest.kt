package com.mori.memorymap.feature.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SubmitControllerTest {
    @Test
    fun repositoryExceptionsBecomeRetryableTypedErrors() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        try {
            val controller = SubmitController(scope)
            assertTrue(controller.submit { throw java.io.IOException("synthetic transport failure") })
            until { controller.state.value.error != null }
            assertEquals(AuthError.Network, controller.state.value.error)
            assertTrue(controller.submit { throw IllegalStateException("synthetic SDK failure") })
            until { controller.state.value.error != null }
            assertEquals(AuthError.ServiceUnavailable, controller.state.value.error)
            assertTrue(controller.submit { AuthResult.Success })
            until { controller.state.value.succeeded }
        } finally { scope.cancel() }
    }

    @Test
    fun providerCancellationIsNotFailureAndCanBeRetried() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        try {
            val controller = SubmitController(scope)
            controller.submit { throw kotlinx.coroutines.CancellationException("synthetic cancellation") }
            until { !controller.state.value.submitting }
            assertEquals(SubmitState(), controller.state.value)
            assertTrue(controller.submit { AuthResult.Success })
            until { controller.state.value.succeeded }
        } finally { scope.cancel() }
    }

    @Test
    fun nonCooperativeResultAfterOwnerCancellationCannotPublishOrResubmit() = runBlocking {
        val owner = Job()
        val scope = CoroutineScope(Dispatchers.Default + owner)
        val controller = SubmitController(scope)
        val entered = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        controller.submit {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                entered.complete(Unit)
                gate.await()
            }
            AuthResult.Success
        }
        entered.await() // Ensure the operation really started before cancellation.
        val before = controller.state.value
        owner.cancel()
        gate.complete(Unit)
        withTimeout(2_000) { owner.join() }
        assertEquals(before, controller.state.value)
        assertFalse(controller.state.value.succeeded)
        assertFalse(controller.submit { AuthResult.Success })
    }

    private suspend fun until(condition: () -> Boolean) = withTimeout(2_000) { while (!condition()) delay(5) }

    @Test
    fun aSecondSubmitWhileRunningIsRefused() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        val controller = SubmitController(scope)
        val gate = CompletableDeferred<AuthResult>()
        val calls = AtomicInteger()
        val operation: suspend () -> AuthResult = { calls.incrementAndGet(); gate.await() }
        assertTrue(controller.submit(operation))
        assertFalse(controller.submit(operation)) // double tap / IME Done + button
        assertTrue(controller.state.value.submitting)
        gate.complete(AuthResult.Success)
        until { controller.state.value.succeeded }
        assertEquals(1, calls.get())
        controller.successHandled()
        assertEquals(SubmitState(), controller.state.value)
        scope.cancel()
    }

    @Test
    fun failuresAreTypedAndCanBeCleared() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        val controller = SubmitController(scope)
        controller.submit { AuthResult.Failure(AuthError.Network) }
        until { controller.state.value.error != null }
        assertEquals(SubmitState(error = AuthError.Network), controller.state.value)
        controller.clearError()
        assertEquals(SubmitState(), controller.state.value)
        scope.cancel()
    }

    @Test
    fun aResultArrivingAfterCancelIsDropped() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        val controller = SubmitController(scope)
        val gate = CompletableDeferred<AuthResult>()
        controller.submit { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { gate.await() } }
        controller.cancel()
        gate.complete(AuthResult.Success)
        delay(100)
        assertEquals(SubmitState(), controller.state.value)
        // A new run after the cancelled one is accepted and reported normally.
        controller.submit { AuthResult.Failure(AuthError.InvalidCredentials) }
        until { controller.state.value.error != null }
        assertEquals(AuthError.InvalidCredentials, controller.state.value.error)
        scope.cancel()
    }

    @Test
    fun leavingTheScreenCancelsTheOperation() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        val controller = SubmitController(scope)
        val gate = CompletableDeferred<AuthResult>()
        controller.submit { gate.await() }
        scope.cancel() // the entry's ViewModelStore was cleared
        gate.complete(AuthResult.Success)
        delay(100)
        assertFalse(controller.state.value.succeeded)
    }

    @Test
    fun theProductionRepositoryNeverClaimsSuccess() = runBlocking {
        val repository: AuthRepository = UnconfiguredAuthRepository
        val expected = AuthResult.Failure(AuthError.NotConfigured)
        assertEquals(expected, repository.signIn("ten@vi.du", "matkhau123"))
        assertEquals(expected, repository.register("Mai", "ten@vi.du", "matkhau123"))
        assertEquals(expected, repository.signInWithGoogle())
        assertEquals(expected, repository.requestPasswordReset("ten@vi.du"))
        assertFalse(repository.hasActiveSession())
    }
}

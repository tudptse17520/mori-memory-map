package com.mori.memorymap.feature.auth

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ConcurrentHashMap

class AuthFormViewModelTest {
    private class MapDrafts(initial: Map<String, String> = emptyMap()) : DraftStore {
        val values: MutableMap<String, String> = ConcurrentHashMap(initial)
        override fun get(field: String) = values[field]
        override fun set(field: String, value: String) {
            values[field] = value
        }
    }

    /** Records what reached the repository; [gate] holds every call until completed. */
    private class RecordingRepository : AuthRepository {
        val calls = CopyOnWriteArrayList<List<String>>()
        val gate = CompletableDeferred<AuthResult>()
        override suspend fun register(name: String, email: String, password: CharSequence) =
            record("register", name, email, password.toString())
        override suspend fun signIn(email: String, password: CharSequence) = record("signIn", email, password.toString())
        override suspend fun signInWithGoogle() = record("google")
        override suspend fun requestPasswordReset(email: String) = record("reset", email)
        override fun hasActiveSession() = false
        private suspend fun record(vararg call: String): AuthResult {
            calls += call.toList()
            return gate.await()
        }
    }

    /**
     * The app runs these ViewModels, the typing and the taps on one thread (Main.immediate), and Compose's global
     * snapshot manager delivers every edit to the field watchers (snapshotFlow). A JVM test has neither. With
     * Dispatchers.Default and no apply notification permit two races: a subscribed watcher need not observe an edit
     * until apply notifications are sent, and a watcher on another thread could
     * clear an error that a newer submit had just set. [form] is that one thread; [type] edits on it and sends the apply
     * notification; [onForm] runs a tap on it, after the watchers already queued for earlier edits.
     */
    private val formExecutor = Executors.newSingleThreadExecutor()
    private val form = formExecutor.asCoroutineDispatcher()
    private val scopes = mutableListOf<CoroutineScope>()

    @After
    fun closeForm() {
        scopes.forEach { it.cancel() }
        form.close()
    }

    private fun testScope() = CoroutineScope(form + SupervisorJob()).also { scopes += it }

    private suspend fun type(field: TextFieldState, text: String) = withContext(form) {
        field.setTextAndPlaceCursorAtEnd(text)
        Snapshot.sendApplyNotifications()
    }

    private suspend fun <T> onForm(action: () -> T): T = withContext(form) { action() }

    private suspend fun until(condition: () -> Boolean) = withTimeout(2_000) { while (!condition()) delay(5) }

    @Test
    fun invalidFormsNeverReachTheRepository() = runBlocking {
        val repository = RecordingRepository()
        val register = RegisterViewModel(repository, MapDrafts(), testScope())
        type(register.name, "Mai")
        type(register.email, "mai@vi.du")
        type(register.password, "1234567")
        type(register.confirmation, "1234567")
        assertFalse(onForm { register.submit() })
        until { register.uiState.value.errors.isNotEmpty() }
        assertEquals(mapOf(RegisterViewModel.PASSWORD to FieldError.PasswordTooShort), register.uiState.value.errors)
        type(register.confirmation, "a long password one")
        type(register.password, "a long password two")
        assertFalse(onForm { register.submit() })
        until { RegisterViewModel.CONFIRMATION in register.uiState.value.errors }
        assertEquals(FieldError.PasswordMismatch, register.uiState.value.errors[RegisterViewModel.CONFIRMATION])
        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun aValidSignInIsSentOnceWithThePasswordUnchanged() = runBlocking {
        val repository = RecordingRepository()
        val login = LoginViewModel(repository, MapDrafts(), testScope())
        type(login.email, "  mai@vi.du ")
        type(login.password, " ab c ")
        assertTrue(onForm { login.submit() })
        assertFalse(onForm { login.submit() })
        assertFalse(onForm { login.submitGoogle() })
        until { repository.calls.isNotEmpty() }
        repository.gate.complete(AuthResult.Failure(AuthError.InvalidCredentials))
        until { login.uiState.value.submit.error != null }
        assertEquals(listOf(listOf("signIn", "mai@vi.du", " ab c ")), repository.calls.toList())
        assertEquals(AuthError.InvalidCredentials, login.uiState.value.submit.error)
    }

    @Test
    fun passwordsAreNeverWrittenToDrafts() = runBlocking {
        val drafts = MapDrafts(mutableMapOf(RegisterViewModel.PASSWORD to "should-not-load"))
        val register = RegisterViewModel(RecordingRepository(), drafts, testScope())
        // Restored non-secret drafts come back; a stored "password" key is ignored.
        assertEquals("", register.password.text.toString())
        drafts.values.remove(RegisterViewModel.PASSWORD)
        type(register.password, "bimat12345")
        type(register.confirmation, "bimat12345")
        type(register.email, "mai@vi.du")
        // The mirroring runs (the email draft arrives) and still never carries a password.
        until { drafts.values[RegisterViewModel.EMAIL] == "mai@vi.du" }
        onForm {
            assertFalse(drafts.values.containsValue("bimat12345"))
            assertFalse(RegisterViewModel.PASSWORD in drafts.values || RegisterViewModel.CONFIRMATION in drafts.values)
        }
    }

    @Test
    fun theLinkSentScreenGetsTheConfirmedAddressAndResendsItForReal() = runBlocking {
        val repository = RecordingRepository()
        val forgot = ForgotPasswordViewModel(repository, MapDrafts(), testScope())
        type(forgot.email, "  mai@vi.du ")
        assertTrue(onForm { forgot.submit() })
        assertEquals("mai@vi.du", forgot.requestedEmail)
        // Nothing is "sent" until the repository confirms.
        assertFalse(forgot.uiState.value.submit.succeeded)
        repository.gate.complete(AuthResult.Success)
        until { forgot.uiState.value.submit.succeeded }

        val resendRepository = RecordingRepository()
        val sent = ResetLinkSentViewModel(resendRepository, "mai@vi.du", testScope())
        assertTrue(onForm { sent.resend() })
        assertFalse(onForm { sent.resend() }) // one request at a time
        until { resendRepository.calls.isNotEmpty() }
        resendRepository.gate.complete(AuthResult.Failure(AuthError.RateLimited))
        until { sent.state.value.error != null }
        assertEquals(listOf(listOf("reset", "mai@vi.du")), resendRepository.calls.toList())
        assertEquals(AuthError.RateLimited, sent.state.value.error)
        assertFalse(sent.state.value.succeeded)
    }

    @Test
    fun anEditMadeBeforeTheWatcherStartsIsStillMirrored() = runBlocking {
        // The ViewModel's dispatcher is held busy until after the edit, so its field watcher subscribes late. The edit must
        // still reach the draft (its first snapshot already reads the edited text).
        val executor = Executors.newSingleThreadExecutor()
        val dispatcher = executor.asCoroutineDispatcher()
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val release = java.util.concurrent.CountDownLatch(1)
        executor.execute { release.await() }
        try {
            val drafts = MapDrafts()
            val login = LoginViewModel(RecordingRepository(), drafts, scope)
            login.email.setTextAndPlaceCursorAtEnd("mai@vi.du")
            release.countDown()
            until { drafts.values[LoginViewModel.EMAIL] == "mai@vi.du" }
        } finally {
            release.countDown()
            scope.cancel()
            dispatcher.close()
        }
    }

    @Test
    fun draftsRestoreNameAndEmail() {
        val drafts = MapDrafts(mutableMapOf(RegisterViewModel.NAME to "Mai", RegisterViewModel.EMAIL to "mai@vi.du"))
        val register = RegisterViewModel(RecordingRepository(), drafts, testScope())
        assertEquals("Mai", register.name.text.toString())
        assertEquals("mai@vi.du", register.email.text.toString())
    }
}

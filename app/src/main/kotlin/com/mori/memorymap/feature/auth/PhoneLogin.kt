package com.mori.memorymap.feature.auth

import android.app.Activity
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

internal fun internationalPhone(input: String): String? {
    val compact = input.trim().filterNot { it == ' ' || it == '-' }
    val number = when {
        compact.startsWith("+") -> compact
        compact.startsWith("0") -> "+84" + compact.drop(1)
        else -> return null
    }
    return number.takeIf { it.matches(Regex("[+][1-9][0-9]{7,14}")) }
}

internal data class PhoneLoginState(
    val awaitingSms: Boolean = false,
    val requesting: Boolean = false,
    val signingIn: Boolean = false,
    val resendIn: Int = 0,
    val signedIn: Boolean = false,
    val newAccount: Boolean = false,
    val error: Int? = null,
)

internal class PhoneSignInViewModel : ViewModel() {
    val phone = TextFieldState()
    val code = TextFieldState()
    private val mutable = MutableStateFlow(PhoneLoginState())
    val state = mutable.asStateFlow()
    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var destination: String? = null
    private var attempt = 0

    fun changeNumber() {
        if (mutable.value.signingIn || mutable.value.requesting) return
        attempt++
        verificationId = null
        resendToken = null
        destination = null
        code.clearText()
        mutable.value = PhoneLoginState()
    }

    fun send(activity: Activity, reattach: Boolean = false) {
        val current = mutable.value
        if (current.signedIn || current.signingIn) return
        if (reattach && !current.requesting) return
        if (!reattach && (current.requesting || current.awaitingSms && current.resendIn > 0)) return
        val number = destination ?: internationalPhone(phone.text.toString())
        if (number == null) {
            mutable.value = current.copy(error = R.string.phone_invalid)
            return
        }
        val auth = try { FirebaseAuth.getInstance() } catch (_: IllegalStateException) {
            mutable.value = current.copy(requesting = false, error = R.string.phone_unavailable)
            return
        }
        if (auth.currentUser?.isAnonymous == false) {
            mutable.value = current.copy(requesting = false, error = R.string.status_unexpected_account)
            return
        }
        destination = number
        val request = ++attempt
        mutable.value = current.copy(requesting = true, error = null)
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                if (attempt == request) signIn(credential)
            }

            override fun onVerificationFailed(error: FirebaseException) {
                if (attempt != request || mutable.value.signingIn) return
                if (!mutable.value.awaitingSms) destination = null
                mutable.value = mutable.value.copy(requesting = false, error = phoneError(error))
            }

            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                if (attempt != request || mutable.value.signedIn) return
                verificationId = id
                resendToken = token
                mutable.value = mutable.value.copy(awaitingSms = true, requesting = false, resendIn = 60)
                viewModelScope.launch {
                    val deadline = SystemClock.elapsedRealtime() + 60_000
                    while (attempt == request) {
                        val seconds = ((deadline - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceAtLeast(0)
                        mutable.value = mutable.value.copy(resendIn = seconds)
                        if (seconds == 0) break
                        delay(1000)
                    }
                }
            }
        }
        try {
            val options = PhoneAuthOptions.newBuilder(auth).setPhoneNumber(number)
                .setTimeout(60L, TimeUnit.SECONDS).setActivity(activity).setCallbacks(callbacks)
            if (!reattach) resendToken?.let(options::setForceResendingToken)
            PhoneAuthProvider.verifyPhoneNumber(options.build())
            viewModelScope.launch {
                delay(65_000)
                if (attempt == request && mutable.value.requesting) {
                    attempt++
                    if (!mutable.value.awaitingSms) destination = null
                    mutable.value = mutable.value.copy(requesting = false, error = R.string.phone_unavailable)
                }
            }
        } catch (e: Exception) {
            if (!current.awaitingSms) destination = null
            mutable.value = current.copy(requesting = false, error = phoneError(e))
        }
    }

    fun verify() {
        val id = verificationId ?: return
        val otp = code.text.toString().trim()
        if (!otp.matches(Regex("[0-9]{6}"))) {
            mutable.value = mutable.value.copy(error = R.string.phone_wrong_code)
            return
        }
        signIn(PhoneAuthProvider.getCredential(id, otp))
    }

    private fun signIn(credential: PhoneAuthCredential) {
        if (mutable.value.signingIn || mutable.value.signedIn) return
        mutable.value = mutable.value.copy(signingIn = true, requesting = false, error = null)
        viewModelScope.launch {
            try {
                val auth = FirebaseAuth.getInstance()
                val expected = destination
                val result = auth.signInWithCredential(credential).await()
                val account = result.user
                if (expected == null || account == null || account.uid != auth.currentUser?.uid ||
                    account.phoneNumber != expected) throw AuthGatewayException("unexpected-account")
                code.clearText()
                verificationId = null
                resendToken = null
                destination = null
                mutable.value = PhoneLoginState(signedIn = true, newAccount = result.additionalUserInfo?.isNewUser == true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(signingIn = false, error = phoneError(e))
            }
        }
    }
}

private fun phoneError(e: Exception): Int = when (firebaseCodeOf(e)) {
    "invalid-verification-code" -> R.string.phone_code_rejected
    "session-expired", "invalid-verification-id" -> R.string.phone_expired
    "invalid-phone-number" -> R.string.phone_invalid
    "network-request-failed" -> R.string.status_network
    "too-many-requests", "quota-exceeded" -> R.string.phone_rate_limited
    "unexpected-account" -> R.string.status_unexpected_account
    else -> R.string.phone_unavailable
}

@Composable
internal fun PhoneLoginScreen(vm: PhoneSignInViewModel, onBack: () -> Unit, onSignedIn: (Boolean) -> Unit) {
    val activity = LocalActivity.current ?: return
    val state by vm.state.collectAsState()
    val busy = state.requesting || state.signingIn
    LaunchedEffect(activity) { vm.send(activity, reattach = true) }
    LaunchedEffect(state.signedIn) { if (state.signedIn) onSignedIn(state.newAccount) }
    val back = {
        if (!busy) {
            if (state.awaitingSms) vm.changeNumber() else onBack()
        }
    }
    BackHandler(onBack = back)
    val submit = {
        if (!busy) {
            if (state.awaitingSms) vm.verify() else vm.send(activity)
        }
    }
    val primary = if (state.awaitingSms) R.string.phone_verify else R.string.phone_send
    val secondary = if (state.awaitingSms && !busy && state.resendIn == 0)
        MoriPageAction(stringResource(R.string.phone_resend)) { vm.send(activity) } else null
    MoriInfoPage(stringResource(R.string.phone_login), back,
        primary = if (busy) null else MoriPageAction(stringResource(primary), submit), secondary = secondary) { backdrop ->
        Text(stringResource(if (state.awaitingSms) R.string.phone_enter_code else R.string.phone_explain),
            color = MoriColorPrimitives.globalText)
        val label = if (state.awaitingSms) R.string.phone_code else R.string.phone_number
        AuthField(if (state.awaitingSms) vm.code else vm.phone, label, R.drawable.auth_icon_lock, backdrop,
            error = null, readOnly = busy, imeAction = ImeAction.Done, onImeAction = submit, label = label,
            keyboardType = if (state.awaitingSms) KeyboardType.Number else KeyboardType.Phone)
        if (busy) Text(stringResource(if (state.signingIn) R.string.phone_verifying else R.string.phone_sending))
        if (state.awaitingSms && state.resendIn > 0) Text(stringResource(R.string.phone_wait, state.resendIn))
        state.error?.let { Text(stringResource(it), color = MoriColorPrimitives.error) }
    }
}

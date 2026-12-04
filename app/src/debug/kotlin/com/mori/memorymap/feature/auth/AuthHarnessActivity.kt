package com.mori.memorymap.feature.auth

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.memory.MemoryStores
import com.mori.memorymap.feature.onboarding.NoOnboardingProgress
import com.mori.memorymap.feature.onboarding.SharedPreferencesOnboardingProgress
import com.mori.memorymap.feature.onboarding.OnboardingViewModel
import com.mori.memorymap.navigation.AppNavViewModel
import com.mori.memorymap.navigation.MoriAppHost
import kotlinx.coroutines.delay

/**
 * Debug-only test double: every operation waits `delayMs` (default 1500) and returns the result named by the intent
 * extra `outcome` (success | network | invalid | exists | cancelled | ratelimited | notconfigured). Logs which
 * operation ran and the outcome — never the email, password or name. Not reachable from the production entry point.
 */
internal class ScriptedAuthRepository(private val outcome: String, private val delayMs: Long) : AuthRepository {
    /** A scripted sign-in/registration success opens an in-memory session only: it does not survive the process. */
    @Volatile
    private var session: String? = null

    override fun hasActiveSession() = session != null
    override fun sessionUid() = session

    /** Synthetic account for the scripted session (no provider involved). */
    override suspend fun account() = if (session != null) AuthAccount("Mai Kiểm Thử", "kiemthu.mori@example.com", 1793145600000) else null

    override fun signOut() {
        session = null
    }

    private suspend fun run(operation: String): AuthResult {
        Log.i(TAG, "call=$operation outcome=$outcome")
        delay(delayMs)
        val result = when (outcome) {
            "success" -> AuthResult.Success
            "network" -> AuthResult.Failure(AuthError.Network)
            "invalid" -> AuthResult.Failure(AuthError.InvalidCredentials)
            "exists" -> AuthResult.Failure(AuthError.AccountExists)
            "cancelled" -> AuthResult.Failure(AuthError.Cancelled)
            "ratelimited" -> AuthResult.Failure(AuthError.RateLimited)
            else -> AuthResult.Failure(AuthError.NotConfigured)
        }
        Log.i(TAG, "done=$operation")
        if (result == AuthResult.Success && operation != "reset") {
            session = if (operation == "register") "qa-registration-${java.util.UUID.randomUUID()}" else "qa-returning-account"
        }
        return result
    }

    override suspend fun register(name: String, email: String, password: CharSequence) = run("register")
    override suspend fun signIn(email: String, password: CharSequence) = run("signIn")
    override suspend fun signInWithGoogle() = run("google")
    override suspend fun requestPasswordReset(email: String) = run("reset")
}

private const val TAG = "MoriAuthHarness"
private const val NAV_TAG = "MoriNavTrace"

/** Hosts the production [MoriAppHost] with [ScriptedAuthRepository]; logs "not built yet" destinations. */
class AuthHarnessActivity : ComponentActivity() {
    private var navigation: AppNavViewModel? = null

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        Log.i(NAV_TAG, "saveInstanceState stack=${navigation?.state?.value?.stack?.map { it.route }}")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val repository = ScriptedAuthRepository(intent.getStringExtra("outcome") ?: "notconfigured",
            intent.getLongExtra("delayMs", 1_500))
        // UI03.7 #2 / UI04 A1: route names and stage only (no arguments, drafts or values).
        Log.i(NAV_TAG, "create pid=${android.os.Process.myPid()} savedState=${savedInstanceState != null} " +
            "outcome=${intent.getStringExtra("outcome")} flags=0x${Integer.toHexString(intent.flags)}")
        val navigation = ViewModelProvider(this, AppNavViewModel.factory(repository::hasActiveSession) {
            Log.i(NAV_TAG, it)
        })[AppNavViewModel::class.java]
        // Scripted runs start at Onboarding unless asked (`onboardingSeen` true uses the real device preference).
        val progress = if (intent.getBooleanExtra("onboardingSeen", false)) {
            SharedPreferencesOnboardingProgress(getSharedPreferences(SharedPreferencesOnboardingProgress.FILE, MODE_PRIVATE))
        } else NoOnboardingProgress
        val onboarding = ViewModelProvider(this, OnboardingViewModel.factory(progress))[OnboardingViewModel::class.java]
        val stores = MemoryStores.of(this)
        Log.i(NAV_TAG, "onboarding stage=${onboarding.state.value.stage} top=${navigation.state.value.top.route}")
        this.navigation = navigation
        setContent {
            MoriFoundationTheme {
                MoriAppHost(navigation, onboarding, repository, stores.memories, stores.captures) { Log.i(TAG, "unavailable=$it") }
            }
        }
    }
}

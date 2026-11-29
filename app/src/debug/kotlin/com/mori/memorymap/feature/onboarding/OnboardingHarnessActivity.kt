package com.mori.memorymap.feature.onboarding

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.mori.memorymap.designsystem.MoriFoundationTheme

/**
 * Debug-only harness for the next-milestone boundary: runs the production [OnboardingRoute] and records every typed
 * exit request (logcat tag `MoriOnboarding` and a banner once the first request arrived). It is not a destination.
 */
class OnboardingHarnessActivity : ComponentActivity() {
    private val exits = mutableStateListOf<OnboardingExit>()

    /** Each "qaReplaySplash" intent starts a fresh flow in place, so the splash can be recorded without leaving Mori. */
    private var replay by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        savedInstanceState?.getStringArrayList(KEY_EXITS)?.mapTo(exits) { OnboardingExit.valueOf(it) }
        setContent {
            // A first visit each time: in memory only, the device's own onboarding record is never read or written.
            val onboarding = ViewModelProvider(this, OnboardingViewModel.factory(NoOnboardingProgress))["flow-$replay", OnboardingViewModel::class.java]
            MoriFoundationTheme {
                Box(Modifier.fillMaxSize()) {
                    androidx.compose.runtime.key(replay) { OnboardingRoute(onboarding) { exit ->
                        exits += exit
                        Log.i(TAG, "exit=$exit count=${exits.size}")
                    } }
                    if (exits.isNotEmpty()) {
                        Text("Harness exits: ${exits.joinToString()}",
                            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars)
                                .background(Color(0xCC000000)).padding(4.dp), color = Color.White)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("qaReplaySplash", false)) replay++
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(KEY_EXITS, ArrayList(exits.map { it.name }))
    }

    private companion object {
        const val TAG = "MoriOnboarding"
        const val KEY_EXITS = "harness.exits"
    }
}

package com.mori.memorymap.feature.auth

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.permission.PermissionImageScreen
import com.mori.memorymap.feature.permission.PermissionLocationScreen
import com.mori.memorymap.feature.permission.PermissionNotificationsScreen

/**
 * One first-run screen at a time (qaScreen: login, register, forgot, permission-image, permission-location,
 * permission-notifications) with a scripted account that never signs in: for recording their entrances. No memories,
 * no cloud, no navigation onwards; the permission screens only read the current grant and ask nothing unless tapped.
 */
class EntranceProbeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val screen = intent.getStringExtra("qaScreen") ?: "login"
        val repository = ScriptedAuthRepository("notconfigured", 1_500)
        setContent {
            MoriFoundationTheme {
                val drafts = remember { ProbeDrafts() }
                when (screen) {
                    "register" -> RegisterScreen(remember { RegisterViewModel(repository, drafts) }) {}
                    "forgot" -> ForgotPasswordScreen(remember { ForgotPasswordViewModel(repository, drafts) }, {}, {})
                    "permission-image" -> PermissionImageScreen({}, {})
                    "permission-location" -> PermissionLocationScreen({}, {})
                    "permission-notifications" -> PermissionNotificationsScreen({}, {})
                    else -> LoginScreen(remember { LoginViewModel(repository, drafts) }, {}, {}, {})
                }
            }
        }
    }
}

private class ProbeDrafts : DraftStore {
    private val values = mutableMapOf<String, String>()
    override fun get(field: String) = values[field]
    override fun set(field: String, value: String) { values[field] = value }
}

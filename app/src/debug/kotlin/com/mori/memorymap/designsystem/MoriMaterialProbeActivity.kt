package com.mori.memorymap.designsystem

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** In-app probe selection only; never derived from Intent, data or extras. */
private enum class MoriProbe { B1, CoreGlass }

/** Debug-only exported probe. Intentionally never reads Intent, data or extras. */
internal class MoriMaterialProbeActivity : ComponentActivity() {
    private var active by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var probe by rememberSaveable { mutableStateOf(MoriProbe.B1) }
                when {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ->
                        Text("Unsupported prototype: Android API 31+ required. No material fallback.")
                    !active -> Text("Prototype suspended; graphics resources disposed.")
                    else -> Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                        Row {
                            TextButton(onClick = { probe = MoriProbe.B1 }) { Text("B1 Camera") }
                            TextButton(onClick = { probe = MoriProbe.CoreGlass }) { Text("Core GLASS") }
                        }
                        Box(Modifier.weight(1f)) {
                            when (probe) {
                                MoriProbe.B1 -> MoriTheme { MoriBackdropPrototype(recreate = { recreate() }) }
                                MoriProbe.CoreGlass ->
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                        Text("Unsupported Core prototype: Android API 33+ required. " +
                                            "No material fallback.")
                                    } else {
                                        MoriTheme { MoriCoreGlassPrototype(recreate = { recreate() }) }
                                    }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        active = true
    }

    override fun onStop() {
        active = false
        super.onStop()
    }
}

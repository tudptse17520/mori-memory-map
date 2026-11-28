package com.mori.memorymap.feature.map

import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.mori.memorymap.designsystem.*
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** UI-only test host: arbitrary selected tabs exercise layout/motion, never production routes or success states. */
class LiquidNavHarnessActivity : ComponentActivity() {
    private val geometry = linkedMapOf<String, List<Float>>()
    private var current = MainTab.Map
    private var cameraActions = 0
    private var pattern = true
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        active = this
        enableEdgeToEdge()
        pattern = intent.getBooleanExtra("pattern", true)
        setContent {
            var selected by remember { mutableStateOf(MainTab.Map) }
            val backdrop = rememberCoreBackdrop()
            CompositionLocalProvider(
                LocalLayoutDirection provides if (intent.getBooleanExtra("rtl", false)) LayoutDirection.Rtl else LayoutDirection.Ltr,
                // bounds=false: no geometry recording, as in the app, for frame timing (the observer runs every frame).
                LocalNavBoundsObserver provides if (!intent.getBooleanExtra("bounds", true)) null else { item ->
                    geometry["${item.kind}-${item.index}"] = with(item.bounds) { listOf(left, top, right, bottom) }
                },
            ) {
                MoriFoundationTheme {
                    ProvideBottomNavMotion {
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().coreBackdropSource(backdrop, 0)
                                .background(Brush.linearGradient(listOf(MoriColorPrimitives.cream, MoriColorPrimitives.softPeach)))) {
                                if (pattern) Canvas(Modifier.fillMaxSize()) {
                                    for (x in 0..(size.width / 24).toInt()) drawLine(
                                        if (x % 2 == 0) MoriColorPrimitives.warm else MoriColorPrimitives.globalSecondaryText,
                                        Offset(x * 24f, 0f), Offset(x * 24f, size.height), 6f)
                                }
                            }
                            Box(Modifier.align(Alignment.BottomCenter)) {
                                MainBottomNav(selected, backdrop) { tab ->
                                    if (tab == MainTab.Capture) cameraActions++ else { current = tab; selected = tab }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun dump() {
        val data = JSONObject().put("selected", current.name).put("cameraActions", cameraActions)
            .put("screenWidthDp", resources.configuration.screenWidthDp)
            .put("fontScale", resources.configuration.fontScale.toDouble())
            .put("densityDpi", resources.displayMetrics.densityDpi)
            .put("pattern", pattern).put("geometry", JSONObject(geometry.mapValues { JSONArray(it.value) }))
        File(filesDir, "nav-geometry.json").writeText(data.toString())
    }
    override fun onDestroy() { if (active === this) active = null; super.onDestroy() }
    companion object { var active: LiquidNavHarnessActivity? = null }
}

class NavGeometryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { LiquidNavHarnessActivity.active?.dump() }
}

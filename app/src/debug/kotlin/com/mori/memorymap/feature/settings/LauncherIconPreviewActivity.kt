package com.mori.memorymap.feature.settings

import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.auth.LoginScreen
import com.mori.memorymap.feature.auth.LoginViewModel
import com.mori.memorymap.feature.auth.UnconfiguredAuthRepository
import com.mori.memorymap.feature.onboarding.SplashScreen
import com.mori.memorymap.feature.onboarding.onboardingBackground
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reads only this package's launcher resource. Does not create auth/cloud stores or open owner memories. */
class LauncherIconPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scene = intent.getStringExtra("qaScene")
        if (scene == "PressFeedback") {
            enableEdgeToEdge()
            setContent { MoriFoundationTheme {
                var count by remember { mutableIntStateOf(0) }
                Column(Modifier.fillMaxSize().onboardingBackground(),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(220.dp, 72.dp).clickable { count++ }, contentAlignment = Alignment.Center) {
                        Text("Foundation press")
                    }
                    TextButton(onClick = { count++ }, Modifier.size(220.dp, 72.dp)) { Text("Material press") }
                    Text("Clicks: $count")
                }
            } }
            return
        }
        if (scene == "Splash" || scene == "Login") {
            enableEdgeToEdge()
            val model = ViewModelProvider(this, viewModelFactory { initializer {
                LoginViewModel(UnconfiguredAuthRepository, object : DraftStore {
                    override fun get(field: String): String? = null
                    override fun set(field: String, value: String) = Unit
                })
            } })[LoginViewModel::class.java]
            setContent { MoriFoundationTheme {
                Box(Modifier.fillMaxSize().onboardingBackground()) {
                    if (scene == "Splash") SplashScreen(onShown = {})
                    else LoginScreen(model, ::finish, ::finish, { finish() })
                }
            } }
            return
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setBackgroundColor(0xFFFFF9F4.toInt())
        }
        val title = TextView(this).apply { text = "Mori launcher icon"; textSize = 22f }
        val image = ImageView(this)
        val status = TextView(this)
        layout.addView(title)
        val side = (160 * resources.displayMetrics.density).toInt()
        layout.addView(image, LinearLayout.LayoutParams(side, side))
        layout.addView(status)
        setContentView(layout)
        lifecycleScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                writeLauncherSnapshot(this@LauncherIconPreviewActivity)
            }
            image.setImageBitmap(snapshot.first)
            status.text = "UI20 icon ready: ${snapshot.second}"
        }
    }
}

/** Headless resource check also works while the owner keeps the screen locked. Never reads the launcher screen. */
class LauncherIconSnapshotReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val snapshot = writeLauncherSnapshot(context)
                pending.resultCode = 1
                pending.resultData = snapshot.second
            } catch (_: Exception) {
                pending.resultCode = -1
            } finally { pending.finish() }
        }
    }
}

private fun writeLauncherSnapshot(context: Context): Pair<Bitmap, String> {
    check(HolidayBackgroundRefresh.refresh(context))
    val alias = AndroidHolidayLauncherIcons(context).activeAliases().single()
    val icon = context.packageManager.getActivityIcon(ComponentName(context.packageName, "${context.packageName}.$alias"))
    val bitmap = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
    icon.setBounds(0, 0, bitmap.width, bitmap.height)
    icon.draw(Canvas(bitmap))
    val file = File(context.cacheDir, "shared/ui20-owner-icon.png")
    check(file.parentFile!!.isDirectory || file.parentFile!!.mkdirs())
    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    val brand = File(context.cacheDir, "shared/ui20-owner-brand.png")
    // A drawable is a raw file in the APK; this debug tool copies its bytes as they are.
    @Suppress("ResourceType")
    val logo = context.resources.openRawResource(R.drawable.mori_logo)
    logo.use { input ->
        brand.outputStream().use { input.copyTo(it) }
    }
    return bitmap to alias
}

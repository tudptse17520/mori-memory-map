package com.mori.memorymap.feature.control

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriStaticGlass
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.plus.MoriPlusStatus

/**
 * What the admin set in config/app, shown over the app: an update wall when this build is below the minimum, a
 * maintenance wall while maintenance is on (memories on the phone stay untouched), and an announcement card the
 * person can close. Nothing shows when the admin set nothing.
 */
@Composable
fun AppControlLayer(modifier: Modifier = Modifier, overlays: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val direct = remember(context) { DirectUpdates.enabled(context) }
    val control by AppControlStore.state.collectAsState()
    val now = maintenanceTime(control.maintenanceWindow)
    val maintaining = control.isMaintaining(now)
    val plus by MoriPlusStatus.of(context).active.collectAsState()
    var closed by remember { mutableIntStateOf(0) }
    Box(modifier.fillMaxSize()) {
        when {
            maintaining -> MaintenanceWall(control, now, plus)
            control.needsUpdate(BuildConfig.VERSION_CODE) -> Wall(
                title = stringResource(R.string.control_update_title),
                body = stringResource(R.string.control_update_body),
                action = stringResource(if (direct) R.string.apk_update_install else R.string.control_update_action),
                plus = plus,
            ) {
                if (direct) {
                    scope.launch(Dispatchers.IO) { DirectUpdates.check(context.applicationContext, force = true) }
                    return@Wall
                }
                val id = context.packageName
                try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                catch (_: ActivityNotFoundException) {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        val a = control.announcement
        val show = a != null && (!a.plusOnly || plus) && closed >= 0 && !AppControlStore.dismissed(context, a.id) &&
            !maintaining && !control.needsUpdate(BuildConfig.VERSION_CODE)
        AnimatedVisibility(show, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
            if (a != null) MoriStaticGlass(22.dp, Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 6.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.padding(top = 4.dp).size(10.dp).background(MoriColorPrimitives.warm, CircleShape))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(a.title, color = MoriColorPrimitives.globalText, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
                        Text(a.body, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    }
                    val close = stringResource(R.string.control_announcement_close)
                    Box(Modifier.size(44.dp).clickable(role = Role.Button) { AppControlStore.dismiss(context, a.id); closed++ }
                        .semantics { contentDescription = close }, contentAlignment = Alignment.Center) {
                        Text("✕", color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
                    }
                }
            }
        }
        if (!maintaining) overlays()
    }
}

/** A full-screen notice the person cannot get past until the admin lifts it (or the app is updated). */
@Composable
private fun Wall(title: String, body: String, plus: Boolean, note: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxSize().background(MoriColorPrimitives.background).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // The app's own logo: the sapphire edition, or the gold one for Mori+.
            Image(painterResource(if (plus) R.drawable.mori_logo_plus else R.drawable.mori_logo), contentDescription = null,
                modifier = Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)))
            Text(title, Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.title, textAlign = TextAlign.Center)
            Text(body, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body, textAlign = TextAlign.Center)
            note?.let { Text(it, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary, textAlign = TextAlign.Center) }
            if (action != null) {
                Box(Modifier.padding(top = 8.dp).heightIn(min = 52.dp).background(MoriColorPrimitives.warmFill, CircleShape)
                    .clickable(role = Role.Button, onClick = onAction).padding(horizontal = 28.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text(action, color = Color.White, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

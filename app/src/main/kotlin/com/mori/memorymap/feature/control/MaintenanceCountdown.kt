package com.mori.memorymap.feature.control

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

@Composable
internal fun maintenanceTime(window: MaintenanceWindow?): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val time by produceState(System.currentTimeMillis(), window, lifecycle) {
        value = System.currentTimeMillis()
        if (window == null) return@produceState
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = System.currentTimeMillis()
                value = now
                if (now >= window.endsAt) break
                val nextTick = if (now < window.startsAt) minOf(window.startsAt - now, 60_000)
                    else minOf(window.endsAt - now, 1_000 - (now % 1_000))
                delay(nextTick.coerceAtLeast(1))
            }
        }
    }
    return time
}

@Composable
internal fun MaintenanceWall(control: AppControl, now: Long, plus: Boolean) {
    val window = control.maintenanceWindow?.takeIf { !control.maintenance && it.active(now) }
    val accent = if (plus) Color(0xFFFFCE82) else Color(0xFFAFD7FF)
    Dialog(onDismissRequest = {}, properties = DialogProperties(
        dismissOnBackPress = false, dismissOnClickOutside = false,
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
        BackHandler { }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF253B69), Color(0xFF11182E), Color(0xFF101426))))
            .safeDrawingPadding().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 450.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(108.dp), contentAlignment = Alignment.Center) {
                    val fraction = window?.let { ((it.endsAt - now).toDouble() / (it.endsAt - it.startsAt)).toFloat().coerceIn(0f, 1f) } ?: 0f
                    val ring by animateFloatAsState(fraction, tween(360, easing = MoriMotion.EmphasizedDecelerate), label = "maintenance ring")
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 2.dp.toPx()
                        val inset = 5.dp.toPx()
                        drawCircle(accent.copy(alpha = .2f), radius = size.minDimension / 2 - inset, style = Stroke(stroke))
                        drawArc(accent, -90f, 360f * ring, false,
                            topLeft = Offset(inset, inset), size = Size(size.width - inset * 2, size.height - inset * 2),
                            style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    Image(painterResource(if (plus) R.drawable.mori_logo_plus else R.drawable.mori_logo), null,
                        Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)))
                }
                Text(stringResource(if (window?.upgrade == true) R.string.control_upgrade_title else R.string.control_maintenance_title),
                    Modifier.semantics { heading() }, color = Color.White, textAlign = TextAlign.Center, style = MoriTypography.title)
                control.maintenanceMessage?.let {
                    Text(it, color = Color(0xFFE3EDFC), textAlign = TextAlign.Center, style = MoriTypography.body)
                }
                if (window != null) {
                    val context = LocalContext.current
                    val end = remember(window.endsAt, context) {
                        val date = Date(window.endsAt)
                        val time = android.text.format.DateFormat.getTimeFormat(context).format(date)
                        val day = DateFormat.getDateInstance(DateFormat.MEDIUM).format(date)
                        "$time · $day"
                    }
                    Text(stringResource(R.string.control_countdown_title), color = accent,
                        textAlign = TextAlign.Center, style = MoriTypography.caption)
                    CountdownDigits(window, now, accent)
                    Text(stringResource(R.string.control_ends_at, end), color = Color(0xFFCBD8F1),
                        textAlign = TextAlign.Center, style = MoriTypography.caption)
                }
                Text(stringResource(if (window != null) R.string.control_countdown_note else R.string.control_maintenance_note), color = Color(0xFFCBD8F1),
                    textAlign = TextAlign.Center, style = MoriTypography.secondary)
            }
        }
    }
}

@Composable
private fun CountdownDigits(window: MaintenanceWindow, now: Long, accent: Color) {
    val left = window.secondsLeft(now)
    val days = (left / 86_400).toInt()
    if (days > 0) Text(pluralStringResource(R.plurals.control_countdown_days, days, days),
        color = accent, textAlign = TextAlign.Center, style = MoriTypography.secondary)
    val cells = listOf(
        (left / 3_600 % 24) to R.string.control_hours,
        (left / 60 % 60) to R.string.control_minutes,
        (left % 60) to R.string.control_seconds,
    )
    val shape = RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((amount, unit) in cells) {
            Column(Modifier.weight(1f).clip(shape).background(accent.copy(alpha = .1f))
                .border(1.dp, accent.copy(alpha = .26f), shape).padding(horizontal = 4.dp, vertical = 13.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                AnimatedContent(amount, transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 3 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(200)) { -it / 3 })
                }, label = "countdown digit") { number ->
                    Text(number.toString().padStart(2, '0'), color = Color.White, textAlign = TextAlign.Center,
                        fontWeight = FontWeight.SemiBold, style = MoriTypography.h2.copy(fontFeatureSettings = "tnum"))
                }
                Text(stringResource(unit), color = accent, textAlign = TextAlign.Center, style = MoriTypography.caption)
            }
        }
    }
}

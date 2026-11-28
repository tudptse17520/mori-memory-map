package com.mori.memorymap.feature.plus

import com.mori.memorymap.feature.onboarding.guideAnchor
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.FlameLegend
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.MoriFlame
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriEntrance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

/** The legend the user chose, on this device (a look, like the app's appearance). */
class FlameLegendStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("flame-legend", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(FlameLegend.of(prefs.getString(KEY, null)))
    val chosen: StateFlow<FlameLegend> = state.asStateFlow()

    fun choose(legend: FlameLegend) {
        state.value = legend
        prefs.edit().putString(KEY, legend.name).apply()
    }

    companion object {
        private const val KEY = "legend"
        @Volatile private var instance: FlameLegendStore? = null
        fun of(context: Context): FlameLegendStore = instance ?: synchronized(this) {
            instance ?: FlameLegendStore(context.applicationContext).also { instance = it }
        }
    }
}

/** The legend flames wear: the chosen one once the best streak has opened it, else none. Pure. */
fun wornLegend(chosen: FlameLegend, best: Int): FlameLegend = if (best >= chosen.unlockDays) chosen else FlameLegend.None

private val Night = Brush.verticalGradient(listOf(Color(0xFF1B1238), Color(0xFF0D0A1F), Color(0xFF07060F)))

/**
 * "Lửa huyền thoại" (Mori+): a night sky with one large living flame in the middle. Touching a legend below lights it
 * there to try (also one not yet open: a taste of what the streak will bring); "Dùng" wears an open one. The flames in
 * the list stand still in a fine pose, so the screen animates one flame, not seven (measured on Samsung: 20 ms frames
 * with all of them moving).
 */
@Composable
internal fun FlameLegendScreen(store: FlameLegendStore, best: Int, onBack: () -> Unit) {
    val chosen by store.chosen.collectAsState()
    val worn = wornLegend(chosen, best)
    var preview by remember { mutableStateOf(worn) }
    val view = LocalView.current
    MoriEntranceHost {
        Box(Modifier.fillMaxSize().background(Night)) {
            val stars = remember { List(60) { Triple(Random(it).nextFloat(), Random(it + 99).nextFloat(), Random(it + 7).nextFloat()) } }
            Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                stars.forEach { (x, y, b) -> drawCircle(Color.White.copy(alpha = 0.15f + b * 0.5f), 1f + b * 2f, Offset(x * size.width, y * size.height)) }
            }
            Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val back = stringResource(R.string.detail_back)
                    Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
                        contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(Color.White))
                    }
                    Text(stringResource(R.string.plus_flames), Modifier.weight(1f).semantics { heading() }, color = Color.White,
                        style = MoriTypography.title)
                }
                // The flame being tried, lit again whenever another is touched.
                key(preview) {
                    MoriFlame(FlameMode.Blazing, 168.dp, Modifier.moriEntrance(EntranceStyle.Pop), ignite = true, legend = preview)
                }
                Text(stringResource(preview.label), Modifier.padding(top = 8.dp), color = Color.White, fontSize = 26.sp,
                    fontWeight = FontWeight.Bold)
                Text(stringResource(preview.body), Modifier.padding(horizontal = 32.dp, vertical = 6.dp), color = Color(0xCCFFFFFF),
                    style = MoriTypography.secondary, textAlign = TextAlign.Center)
                Text(pluralStringResource(R.plurals.legend_best, best, best), Modifier.padding(bottom = 16.dp),
                    color = Color(0xFFFFD27A), style = MoriTypography.caption)
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlameLegend.entries.forEach { legend ->
                        LegendRow(legend, best, chosen = legend == chosen, tried = legend == preview,
                            Modifier.moriEntrance(EntranceStyle.Slide), onTry = {
                                if (legend != preview) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                preview = legend
                            }) {
                            if (best >= legend.unlockDays && legend != chosen) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                preview = legend
                                store.choose(legend)
                            } else if (best < legend.unlockDays) view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendRow(legend: FlameLegend, best: Int, chosen: Boolean, tried: Boolean, modifier: Modifier, onTry: () -> Unit,
    onWear: () -> Unit) {
    val open = best >= legend.unlockDays
    val glow by animateFloatAsState(if (chosen) 1f else if (tried) 0.55f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "legendGlow")
    val state = when {
        chosen -> stringResource(R.string.legend_worn)
        open -> stringResource(R.string.legend_wear)
        else -> pluralStringResource(R.plurals.legend_days_left, legend.daysLeft(best), legend.daysLeft(best))
    }
    val title = stringResource(legend.label)
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(Color(0x1FFFFFFF)).border(1.dp + 1.dp * glow, Color(0xFFFFD27A).copy(alpha = 0.15f + 0.75f * glow),
            RoundedCornerShape(22.dp))
        .guideAnchor(title, body = state).clickable(role = Role.Button, onClick = onTry).semantics(mergeDescendants = true) { contentDescription = "$title, $state" }
        .padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).graphicsLayer { alpha = if (open) 1f else 0.35f }, contentAlignment = Alignment.Center) {
            MoriFlame(if (open) FlameMode.Lit else FlameMode.Low, 60.dp, legend = legend, flicker = false, seed = 1.3f)
            if (!open) Image(painterResource(R.drawable.line_icon_lock), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(Color.White))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Color.White, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
            Text(stringResource(legend.body), color = Color(0xB3FFFFFF), style = MoriTypography.caption, maxLines = 2)
            if (!open) {
                val progress = (best.toFloat() / legend.unlockDays).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0x26FFFFFF))) {
                    Box(Modifier.fillMaxWidth(progress).height(4.dp).clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFFFFC45E), Color(0xFFFF547C)))))
                }
            }
        }
        Text(state, Modifier.clip(CircleShape).background(if (chosen) Color(0xFFFFD27A) else Color(0x26FFFFFF))
            .clickable(enabled = open && !chosen, role = Role.Button, onClick = onWear)
            .padding(horizontal = 12.dp, vertical = 6.dp), color = if (chosen) Color(0xFF3A2400) else Color.White,
            style = MoriTypography.caption, maxLines = 1)
    }
}

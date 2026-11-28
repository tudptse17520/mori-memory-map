package com.mori.memorymap.feature.plus

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.capsuleMetres
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** How close one must stand to dig up a place note (metres). */
const val DROP_OPEN_METRES = 120.0

/** The compass bearing from one point to another, 0° = north, clockwise. Pure. */
fun bearingDegrees(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): Double {
    val p1 = Math.toRadians(fromLat); val p2 = Math.toRadians(toLat); val dl = Math.toRadians(toLon - fromLon)
    val y = sin(dl) * cos(p2)
    val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    return (Math.toDegrees(atan2(y, x)) + 360) % 360
}

/** Which of eight directions a bearing points to (0 = north … 7 = north-west). Pure. */
fun compassPoint(bearing: Double): Int = (((bearing + 22.5) % 360) / 45).toInt()

/** The place notes dug up on this device (the lock is the recipient's own: the rules cannot know where a phone is). */
class DropStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("place-drops", Context.MODE_PRIVATE)
    fun opened(shareId: String) = prefs.getBoolean(shareId, false)
    fun open(shareId: String) = prefs.edit().putBoolean(shareId, true).apply()

    companion object {
        @Volatile private var instance: DropStore? = null
        fun of(context: Context) = instance ?: synchronized(this) { instance ?: DropStore(context.applicationContext).also { instance = it } }
    }
}

private val Earth = Brush.verticalGradient(listOf(Color(0xFF2A1E14), Color(0xFF3C2A1A), Color(0xFF1B140D)))
private val Directions = intArrayOf(R.string.dir_n, R.string.dir_ne, R.string.dir_e, R.string.dir_se, R.string.dir_s,
    R.string.dir_sw, R.string.dir_w, R.string.dir_nw)

/**
 * "Lời nhắn địa điểm" (Mori+) still buried: a radar over dark earth, an arrow pointing to where it lies, how far and
 * which way. Within [DROP_OPEN_METRES] "Đào lên" plays the dig — earth bursts, an envelope rises and opens — then
 * [onOpened]. The radar pulses three times when shown, then rests.
 */
@Composable
fun LockedDrop(from: String, place: MemoryLocation, onOpened: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var here by remember { mutableStateOf<MemoryLocation?>(null) }
    LifecycleResumeEffect(place) { here = lastKnownHere(context); onPauseOrDispose {} }
    val metres = here?.let { capsuleMetres(it.latitude, it.longitude, place.latitude, place.longitude) }
    val bearing = here?.let { bearingDegrees(it.latitude, it.longitude, place.latitude, place.longitude) }
    val near = metres != null && metres <= DROP_OPEN_METRES
    val radar = remember { Animatable(0f) }
    val dig = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { repeat(3) { radar.snapTo(0f); radar.animateTo(1f, tween(1400, easing = LinearEasing)) } }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Earth).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.drop_buried, from), color = Color(0xFFFFE2B8), fontSize = 20.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center)
        Canvas(Modifier.fillMaxWidth().height(220.dp)) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension * 0.42f
            for (k in 1..3) drawCircle(Color(0x33FFD9A0), r * k / 3, c, style = Stroke(1.dp.toPx()))
            val t = radar.value
            if (t < 1f) drawCircle(Color(0xFFFFC870).copy(alpha = 0.5f * (1f - t)), r * t, c, style = Stroke(3.dp.toPx()))
            val d = dig.value
            if (d <= 0f) {
                // The arrow to the place (north up).
                rotate((bearing ?: 0.0).toFloat(), c) {
                    val arrow = Path().apply {
                        moveTo(c.x, c.y - r * 0.8f); lineTo(c.x + r * 0.16f, c.y - r * 0.4f); lineTo(c.x, c.y - r * 0.5f)
                        lineTo(c.x - r * 0.16f, c.y - r * 0.4f); close()
                    }
                    drawPath(arrow, if (bearing == null) Color(0x55FFD9A0) else Color(0xFFFFC870))
                }
                drawCircle(Color(0xFFFFC870), 5.dp.toPx(), c)
            } else {
                // The dig: earth bursts out, an envelope rises and opens.
                val rnd = Random(4)
                repeat(26) { i ->
                    val a = rnd.nextFloat() * 2 * PI.toFloat()
                    val s = (0.3f + rnd.nextFloat()) * r * d
                    drawCircle(Color(0xFF8A6238).copy(alpha = 1f - d), (3 + i % 4).dp.toPx(), Offset(c.x + cos(a) * s, c.y + sin(a) * s - r * 0.4f * d))
                }
                val rise = (d * 1.4f).coerceAtMost(1f)
                val ew = r * 0.9f; val eh = r * 0.6f
                val top = c.y + eh / 2 - rise * r * 0.6f
                drawRoundRect(Color(0xFFFFF4DE), Offset(c.x - ew / 2, top - eh / 2), Size(ew, eh), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
                val flap = ((d - 0.6f) / 0.4f).coerceIn(0f, 1f)
                drawPath(Path().apply {
                    moveTo(c.x - ew / 2, top - eh / 2); lineTo(c.x, top - eh / 2 + eh * 0.55f * (1 - 2 * flap)); lineTo(c.x + ew / 2, top - eh / 2); close()
                }, Color(0xFFE7C99A))
                drawCircle(Color(0xFFB3201B), 7.dp.toPx() * (1 - flap), Offset(c.x, top))
            }
        }
        Text(when {
            here == null -> stringResource(R.string.drop_need_location)
            near -> stringResource(R.string.drop_here)
            else -> stringResource(R.string.drop_away, formatDistance(metres!!), stringResource(Directions[compassPoint(bearing!!)]))
        }, color = Color(0xFFFFE2B8), style = MoriTypography.body, textAlign = TextAlign.Center)
        Box(Modifier.fillMaxWidth().clip(CircleShape).background(if (near) CapsuleGold else SolidColor(Color(0x22FFFFFF)))
            .clickable(enabled = near && dig.value == 0f, role = Role.Button) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                scope.launch { dig.animateTo(1f, tween(1700, easing = FastOutSlowInEasing)); onOpened() }
            }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.drop_dig), color = if (near) Color(0xFF3A2400) else Color(0x99FFFFFF), fontWeight = FontWeight.Bold)
        }
    }
}

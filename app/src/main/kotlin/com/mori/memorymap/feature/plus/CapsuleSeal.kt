package com.mori.memorymap.feature.plus

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriSheetIcon
import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.feature.timeline.calendarCells
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import java.time.LocalDate
import java.time.Instant
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.time.ZoneId
import kotlin.math.sin

/** The last position the device knows, only with the location grant the user already gave (nothing is requested). */
internal fun lastKnownHere(context: Context): MemoryLocation? {
    val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    if (!granted) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    return try {
        manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
            ?.let { MemoryLocation(it.latitude, it.longitude, it.accuracy) }
    } catch (_: SecurityException) {
        null
    }
}

/** The day a capsule sealed today opens, [months] later, at the start of that day (device zone). Pure. */
internal fun capsuleDay(today: LocalDate, months: Long, zone: ZoneId): Long =
    today.plusMonths(months).atStartOfDay(zone).toInstant().toEpochMilli()

/** How a capsule is chosen to open. */
private enum class CapsuleWhen(val months: Long?, val label: Int) {
    Month(1, R.string.capsule_in_month), HalfYear(6, R.string.capsule_in_half_year), Year(12, R.string.capsule_in_year),
    FiveYears(60, R.string.capsule_in_five_years), Pick(null, R.string.capsule_pick_day)
}

/**
 * "Niêm phong thành viên nang thời gian": open on a day (a month, six months, a year, five years, or a day picked) or
 * when the user stands at this memory's place again (only when it has one). [onSeal] gets the day (or null) and
 * whether the place opens it.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SealCapsuleSheet(memory: Memory, onSeal: (Long?, Boolean) -> Unit, onClose: () -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    var choice by remember { mutableStateOf(CapsuleWhen.Year) }
    var picked by remember { mutableStateOf<Long?>(null) }
    var atPlace by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose)) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(CapsuleNight).clickable(remember { MutableInteractionSource() }, null) { }.navigationBarsPadding()
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                drawCapsule(size.height * 0.95f)
            }
            Text(stringResource(R.string.capsule_seal_title), Modifier.semantics { heading() }, color = Color.White,
                style = MoriTypography.title)
            Text(stringResource(R.string.capsule_seal_body), color = Color(0xCCFFFFFF), style = MoriTypography.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CapsuleWhen.entries.forEach { option ->
                    val on = !atPlace && choice == option
                    Text(stringResource(option.label), Modifier.clip(CircleShape)
                        .background(if (on) Color(0xFFFFD27A) else Color(0x26FFFFFF))
                        .clickable(role = Role.RadioButton) {
                            atPlace = false; choice = option
                            if (option == CapsuleWhen.Pick) picking = true
                        }.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = if (on) Color(0xFF3A2400) else Color.White, style = MoriTypography.caption)
                }
                if (memory.location != null) {
                    Text(stringResource(R.string.capsule_at_place), Modifier.clip(CircleShape)
                        .background(if (atPlace) Color(0xFFFFD27A) else Color(0x26FFFFFF))
                        .clickable(role = Role.RadioButton) { atPlace = true }.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = if (atPlace) Color(0xFF3A2400) else Color.White, style = MoriTypography.caption)
                }
            }
            val day = when {
                atPlace -> null
                choice == CapsuleWhen.Pick -> picked
                else -> capsuleDay(LocalDate.now(zone), choice.months!!, zone)
            }
            val ready = atPlace || day != null
            Box(Modifier.fillMaxWidth().clip(CircleShape).background(if (ready) CapsuleGold else androidx.compose.ui.graphics.SolidColor(Color(0x33FFFFFF)))
                .clickable(enabled = ready, role = Role.Button) { onSeal(day, atPlace) }.padding(vertical = 14.dp),
                contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.capsule_seal_action), color = Color(0xFF3A2400), style = MoriTypography.button,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
    if (picking) {
        val today = LocalDate.now(zone)
        val initial = picked?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: today.plusYears(1)
        CapsuleDateSheet(today.plusDays(1), initial, onDismiss = { picking = false }) { day ->
            picked = day.atStartOfDay(zone).toInstant().toEpochMilli()
            picking = false
        }
    }
}

@Composable
private fun CapsuleDateSheet(first: LocalDate, initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    var chosen by remember { mutableStateOf(maxOf(first, initial)) }
    var month by remember { mutableStateOf(YearMonth.from(chosen)) }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val cells = remember(month) { calendarCells(month).chunked(7) }
    MoriBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 10.dp, end = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                MoriSheetIcon(stringResource(R.string.calendar_previous), SheetGlyph.Left,
                    { month = month.minusMonths(1) }, enabled = month > YearMonth.from(first))
                Text(formatter.format(month), Modifier.weight(1f).semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.title, textAlign = TextAlign.Center)
                MoriSheetIcon(stringResource(R.string.calendar_next), SheetGlyph.Right, { month = month.plusMonths(1) })
            }
            Row(Modifier.fillMaxWidth()) {
                stringResource(R.string.calendar_weekdays).split('|').forEach { day ->
                    Text(day, Modifier.weight(1f).padding(vertical = 5.dp), textAlign = TextAlign.Center,
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
                }
            }
            for (week in cells) Row(Modifier.fillMaxWidth()) {
                for (date in week) {
                    val selected = date == chosen
                    val available = date != null && date >= first
                    Box(Modifier.weight(1f).heightIn(min = 43.dp).padding(2.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (selected) MoriColorPrimitives.softWarm else Color.Transparent)
                        .then(if (date != null) Modifier.clickable(enabled = available, role = Role.RadioButton) { chosen = date } else Modifier),
                        contentAlignment = Alignment.Center) {
                        if (date != null) Text(date.dayOfMonth.toString(), style = MoriTypography.button,
                            color = if (available) MoriColorPrimitives.globalText else MoriColorPrimitives.globalSecondaryText.copy(alpha = .45f))
                    }
                }
            }
            MoriSheetButton(stringResource(R.string.capsule_pick_ok), { onPick(chosen) }, Modifier.fillMaxWidth().padding(top = 6.dp),
                prominent = true, glyph = SheetGlyph.Check)
        }
    }
}

/**
 * The sealing (≈3.9 s): the photo rolls up and drops into the glass, the lid comes down and turns shut, the wax seal is
 * stamped (a firm tick), the capsule glows with the day it will open, then sinks away. [onDone] at the end.
 */
@Composable
internal fun SealCeremony(photo: ImageBitmap?, line: String, onDone: () -> Unit) {
    val moving = animatorScale() != 0f
    val p = remember { Animatable(if (moving) 0f else 1f) }
    val view = LocalView.current
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        if (moving) {
            p.animateTo(0.42f, tween(1100, easing = LinearEasing))
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            p.animateTo(0.66f, tween(620, easing = LinearEasing))
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            // The glow and the words hold, then the capsule sinks away.
            p.animateTo(0.86f, tween(1500, easing = LinearEasing))
            p.animateTo(1f, tween(650, easing = LinearEasing))
        }
        done()
    }
    Box(Modifier.fillMaxSize().background(CapsuleNight).clickable(remember { MutableInteractionSource() }, null) { }) {
        Canvas(Modifier.fillMaxSize()) {
            val t = p.value
            val h = size.minDimension * 0.62f
            val sink = ((t - 0.86f) / 0.14f).coerceIn(0f, 1f)
            val centre = Offset(size.width / 2, size.height * 0.45f + sink * size.height * 0.5f)
            // The photo: shrinks, rolls (squashes) and falls into the capsule.
            val drop = (t / 0.32f).coerceIn(0f, 1f)
            if (photo != null && drop < 1f) {
                val pw = size.width * (0.72f - 0.62f * drop)
                val ph = pw * 1.2f * (1f - 0.55f * drop)
                val y = size.height * (0.3f + 0.15f * drop)
                drawImage(photo, dstOffset = IntOffset((size.width / 2 - pw / 2).toInt(), (y - ph / 2).toInt()),
                    dstSize = IntSize(pw.toInt().coerceAtLeast(1), ph.toInt().coerceAtLeast(1)), alpha = 1f - drop * 0.6f)
            }
            val appear = ((t - 0.12f) / 0.2f).coerceIn(0f, 1f)
            val lid = ((t - 0.3f) / 0.14f).coerceIn(0f, 1f)
            val seal = ((t - 0.44f) / 0.22f).coerceIn(0f, 1f)
            val glow = 0.3f + 0.7f * ((t - 0.66f) / 0.2f).coerceIn(0f, 1f) * (1f - sink)
            if (appear > 0f) {
                scale(0.8f + 0.2f * appear, centre) {
                    drawCapsule(h, swirl = t * 6f, glow = glow, lid = lid, seal = seal, centre = centre)
                }
            }
            // Ink splash ring when the seal lands.
            if (seal in 0.55f..1f) {
                val k = (seal - 0.55f) / 0.45f
                drawCircle(Color(0xFFB3201B).copy(alpha = (1f - k) * 0.5f), h * (0.08f + 0.3f * k),
                    Offset(centre.x, centre.y - h * 0.065f), style = androidx.compose.ui.graphics.drawscope.Stroke(h * 0.01f))
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp, start = 32.dp, end = 32.dp)
            .graphicsLayer { alpha = ((p.value - 0.66f) / 0.05f).coerceIn(0f, 1f) * (1f - ((p.value - 0.93f) / 0.07f).coerceIn(0f, 1f)) },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.capsule_sealed), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(line, color = Color(0xFFFFD27A), style = MoriTypography.secondary, textAlign = TextAlign.Center)
        }
    }
}

/** A gentle shake for [p] 0…1 (a sealed capsule touched too early). Pure. */
internal fun shakeOffset(p: Float): Float = if (p <= 0f || p >= 1f) 0f else sin(p * 6f * Math.PI.toFloat()) * (1f - p)

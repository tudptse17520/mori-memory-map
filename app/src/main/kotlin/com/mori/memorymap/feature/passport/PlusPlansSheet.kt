package com.mori.memorymap.feature.passport

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import kotlinx.coroutines.launch

/** Mori+ gold (the badge's colours), whatever the app's palette. */
private val GoldLight = Color(0xFFFFE08A)
private val Gold = Color(0xFFE9B54A)
private val GoldDeep = Color(0xFFB07A1C)
private val GoldInk = Color(0xFF4A2C00)
private val GoldSoft = Color(0xFFFFF4D6)

/** The Mori+ plans (owner 2026-11-17). Prices come from Google Play once Billing and the products exist. */
private enum class PlusPlan(val title: Int, val note: Int?) { Year(R.string.plus_plan_year, R.string.plus_plan_year_note), Month(R.string.plus_plan_month, null) }

/**
 * The plans sheet that "Nâng cấp ngay" opens (owner 2026-11-17: the button shows the price table, then payment): it rises
 * with a spring over a dimmed page; a year and a month plan to choose, what Mori+ includes, and the pay button. Google
 * Play Billing is not in the app yet and no product exists on Play Console, so prices are not shown and paying is not
 * possible: the button stays off and says so. Nothing is charged and nothing is shown as bought.
 */
@Composable
internal fun PlusPlansSheet(onClose: () -> Unit) {
    val rise = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { rise.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 380f)) }
    fun close() = scope.launch { rise.animateTo(0f, spring(stiffness = 600f)); onClose() }
    BackHandler { close() }
    var plan by remember { mutableStateOf(PlusPlan.Year) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = rise.value.coerceIn(0f, 1f) }.background(Color(0x99000000))
        .clickable(remember { MutableInteractionSource() }, null) { close() }, contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().graphicsLayer { translationY = (1 - rise.value) * 600.dp.toPx() }
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(MoriColorPrimitives.surface)
            .clickable(remember { MutableInteractionSource() }, null) { }.navigationBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 4.dp).clip(CircleShape)
                .background(MoriColorPrimitives.hairline))
            Text("Mori+", Modifier.semantics { heading() }, style = TextStyle(brush = Brush.verticalGradient(listOf(
                Gold, GoldDeep)), fontSize = 36.sp, fontWeight = FontWeight.Black))
            Text(stringResource(R.string.plus_plans_title), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            PlusPlan.entries.forEach { p ->
                val on = p == plan
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(if (on) GoldSoft else MoriColorPrimitives.background)
                    .border(if (on) 2.dp else 1.dp, if (on) Gold else MoriColorPrimitives.hairline, RoundedCornerShape(18.dp))
                    .clickable(role = Role.RadioButton) { plan = p }.semantics { selected = on }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (on) GoldDeep else MoriColorPrimitives.hairline, CircleShape),
                        contentAlignment = Alignment.Center) {
                        if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(GoldDeep))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(p.title), color = MoriColorPrimitives.globalText, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.plus_price_from_play), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
                    }
                    p.note?.let {
                        Text(stringResource(it), Modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(GoldLight,
                            Gold))).padding(horizontal = 10.dp, vertical = 3.dp), color = GoldInk,
                            style = MoriTypography.caption, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(stringResource(R.string.plus_includes), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(GoldLight.copy(alpha = 0.5f), Gold.copy(alpha = 0.5f))))
                .semantics { disabled() }, contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.plus_pay), color = GoldInk.copy(alpha = 0.6f), style = MoriTypography.button)
            }
            Text(stringResource(R.string.plus_pay_unavailable), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        }
    }
}

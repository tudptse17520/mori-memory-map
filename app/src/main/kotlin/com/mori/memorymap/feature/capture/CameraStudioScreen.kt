package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.onboarding.GuideKind
import com.mori.memorymap.feature.onboarding.guideAnchor

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageAction
import java.util.Locale
import kotlin.math.roundToInt

private enum class StudioSection(val label: Int) {
    Scene(R.string.studio_tab_scene), Frame(R.string.studio_tab_frame),
    Icon(R.string.studio_tab_icon), Motion(R.string.studio_motion)
}

@Composable
internal fun CameraStudioScreen(vm: CameraStudioViewModel, onBack: () -> Unit) {
    val current by vm.state.collectAsState()
    var section by rememberSaveable { mutableStateOf(StudioSection.Scene) }
    var topHex by rememberSaveable { mutableStateOf<String?>(null) }
    var bottomHex by rememberSaveable { mutableStateOf<String?>(null) }
    var accentHex by rememberSaveable { mutableStateOf<String?>(null) }
    val valid = listOfNotNull(topHex, bottomHex, accentHex).all { studioColor(it) != null }
    val save = if (valid || !current.enabled) MoriPageAction(stringResource(R.string.studio_save)) { vm.apply(); onBack() } else null
    MoriInfoPage(stringResource(R.string.studio_title), onBack, primary = save) {
        StudioPreview(current, Modifier.fillMaxWidth().moriEntrance())
        StudioSwitch(R.string.studio_use, current.enabled, R.string.studio_only_ui) { value -> vm.edit { it.copy(enabled = value) } }
        StudioSections(section) { section = it }
        Crossfade(section, animationSpec = MoriMotion.smartAnimate(), label = "camera studio section") { shown ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (shown) {
                    StudioSection.Scene -> {
                        StudioHeading(R.string.studio_presets)
                        StudioPresets(current) { preset ->
                            vm.edit { preset.style }
                            topHex = null
                            bottomHex = null
                            accentHex = null
                        }
                        StudioHeading(R.string.studio_scene)
                        StudioChoices(StudioBackdrop.entries, current.backdrop, StudioBackdrop::title) { value ->
                            vm.edit { it.copy(backdrop = value, enabled = true) }
                        }
                        StudioColorInput(R.string.studio_top, current.top, topHex ?: rgbText(current.top)) { text ->
                            topHex = text
                            studioColor(text)?.let { value -> vm.edit { it.copy(top = value, enabled = true) } }
                        }
                        StudioColorInput(R.string.studio_bottom, current.bottom, bottomHex ?: rgbText(current.bottom)) { text ->
                            bottomHex = text
                            studioColor(text)?.let { value -> vm.edit { it.copy(bottom = value, enabled = true) } }
                        }
                        StudioColorInput(R.string.studio_accent, current.accent, accentHex ?: rgbText(current.accent)) { text ->
                            accentHex = text
                            studioColor(text)?.let { value -> vm.edit { it.copy(accent = value, enabled = true) } }
                        }
                    }
                    StudioSection.Frame -> {
                        StudioHeading(R.string.studio_frame)
                        StudioChoices(StudioFrame.entries, current.frame, StudioFrame::title) { value -> vm.edit { it.copy(frame = value, enabled = true) } }
                        StudioHeading(R.string.studio_ornaments)
                        StudioChoices(StudioOrnament.entries, current.ornament, StudioOrnament::title) { value -> vm.edit { it.copy(ornament = value, enabled = true) } }
                        StudioChoices(StudioPlacement.entries, current.placement, StudioPlacement::title) { value -> vm.edit { it.copy(placement = value, enabled = true) } }
                        StudioHeading(R.string.studio_particles)
                        StudioChoices(StudioOrnament.entries, current.particles, StudioOrnament::title) { value -> vm.edit { it.copy(particles = value, enabled = true) } }
                    }
                    StudioSection.Icon -> {
                        StudioHeading(R.string.studio_icon)
                        StudioChoices(StudioIcon.entries, current.icon, StudioIcon::title, art = { icon ->
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(
                                lerp(Color.Black, Color(current.top), .66f), lerp(Color.Black, Color(current.bottom), .52f)))),
                                contentAlignment = Alignment.Center) {
                                StudioIconArt(current.copy(icon = icon), Modifier.size(23.dp))
                            }
                        }) { value -> vm.edit { it.copy(icon = value, enabled = true) } }
                    }
                    StudioSection.Motion -> {
                        StudioHeading(R.string.studio_motion)
                        StudioSwitch(R.string.studio_motion_enable, current.moving) { value -> vm.edit { it.copy(moving = value, enabled = true) } }
                        StudioRange(R.string.studio_intensity, current.intensity) { value -> vm.edit { it.copy(intensity = value, enabled = true) } }
                        StudioRange(R.string.studio_speed, current.speed, current.moving) { value -> vm.edit { it.copy(speed = value, enabled = true) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioPresets(current: StudioStyle, pick: (StudioPreset) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (preset in StudioPreset.entries) {
                val name = stringResource(preset.title)
                val selected = current == preset.style
                val shape = RoundedCornerShape(18.dp)
                val press = remember { MutableInteractionSource() }
                Column(Modifier.width(110.dp).moriPress(press).clip(shape).background(MoriColorPrimitives.surface)
                    .border(1.dp, if (selected) MoriColorPrimitives.warm else MoriColorPrimitives.globalSecondaryText.copy(alpha = .28f), shape)
                    .selectable(selected, interactionSource = press, indication = null, role = Role.RadioButton) { pick(preset) }
                    .padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Color(preset.style.top), Color(preset.style.bottom)))),
                        contentAlignment = Alignment.Center) {
                        StudioIconArt(preset.style, Modifier.size(25.dp))
                    }
                    Text(name, color = MoriColorPrimitives.globalText, style = MoriTypography.caption,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
    }
}

@Composable
private fun StudioPreview(style: StudioStyle, modifier: Modifier) {
    val phase = studioPhase(style.takeIf { it.enabled })
    val shape = RoundedCornerShape(26.dp)
    Box(modifier.height(226.dp).clip(shape).background(Color(0xFF212334)), contentAlignment = Alignment.Center) {
        if (style.enabled) StudioBackdropArt(style, phase, Modifier.matchParentSize(), preview = true)
        Box(Modifier.align(Alignment.TopCenter).padding(top = 16.dp).widthIn(max = 238.dp).fillMaxWidth(.82f)
            .height(145.dp).clip(RoundedCornerShape(21.dp))) {
            Image(painterResource(R.drawable.onboarding_photo_beach), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            if (style.enabled) StudioFrameArt(style, phase, Modifier.matchParentSize())
        }
        val fill = if (style.enabled) Brush.linearGradient(listOf(
            lerp(Color.Black, Color(style.top), .75f), lerp(Color.Black, Color(style.bottom), .70f)))
        else Brush.linearGradient(listOf(Color(0xFF556FEA), Color(0xFF243AA2)))
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 11.dp).size(43.dp)
            .clip(RoundedCornerShape(15.dp)).background(fill)
            .border(1.dp, Color(style.accent).copy(alpha = .70f), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
            StudioIconArt(if (style.enabled) style else StudioStyle(), Modifier.size(24.dp))
        }
    }
}

@Composable
private fun StudioHeading(title: Int) {
    Text(stringResource(title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
}

@Composable
private fun StudioSections(current: StudioSection, choose: (StudioSection) -> Unit) {
    val shape = RoundedCornerShape(19.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(MoriColorPrimitives.cream)
        .selectableGroup().horizontalScroll(rememberScrollState()).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (section in StudioSection.entries) {
            val selected = current == section
            val fill by animateColorAsState(if (selected) MoriColorPrimitives.deepWarm else Color.Transparent,
                MoriMotion.stiff(), label = "studio tab")
            val ink = if (selected) Color.White else MoriColorPrimitives.globalText
            val sectionShape = RoundedCornerShape(15.dp)
            val press = remember { MutableInteractionSource() }
            Box(Modifier.heightIn(min = 44.dp).moriPress(press).clip(sectionShape).background(fill)
                .selectable(selected, interactionSource = press, indication = null, role = Role.Tab) { choose(section) }
                .padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(section.label), color = ink, style = MoriTypography.caption, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun StudioSwitch(title: Int, on: Boolean, detail: Int? = null, change: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(19.dp)
    val press = remember { MutableInteractionSource() }
    val offset by animateDpAsState(if (on) 23.dp else 0.dp, MoriMotion.stiff(), label = "studio switch position")
    val fill by animateColorAsState(if (on) MoriColorPrimitives.warm else MoriColorPrimitives.globalSecondaryText.copy(alpha = .43f),
        MoriMotion.stiff(), label = "studio switch fill")
    Row(Modifier.fillMaxWidth().guideAnchor(title, detail ?: 0, GuideKind.Toggle).moriPress(press).clip(shape).background(MoriColorPrimitives.surface)
        .border(1.dp, MoriColorPrimitives.globalSecondaryText.copy(alpha = .14f), shape)
        .toggleable(on, interactionSource = press, indication = null, role = Role.Switch, onValueChange = change)
        .heightIn(min = 52.dp).padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(title), color = MoriColorPrimitives.globalText, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
            if (detail != null) Text(stringResource(detail), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        }
        Box(Modifier.size(53.dp, 30.dp).clip(CircleShape).background(fill).padding(4.dp)) {
            Box(Modifier.align(Alignment.CenterStart).offset(x = offset).size(22.dp).background(Color.White, CircleShape))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> StudioChoices(choices: List<T>, selected: T, label: (T) -> Int,
    art: (@Composable (T) -> Unit)? = null, pick: (T) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        for (choice in choices) {
            val on = choice == selected
            val shape = RoundedCornerShape(15.dp)
            val press = remember { MutableInteractionSource() }
            val fill by animateColorAsState(if (on) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface,
                MoriMotion.stiff(), label = "studio option")
            val ring = if (on) MoriColorPrimitives.warm else MoriColorPrimitives.globalSecondaryText.copy(alpha = .18f)
            Row(Modifier.guideAnchor(label(choice), kind = GuideKind.Choice).moriPress(press).clip(shape).background(fill).border(1.dp, ring, shape)
                .heightIn(min = 44.dp).selectable(on, interactionSource = press, indication = null, role = Role.RadioButton) { pick(choice) }
                .padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (art != null) art(choice)
                else Box(Modifier.size(9.dp).border(1.dp, ring, CircleShape).padding(2.dp)
                    .background(if (on) MoriColorPrimitives.warm else Color.Transparent, CircleShape))
                Text(stringResource(label(choice)), color = MoriColorPrimitives.globalText, style = MoriTypography.caption,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

private val studioSwatches = listOf(0xFF526CDB, 0xFF45B7AC, 0xFF3C774D, 0xFF835AB4,
    0xFFD77DA4, 0xFFDA8565, 0xFFEDBF6D, 0xFFF4E4CB).map(Long::toInt)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioColorInput(label: Int, color: Int, text: String, change: (String) -> Unit) {
    val parsed = studioColor(text)
    val field = stringResource(label)
    val shape = RoundedCornerShape(17.dp)
    val ink = MoriColorPrimitives.globalText
    Column(Modifier.fillMaxWidth().clip(shape).background(MoriColorPrimitives.surface).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(field, color = ink, style = MoriTypography.secondary, fontWeight = FontWeight.SemiBold)
        BasicTextField(text, { next -> if (next.length <= 7) change(next) },
            modifier = Modifier.fillMaxWidth().guideAnchor(field, GuideKind.Field).semantics { contentDescription = field },
            singleLine = true, textStyle = MoriTypography.body.copy(color = ink, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(MoriColorPrimitives.warm), decorationBox = { input ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(MoriColorPrimitives.cream)
                    .heightIn(min = 45.dp).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.size(24.dp).background(Color(color), RoundedCornerShape(7.dp)))
                    Text("#", color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
                    Box(Modifier.weight(1f)) { input() }
                }
            })
        if (parsed == null) Text(stringResource(R.string.studio_color_format), color = MoriColorPrimitives.deepWarm, style = MoriTypography.caption)
        FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (swatch in studioSwatches) {
                val rgb = rgbText(swatch)
                val selected = parsed == swatch
                Box(Modifier.size(44.dp).clip(CircleShape).selectable(selected, role = Role.RadioButton) {
                    change(rgb)
                }.semantics { contentDescription = "$field · #$rgb" }, contentAlignment = Alignment.Center) {
                    val outline = if (selected) MoriColorPrimitives.globalText else MoriColorPrimitives.globalSecondaryText.copy(alpha = .30f)
                    val shape = RoundedCornerShape(9.dp)
                    Box(Modifier.size(29.dp).border(if (selected) 2.dp else 1.dp, outline, shape)
                        .padding(if (selected) 4.dp else 2.dp).background(Color(swatch), RoundedCornerShape(6.dp)))
                }
            }
        }
    }
}

private fun rgbText(color: Int): String = String.format(Locale.ROOT, "%06X", color and 0xFFFFFF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioRange(label: Int, value: Int, enabled: Boolean = true, change: (Int) -> Unit) {
    val press = remember { MutableInteractionSource() }
    val dragging by press.collectIsDraggedAsState()
    val pressed by press.collectIsPressedAsState()
    val grip = animateFloatAsState(if (pressed || dragging) 1f else 0f, MoriMotion.stiff(), label = "studio slider grip")
    val name = stringResource(label)
    val percent = stringResource(R.string.camera_strength_percent, value)
    val ink = MoriColorPrimitives.globalText
    val active = MoriColorPrimitives.warm
    val base = MoriColorPrimitives.globalSecondaryText.copy(alpha = .22f)
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(MoriColorPrimitives.surface).padding(start = 13.dp, end = 13.dp, top = 11.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), color = ink, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
            Text(percent, Modifier.clip(RoundedCornerShape(9.dp)).background(MoriColorPrimitives.softWarm)
                .padding(horizontal = 8.dp, vertical = 3.dp), color = MoriColorPrimitives.deepWarm, style = MoriTypography.caption,
                fontWeight = FontWeight.Bold)
        }
        Slider(value = value / 100f, onValueChange = { change((it * 100f).roundToInt()) }, enabled = enabled,
            interactionSource = press, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).guideAnchor(name).semantics {
                contentDescription = name; stateDescription = percent
            }, thumb = {
                Canvas(Modifier.size(30.dp, 38.dp)) {
                    val width = (12f + 5f * grip.value).dp.toPx()
                    val height = 25.dp.toPx()
                    val point = Offset(center.x - width / 2, center.y - height / 2)
                    drawRoundRect(active.copy(alpha = if (enabled) 1f else .44f), point, Size(width, height), CornerRadius(width / 2))
                    drawLine(Color.White, Offset(center.x, center.y - 5.dp.toPx()), Offset(center.x, center.y + 5.dp.toPx()),
                        2.dp.toPx(), StrokeCap.Round)
                }
            }, track = { state ->
                Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    val gap = 2.dp.toPx()
                    val segment = (size.width - gap * 19) / 20f
                    if (segment <= 0f) return@Canvas
                    for (index in 0..19) {
                        val cell = if (rtl) 19 - index else index
                        val level = (state.value * 20 - index).coerceIn(0f, 1f)
                        val height = (if (index % 5 == 4) 12.dp else 8.dp).toPx()
                        drawRoundRect(lerp(base, active.copy(alpha = if (enabled) 1f else .38f), level),
                            Offset((segment + gap) * cell, center.y - height / 2f), Size(segment, height), CornerRadius(segment / 2))
                    }
                }
            })
    }
}

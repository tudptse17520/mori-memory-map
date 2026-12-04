package com.mori.memorymap.feature.capture

import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.feature.onboarding.GuidedPanel
import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives as Ink
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CameraToolsSheet(state: CaptureUiState, plus: Boolean, viewModel: CaptureViewModel, onStudio: (() -> Unit)? = null, close: () -> Unit) {
    MoriBottomSheet(onDismissRequest = close, containerColor = Ink.surface, contentColor = Ink.globalText) {
        GuidedPanel(if (onStudio == null) "camera-tools" else "camera-tools-plus") {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.camera_filters), Modifier.weight(1f).semantics { heading() },
                        style = MoriTypography.h2, color = Ink.globalText)
                    MoriSheetButton(stringResource(R.string.camera_tools_done), close,
                        Modifier.guideAnchor(R.string.camera_tools_done), prominent = true, glyph = SheetGlyph.Check)
                }
                Spacer(Modifier.height(12.dp))
                if (onStudio != null) {
                    MoriSheetButton(stringResource(R.string.studio_title), onStudio,
                        Modifier.fillMaxWidth().guideAnchor(R.string.studio_title, R.string.studio_plus_description),
                        glyph = SheetGlyph.Right)
                    Spacer(Modifier.height(10.dp))
                }
                ChoiceRows(CameraLook.entries, minCell = 54, modifier = Modifier.fillMaxWidth().guideAnchor(R.string.camera_filters, R.string.guide_preview_filter)) { look ->
                    LookTile(look, look == state.look, plus, state.strength) {
                        viewModel.setTools(look, state.strength, state.booth, state.guides, plus)
                    }
                }
                AnimatedVisibility(visible = state.look != CameraLook.Original) {
                    FilterStrengthControl(state.strength) { strength ->
                        viewModel.setTools(state.look, strength, state.booth, state.guides, plus)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.camera_booth), Modifier.semantics { heading() },
                    style = MoriTypography.title, color = Ink.globalText)
                Spacer(Modifier.height(8.dp))
                ChoiceRows(BoothMode.entries, minCell = 82, modifier = Modifier.fillMaxWidth().guideAnchor(R.string.camera_booth, kind = GuideKind.Choice)) { mode ->
                    BoothTile(mode, mode == state.booth, plus) {
                        viewModel.setTools(state.look, state.strength, mode, state.guides, plus)
                    }
                }
                AnimatedVisibility(state.booth != BoothMode.Single) {
                    BoothStyles(state.booth, state.boothStyle, viewModel::decorateBooth)
                }
                Spacer(Modifier.height(14.dp))
                val guides = stringResource(R.string.camera_guides)
                Row(Modifier.fillMaxWidth().guideAnchor(guides, GuideKind.Toggle).clip(RoundedCornerShape(18.dp)).background(Ink.background)
                    .toggleable(value = state.guides, role = Role.Switch) {
                        viewModel.setTools(state.look, state.strength, state.booth, it, plus)
                    }.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val gridInk = Ink.globalSecondaryText
                    Canvas(Modifier.size(19.dp)) {
                        for (part in 1..2) {
                            val at = size.width * part / 3f
                            drawLine(gridInk, Offset(at, 0f), Offset(at, size.height), 1.5.dp.toPx(), StrokeCap.Round)
                            drawLine(gridInk, Offset(0f, at), Offset(size.width, at), 1.5.dp.toPx(), StrokeCap.Round)
                        }
                    }
                    Text(guides, Modifier.weight(1f).padding(horizontal = 10.dp),
                        style = MoriTypography.body, color = Ink.globalText)
                    Switch(checked = state.guides, onCheckedChange = null,
                        colors = SwitchDefaults.colors(checkedTrackColor = Ink.warmFill, checkedThumbColor = Color.White))
                }
            }
        }
    }
}

@Composable
private fun BoothStyles(mode: BoothMode, style: BoothStyle, change: (BoothStyle) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BoothHeading(R.string.booth_paper_title)
        BoothChoices(BoothPaper.entries, style.paper, minCell = 86, modifier = Modifier.fillMaxWidth().guideAnchor(R.string.booth_paper_title,
            R.string.booth_style_guide, GuideKind.Choice)) { paper ->
            DecorationTile(paper.label, paper == style.paper, { change(style.copy(paper = paper)) }) {
                Canvas(Modifier.size(width = 50.dp, height = 34.dp).clip(RoundedCornerShape(5.dp))) {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawBoothPaper(paper, size.width.toInt(), size.height.toInt())
                        canvas.nativeCanvas.drawBoothTrim(style.trim, paper.ink.toInt(), size.width, size.height, 6.dp.toPx())
                    }
                    val rows = mode.count / mode.columns
                    val step = size.height / (rows + .3f)
                    val width = size.width * .62f / mode.columns
                    repeat(mode.count) { i ->
                        drawRoundRect(Color(paper.ink).copy(alpha = .25f),
                            Offset(size.width * .19f + (i % mode.columns) * width, (i / mode.columns + .15f) * step),
                            Size(width - 1.5.dp.toPx(), step * .81f), CornerRadius(2.dp.toPx()))
                    }
                }
            }
        }
        BoothHeading(R.string.booth_trim_title)
        BoothChoices(BoothTrim.entries, style.trim, minCell = 82, modifier = Modifier.fillMaxWidth().guideAnchor(R.string.booth_trim_title,
            R.string.booth_style_guide, GuideKind.Choice)) { trim ->
            DecorationTile(trim.label, trim == style.trim, { change(style.copy(trim = trim)) }) {
                val ink = Ink.deepWarm
                Canvas(Modifier.size(28.dp)) {
                    drawIntoCanvas { canvas ->
                        val art = canvas.nativeCanvas
                        val scale = size.minDimension * .38f
                        art.save()
                        art.translate(center.x, center.y)
                        art.scale(scale, scale)
                        art.drawBoothTrimMark(trim, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = ink.toArgb()
                        })
                        art.restore()
                    }
                }
            }
        }
        BoothHeading(R.string.booth_props_title)
        Text(stringResource(R.string.booth_props_hint), color = Ink.globalSecondaryText, style = MoriTypography.caption)
        BoothChoices(BoothProp.entries, style.prop, minCell = 82, modifier = Modifier.fillMaxWidth().guideAnchor(R.string.booth_props_title,
            R.string.booth_props_hint, GuideKind.Choice)) { prop ->
            DecorationTile(prop.label, prop == style.prop, { change(style.copy(prop = prop)) }) {
                Canvas(Modifier.size(width = 54.dp, height = 40.dp)) {
                    drawCircle(Color(0xFFFFE9CF), 15.dp.toPx(), Offset(center.x, size.height * .57f))
                    listOf(-1, 1).forEach { sign ->
                        drawCircle(Color(0xFF574139), 1.2.dp.toPx(), Offset(center.x + sign * 5.dp.toPx(), size.height * .52f))
                    }
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawBoothProp(prop, BoothFace(.5f, .52f, .20f, 0f), size.width, size.height)
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> BoothChoices(items: List<T>, current: T, minCell: Int, modifier: Modifier, tile: @Composable (T) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val first = items.take(6)
    val hasExtraSelection = current !in first
    val more = items.drop(first.size)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChoiceRows(if (!expanded && hasExtraSelection) first + current else first, minCell, Modifier.fillMaxWidth(), tile)
        AnimatedVisibility(expanded, enter = fadeIn(tween(180)) + androidx.compose.animation.expandVertically(),
            exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkVertically()) {
            ChoiceRows(more, minCell, Modifier.fillMaxWidth(), tile)
        }
        if (more.isNotEmpty()) MoriSheetButton(
            if (expanded) stringResource(R.string.booth_less) else stringResource(R.string.booth_more,
                more.size - if (hasExtraSelection) 1 else 0),
            { expanded = !expanded }, Modifier.align(Alignment.End), glyph = if (expanded) null else SheetGlyph.Plus)
    }
}

@Composable
private fun BoothHeading(label: Int) {
    Text(stringResource(label), Modifier.semantics { heading() }, style = MoriTypography.title, color = Ink.globalText)
}

@Composable
private fun DecorationTile(label: Int, selected: Boolean, choose: () -> Unit, art: @Composable () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) Ink.softWarm else Ink.background, MoriMotion.stiff(), label = "boothDecoration")
    val shape = RoundedCornerShape(15.dp)
    Column(Modifier.fillMaxWidth().moriPress(touch).clip(shape).background(fill)
        .border(1.dp, if (selected) Ink.warm else Color.Transparent, shape)
        .selectable(selected, touch, indication = null, role = Role.RadioButton, onClick = choose)
        .padding(horizontal = 3.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) { art() }
        Text(stringResource(label), textAlign = TextAlign.Center, style = MoriTypography.caption,
            color = if (selected) Ink.deepWarm else Ink.globalText)
    }
}

@Composable
internal fun BoothPropOverlay(prop: BoothProp, targets: List<TrackedBoothFace>) {
    AnimatedVisibility(targets.isNotEmpty(), enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
        val anchors = targets.map { tracked -> key(tracked.id) {
            val face = tracked.face
            val motion = tween<Float>(130)
            val x = animateFloatAsState(face.x, motion, label = "propX")
            val y = animateFloatAsState(face.y, motion, label = "propY")
            val eyes = animateFloatAsState(face.eyes, motion, label = "propScale")
            val angle = animateFloatAsState(face.roll, motion, label = "propAngle")
            val anchor = { BoothFace(x.value, y.value, eyes.value, angle.value) }
            anchor
        } }
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas { canvas ->
                anchors.forEach { anchor -> canvas.nativeCanvas.drawBoothProp(prop, anchor(), size.width, size.height) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterStrengthControl(value: Float, onChange: (Float) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val dragged by interaction.collectIsDraggedAsState()
    val touch = animateFloatAsState(if (pressed || dragged) 1f else 0f, MoriMotion.stiff(), label = "strengthTouch")
    val name = stringResource(R.string.camera_strength_label)
    val percent = stringResource(R.string.camera_strength_percent, (value * 100).roundToInt())
    val accent = Ink.warm
    val ink = Ink.deepWarm
    val paper = Ink.surface
    val muted = Ink.globalSecondaryText
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp))
        .background(Ink.background).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MoriTypography.secondary,
                fontWeight = FontWeight.SemiBold, color = Ink.globalText)
            Text(percent, Modifier.clip(CircleShape).background(Ink.softWarm).padding(horizontal = 10.dp, vertical = 2.dp),
                style = MoriTypography.caption, fontWeight = FontWeight.Bold, color = ink)
        }
        Slider(value = value, onValueChange = onChange, interactionSource = interaction,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).guideAnchor(name, body = stringResource(R.string.guide_preview_filter)).semantics {
                contentDescription = name
                stateDescription = percent
            },
            thumb = {
                Canvas(Modifier.size(36.dp)) {
                    val t = touch.value
                    drawCircle(accent.copy(alpha = .09f + .09f * t), (14f + 3f * t).dp.toPx())
                    drawCircle(accent, (10f + 2f * t).dp.toPx())
                    drawCircle(paper, (7f + t).dp.toPx())
                    drawCircle(accent, (2.3f + t).dp.toPx())
                }
            },
            track = { slider ->
                // Slider handles pointer, keyboard, RTL and accessibility input.
                Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                    val width = size.width
                    val height = 8.dp.toPx()
                    val top = center.y - height / 2
                    val radius = CornerRadius(height / 2)
                    val active = width * slider.value.coerceIn(0f, 1f)
                    val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                    val start = if (rtl) width - active else 0f
                    drawRoundRect(muted.copy(alpha = .16f), Offset(0f, top), Size(width, height), radius)
                    if (active > 0f) {
                        val ramp = Brush.horizontalGradient(
                            if (rtl) listOf(ink, accent) else listOf(accent, ink), startX = start, endX = start + active)
                        drawRoundRect(ramp, Offset(start, top), Size(active, height), radius)
                    }
                    for (i in 1 until 20) {
                        val fraction = i / 20f
                        val x = width * if (rtl) 1f - fraction else fraction
                        val major = i % 5 == 0
                        val half = (if (major) 2.1.dp else 1.dp).toPx()
                        val color = if (fraction <= slider.value) paper.copy(alpha = .75f) else muted.copy(alpha = .54f)
                        drawLine(color, Offset(x, center.y - half), Offset(x, center.y + half),
                            1.dp.toPx(), StrokeCap.Round)
                    }
                }
            })
    }
}

/** Keep every option visible. At larger text sizes, use another row instead of clipping its name. */
@Composable
private fun <T> ChoiceRows(choices: List<T>, minCell: Int, modifier: Modifier, tile: @Composable (T) -> Unit) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(modifier.selectableGroup()) {
        val columns = ((maxWidth.value + 6f) / (minCell * fontScale + 6f)).toInt().coerceIn(1, choices.size)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            choices.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { item -> Box(Modifier.weight(1f)) { tile(item) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun LookTile(look: CameraLook, selected: Boolean, plus: Boolean, strength: Float, choose: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    val outline by animateColorAsState(if (selected) Ink.warm else Color.Transparent, MoriMotion.stiff(), label = "filterRing")
    val zoom by animateFloatAsState(if (selected) 1.09f else 1f, MoriMotion.soft(), label = "filterZoom")
    val amount = if (selected) strength else 1f
    val filter = remember(look, amount) { ColorFilter.colorMatrix(ColorMatrix(look.matrix(amount))) }
    val label = stringResource(if (look.plus) R.string.camera_film_short else look.label)
    Column(Modifier.fillMaxWidth().moriPress(press).clip(shape)
        .selectable(selected, interactionSource = press, indication = null, enabled = !look.plus || plus,
            role = Role.RadioButton, onClick = choose), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(58.dp).border(2.dp, outline, shape).padding(3.dp).clip(RoundedCornerShape(11.dp))) {
            Image(painterResource(R.drawable.onboarding_photo_beach), null, modifier = Modifier.fillMaxSize()
                .graphicsLayer { scaleX = zoom; scaleY = zoom }, contentScale = ContentScale.Crop, colorFilter = filter)
            if (look.plus) TierMark(Modifier.align(Alignment.BottomCenter))
            androidx.compose.animation.AnimatedVisibility(selected, Modifier.align(Alignment.TopEnd).padding(3.dp)) {
                Box(Modifier.size(16.dp).background(Ink.warmFill, CircleShape), contentAlignment = Alignment.Center) {
                    Tick(Color.White, Modifier.size(10.dp))
                }
            }
        }
        Text(label, Modifier.padding(top = 3.dp, bottom = 3.dp), style = MoriTypography.caption,
            textAlign = TextAlign.Center, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Ink.warm else Ink.globalText)
    }
}

@Composable
private fun BoothTile(mode: BoothMode, selected: Boolean, plus: Boolean, choose: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) Ink.softWarm else Ink.background, MoriMotion.stiff(), label = "boothFill")
    val outline by animateColorAsState(if (selected) Ink.warm else Ink.globalSecondaryText.copy(alpha = .23f),
        MoriMotion.stiff(), label = "boothOutline")
    val tilt by animateFloatAsState(if (selected) -7f else 0f, MoriMotion.soft(), label = "boothPrint")
    val shape = RoundedCornerShape(17.dp)
    Column(Modifier.fillMaxWidth().moriPress(press).clip(shape).background(fill).border(1.dp, outline, shape)
        .selectable(selected, press, indication = null, enabled = !mode.plus || plus, role = Role.RadioButton, onClick = choose)
        .padding(horizontal = 3.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.Center) {
            val ink = if (selected) Ink.warm else Ink.globalSecondaryText
            Canvas(Modifier.size(32.dp).graphicsLayer { rotationZ = tilt }) {
                val rows = mode.count / mode.columns
                val cell = when (mode) { BoothMode.Single -> 15.dp; BoothMode.Strip -> 6.dp; BoothMode.Grid -> 9.dp
                    BoothMode.Cuts4 -> 5.dp; BoothMode.Duo -> 9.dp; BoothMode.Six -> 6.dp }.toPx()
                val gap = 1.5.dp.toPx()
                val w = mode.columns * (cell + gap) + gap
                val h = rows * (cell + gap) + gap * 2
                val left = (size.width - w) / 2f
                val top = (size.height - h) / 2f
                drawRoundRect(ink, Offset(left, top), Size(w, h), androidx.compose.ui.geometry.CornerRadius(gap))
                for (i in 0 until mode.count) {
                    drawRect(Color.White, Offset(left + gap + (i % mode.columns) * (cell + gap),
                        top + gap + (i / mode.columns) * (cell + gap)), Size(cell, cell))
                }
            }
            if (mode.plus) Icon(painterResource(R.drawable.line_icon_lock), stringResource(R.string.camera_plus_tier),
                Modifier.align(Alignment.TopEnd).padding(end = 4.dp).size(13.dp), tint = Ink.globalSecondaryText)
        }
        Text(stringResource(if (mode.plus) R.string.camera_grid_short else mode.label), style = MoriTypography.caption,
            color = if (selected) Ink.warm else Ink.globalText, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TierMark(modifier: Modifier) {
    Text(stringResource(R.string.camera_plus_tier), modifier.clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
        .background(Color(0xE937291A)).padding(horizontal = 3.dp), color = Color(0xFFFFDCA1),
        style = MoriTypography.caption, fontWeight = FontWeight.Bold)
}

@Composable
private fun Tick(ink: Color, modifier: Modifier) {
    Canvas(modifier) {
        val turn = Offset(size.width * .39f, size.height * .70f)
        val stroke = size.minDimension * .15f
        drawLine(ink, Offset(size.width * .12f, size.height * .46f), turn, stroke, StrokeCap.Round)
        drawLine(ink, turn, Offset(size.width * .89f, size.height * .23f), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun CameraGuides() {
    Canvas(Modifier.fillMaxSize()) {
        val ink = Color.White.copy(alpha = .54f)
        for (part in 1..2) {
            val x = size.width * part / 3f
            val y = size.height * part / 3f
            drawLine(ink, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            drawLine(ink, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
    }
}

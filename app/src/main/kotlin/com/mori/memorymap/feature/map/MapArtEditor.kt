package com.mori.memorymap.feature.map

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography

/**
 * The custom map style's editor (owner 2026-11-17), under the style cards: twenty presets to start from, then sliders for
 * the hues, colour strength, contrast, light and dark, how much of the map shows through, a background colour and a
 * texture. Every change shows on the map at once and is kept.
 */
@Composable
internal fun CustomArtEditor() {
    val context = LocalContext.current
    val spec by CustomArt.spec.collectAsState()
    fun set(next: CustomArtSpec) = CustomArt.set(context, next)
    fun paint(change: MapArtPaint.() -> MapArtPaint) = set(spec.copy(paint = spec.paint.change()))
    // Sliders: shown while moving, kept when the finger lifts.
    fun slide(change: MapArtPaint.() -> MapArtPaint) = CustomArt.preview(spec.copy(paint = spec.paint.change()))
    val done = { CustomArt.save(context) }
    Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading(R.string.art_editor_presets)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ArtPresets.forEach { preset ->
                val on = preset.spec == spec
                val name = stringResource(preset.name)
                Column(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface)
                    .clickable(role = Role.RadioButton) { set(preset.spec) }.semantics { selected = on; contentDescription = name }
                    .padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                        preset.swatch.forEach { c -> Box(Modifier.size(20.dp).clip(CircleShape).background(c).border(1.dp, Color.White, CircleShape)) }
                    }
                    Text(name, color = MoriColorPrimitives.globalText, style = MoriTypography.caption)
                }
            }
        }
        Heading(R.string.art_editor_tune)
        // Each track shows what it does (owner 2026-11-17: a more beautiful, eye-catching slider).
        val vivid = vividOf(spec.paint.background)
        Tune(R.string.art_editor_hue, spec.paint.hueRotate, -180f..180f, Rainbow, ::degrees, done) { v -> slide { copy(hueRotate = v) } }
        Tune(R.string.art_editor_saturation, spec.paint.saturation, -1f..1f, listOf(Color(0xFF9A9A9A), vivid), ::signedPercent, done) { v ->
            slide { copy(saturation = v) }
        }
        Tune(R.string.art_editor_contrast, spec.paint.contrast, -1f..1f, listOf(Color(0xFFC9C9C9), Color(0xFF7A7A7A), Color(0xFF111111)),
            ::signedPercent, done) { v -> slide { copy(contrast = v) } }
        Tune(R.string.art_editor_light, spec.paint.brightnessMax, 0f..1f, listOf(Color(0xFF3A3A3A), Color.White), ::percent, done) { v ->
            slide { copy(brightnessMax = v) }
        }
        Tune(R.string.art_editor_dark, spec.paint.brightnessMin, 0f..1f, listOf(Color.Black, Color(0xFF9A9A9A)), ::percent, done) { v ->
            slide { copy(brightnessMin = v) }
        }
        Tune(R.string.art_editor_opacity, spec.paint.opacity, 0.2f..1f, listOf(spec.paint.background.copy(alpha = 0.25f), vivid), ::percent, done) { v ->
            slide { copy(opacity = v) }
        }
        Heading(R.string.art_editor_background)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ArtBackgrounds.forEach { c ->
                val on = c == spec.paint.background
                Box(Modifier.size(32.dp).clip(CircleShape).background(c)
                    .border(if (on) 3.dp else 1.dp, if (on) MoriColorPrimitives.deepWarm else MoriColorPrimitives.hairline, CircleShape)
                    .clickable(role = Role.RadioButton) { paint { copy(background = c) } }.semantics { selected = on })
            }
        }
        Heading(R.string.art_editor_texture)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ArtTexture.entries.forEach { t ->
                val on = t == spec.texture
                Text(stringResource(textureName(t)), Modifier.clip(CircleShape)
                    .background(if (on) MoriColorPrimitives.deepWarm else MoriColorPrimitives.surface)
                    .clickable(role = Role.RadioButton) { set(spec.copy(texture = t)) }.semantics { selected = on }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                    color = if (on) Color.White else MoriColorPrimitives.globalText, style = MoriTypography.caption, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Heading(@StringRes text: Int) {
    Text(stringResource(text), Modifier.padding(top = 4.dp).semantics { heading() }, color = MoriColorPrimitives.globalText,
        style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Tune(@StringRes label: Int, value: Float, range: ClosedFloatingPointRange<Float>, track: List<Color>, shown: (Float) -> String,
    onDone: () -> Unit, onChange: (Float) -> Unit) {
    val name = stringResource(label)
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(name, Modifier.weight(1f), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
            Text(shown(value), color = MoriColorPrimitives.globalText, style = MoriTypography.caption, fontWeight = FontWeight.SemiBold)
        }
        com.mori.memorymap.designsystem.MoriGlowSlider(value, onChange, track, name, shown, range = range, onValueChangeFinished = onDone)
    }
}

private val Rainbow = listOf(Color(0xFFFF4D4D), Color(0xFFFFA23A), Color(0xFFFFE14D), Color(0xFF55D66B), Color(0xFF3CC7E8),
    Color(0xFF4D6BFF), Color(0xFFA35BFF), Color(0xFFFF4DC4), Color(0xFFFF4D4D))

private fun degrees(v: Float) = "${if (v >= 0) "+" else ""}${v.toInt()}°"
private fun percent(v: Float) = "${(v * 100).toInt()}%"
private fun signedPercent(v: Float) = "${if (v >= 0) "+" else ""}${(v * 100).toInt()}%"

/** The background's hue at full strength (the colour-strength track ends in it). */
private fun vividOf(c: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], 0.85f, 0.9f)))
}

@StringRes
private fun textureName(t: ArtTexture): Int = when (t) {
    ArtTexture.None -> R.string.art_texture_none
    ArtTexture.Paper -> R.string.art_paper
    ArtTexture.Watercolor -> R.string.art_watercolor
    ArtTexture.Neon -> R.string.art_neon
    ArtTexture.Ink -> R.string.art_ink
    ArtTexture.Blossom -> R.string.art_blossom
    ArtTexture.Blueprint -> R.string.art_blueprint
    ArtTexture.Gold -> R.string.art_gold
}

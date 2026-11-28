package com.mori.memorymap.feature.map

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.mori.memorymap.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * "Bản đồ nghệ thuật" made one's own (owner 2026-11-17: customise the whole map, with many colour presets). The map's
 * tiles are pictures, so a style is how they are painted: the turn of their hues, how strong and how contrasted their
 * colours are, how light or dark, how much shows over a background colour, and a texture drawn over them. [MapArt.Custom]
 * takes all of these from [CustomArt]; presets fill them in, and every slider moves them on.
 */

/** One made-up style: the tiles' paint and the texture over them. */
@Immutable
data class CustomArtSpec(val paint: MapArtPaint, val texture: ArtTexture)

/** A ready-made custom style, with its name. */
@Immutable
data class ArtPreset(@StringRes val name: Int, val spec: CustomArtSpec) {
    /** Three colours to show it by: its background, and the background turned by its hue, lighter and darker. */
    val swatch: List<Color> get() = listOf(spec.paint.background, tint(spec.paint, 0.35f), tint(spec.paint, 0.75f))
}

private fun tint(p: MapArtPaint, at: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(p.background.toArgb(), hsv)
    val hue = ((hsv[0] + p.hueRotate + 180f * at) % 360f + 360f) % 360f
    val sat = (0.35f + 0.5f * (p.saturation + 1f) / 2f).coerceIn(0f, 1f)
    val value = (p.brightnessMin + (p.brightnessMax - p.brightnessMin) * at).coerceIn(0.08f, 1f)
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
}

private fun spec(min: Float, max: Float, hue: Float, sat: Float, contrast: Float, bg: Long, texture: ArtTexture = ArtTexture.None, opacity: Float = 1f) =
    CustomArtSpec(MapArtPaint(min, max, hue, sat, contrast, Color(bg), opacity), texture)

/** The presets, many and different (owner 2026-11-17: "thật nhiều mẫu"). */
val ArtPresets: List<ArtPreset> = listOf(
    ArtPreset(R.string.art_preset_sunset, spec(0.1f, 1f, -24f, 0.45f, 0.05f, 0xFFFFE3CC)),
    ArtPreset(R.string.art_preset_ocean, spec(0.08f, 0.95f, 150f, 0.3f, 0.1f, 0xFFD6ECF5)),
    ArtPreset(R.string.art_preset_forest, spec(0.06f, 0.92f, 70f, 0.25f, 0.12f, 0xFFDDEBD6)),
    ArtPreset(R.string.art_preset_lavender, spec(0.12f, 1f, 220f, -0.1f, -0.05f, 0xFFECE4F7)),
    ArtPreset(R.string.art_preset_mint, spec(0.12f, 1f, 110f, -0.2f, -0.1f, 0xFFE2F5EE)),
    ArtPreset(R.string.art_preset_sakura, spec(0.15f, 1f, -40f, 0.1f, -0.15f, 0xFFFCE6EE, ArtTexture.Blossom)),
    ArtPreset(R.string.art_preset_desert, spec(0.14f, 0.96f, 18f, -0.3f, 0f, 0xFFF1E0C3, ArtTexture.Paper)),
    ArtPreset(R.string.art_preset_midnight, spec(0.92f, 0.08f, 200f, 0.1f, 0.25f, 0xFF0D1426)),
    ArtPreset(R.string.art_preset_cyber, spec(0.95f, 0.04f, 280f, 0.6f, 0.3f, 0xFF140321, ArtTexture.Neon)),
    ArtPreset(R.string.art_preset_mono, spec(0.05f, 1f, 0f, -1f, 0.3f, 0xFFF2F2F2)),
    ArtPreset(R.string.art_preset_charcoal, spec(0.9f, 0.1f, 0f, -1f, 0.2f, 0xFF1C1C1E)),
    ArtPreset(R.string.art_preset_sepia, spec(0.12f, 0.95f, 30f, -0.7f, 0.05f, 0xFFEADCC3, ArtTexture.Paper)),
    ArtPreset(R.string.art_preset_lagoon, spec(0.1f, 1f, 170f, 0.55f, 0.1f, 0xFFD2F3F0, ArtTexture.Watercolor)),
    ArtPreset(R.string.art_preset_autumn, spec(0.08f, 0.94f, -45f, 0.5f, 0.12f, 0xFFF6DEC6)),
    ArtPreset(R.string.art_preset_arctic, spec(0.2f, 1f, 185f, -0.55f, -0.2f, 0xFFEFF6FA)),
    ArtPreset(R.string.art_preset_royal, spec(0.9f, 0.1f, 235f, 0.35f, 0.25f, 0xFF161036, ArtTexture.Gold)),
    ArtPreset(R.string.art_preset_lemon, spec(0.14f, 1f, 45f, 0.35f, -0.05f, 0xFFFFF6C9)),
    ArtPreset(R.string.art_preset_coral, spec(0.12f, 1f, -15f, 0.55f, 0f, 0xFFFFDCD3, ArtTexture.Watercolor)),
    ArtPreset(R.string.art_preset_jade, spec(0.85f, 0.12f, 120f, 0.35f, 0.2f, 0xFF0E2A22)),
    ArtPreset(R.string.art_preset_vintage, spec(0.1f, 0.92f, 12f, -0.45f, -0.1f, 0xFFE9DFC9, ArtTexture.Ink)),
)

/** Background colours to pick from in the editor. */
val ArtBackgrounds: List<Color> = listOf(0xFFF7F1E6, 0xFFFFE3CC, 0xFFFCE6EE, 0xFFECE4F7, 0xFFD6ECF5, 0xFFE2F5EE, 0xFFDDEBD6, 0xFFFFF6C9,
    0xFFF1E0C3, 0xFFF2F2F2, 0xFF1C1C1E, 0xFF0D1426, 0xFF161036, 0xFF140321, 0xFF0E2A22, 0xFF3A1C12).map { Color(it) }

/**
 * The custom style in use, kept on this device (a look, not a memory). [spec] is the chosen style (the editor reads it);
 * [paint] is what the map shows, which also follows a slider while it moves ([preview]) without changing [spec], so
 * neither the editor nor the map's composable recomposes on every step (QA 2026-11-17: 6–7.5 % janky frames).
 */
object CustomArt {
    private val mutable = MutableStateFlow(ArtPresets.first().spec)
    val spec: StateFlow<CustomArtSpec> = mutable.asStateFlow()
    private val live = MutableStateFlow(ArtPresets.first().spec.paint)
    val paint: StateFlow<MapArtPaint> = live.asStateFlow()
    @Volatile private var pending: CustomArtSpec? = null
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences("map-art-custom", Context.MODE_PRIVATE)
        val raw = p.getString("spec", null) ?: return
        decodeSpec(raw)?.let { mutable.value = it; live.value = it.paint }
    }

    fun set(context: Context, spec: CustomArtSpec) {
        pending = null
        mutable.value = spec
        live.value = spec.paint
        save(context)
    }

    /** While a slider moves: shown on the map at once, chosen and kept when the finger lifts ([save]). */
    fun preview(spec: CustomArtSpec) {
        pending = spec
        live.value = spec.paint
    }

    fun save(context: Context) {
        pending?.let { mutable.value = it; pending = null }
        context.getSharedPreferences("map-art-custom", Context.MODE_PRIVATE).edit().putString("spec", encodeSpec(mutable.value)).apply()
    }
}

/** A spec as one line of text, and back (null when it cannot be read). Pure. */
fun encodeSpec(s: CustomArtSpec): String = with(s.paint) {
    listOf(brightnessMin, brightnessMax, hueRotate, saturation, contrast, opacity).joinToString(",") + "," +
        background.toArgb().toString() + "," + s.texture.name
}

fun decodeSpec(raw: String): CustomArtSpec? {
    val p = raw.split(',')
    if (p.size != 8) return null
    val n = p.take(6).map { it.toFloatOrNull() ?: return null }
    val bg = p[6].toIntOrNull() ?: return null
    val texture = ArtTexture.entries.firstOrNull { it.name == p[7] } ?: return null
    return CustomArtSpec(MapArtPaint(n[0], n[1], n[2], n[3], n[4], Color(bg), n[5]), texture)
}

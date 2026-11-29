package com.mori.memorymap.feature.map

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.mori.memorymap.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How the raster tiles are painted: MapLibre raster paint properties (brightness levels, hue turn, saturation,
 * contrast) and the colour under the tiles. Nothing is downloaded: every style is the same Vietmap raster, repainted.
 */
@Immutable
data class MapArtPaint(
    val brightnessMin: Float,
    val brightnessMax: Float,
    val hueRotate: Float,
    val saturation: Float,
    val contrast: Float,
    val background: Color,
    /** How much of the tiles shows over [background] (the blueprint lets its blue through). */
    val opacity: Float = 1f,
)

/** Linear blend of two paints at [t] (0 = [from], 1 = [to]); the hue turns the short way. Pure. */
fun lerpArtPaint(from: MapArtPaint, to: MapArtPaint, t: Float): MapArtPaint {
    fun mix(a: Float, b: Float) = a + (b - a) * t
    var dh = (to.hueRotate - from.hueRotate) % 360f
    if (dh > 180f) dh -= 360f
    if (dh < -180f) dh += 360f
    return MapArtPaint(mix(from.brightnessMin, to.brightnessMin), mix(from.brightnessMax, to.brightnessMax),
        from.hueRotate + dh * t, mix(from.saturation, to.saturation), mix(from.contrast, to.contrast),
        lerp(from.background, to.background, t), mix(from.opacity, to.opacity))
}

/** The background as MapLibre's "#RRGGBB" (MapLibre takes no alpha here). Pure. */
fun MapArtPaint.backgroundHex(): String = String.format("#%06X", background.toArgb() and 0xFFFFFF)

/** "#RRGGBB" as an opaque colour (no Android call, so it is testable on the JVM). Pure. */
internal fun hexColor(hex: String): Color = Color(0xFF000000 or hex.removePrefix("#").toLong(16))

/** What is laid over the map, generated once in code (no image files): see MapArtOverlay. */
enum class ArtTexture { None, Paper, Watercolor, Neon, Ink, Blossom, Blueprint, Gold }

/**
 * "Bản đồ nghệ thuật" (Mori+, owner request 2026-11-12): the map in a style of its own. [Classic] follows the app's
 * light/dark palette; the others keep their look in both. [swatch] colours the picker's miniature.
 */
enum class MapArt(@StringRes val label: Int, @StringRes val description: Int, private val baseTexture: ArtTexture,
    val swatch: List<Color>) {
    Classic(R.string.art_classic, R.string.art_classic_body, ArtTexture.None,
        listOf(Color(0xFFF7F1E6), Color(0xFFB8D8F0), Color(0xFFE8C9A0))),
    Paper(R.string.art_paper, R.string.art_paper_body, ArtTexture.Paper,
        listOf(Color(0xFFEAD9B5), Color(0xFFB79B6B), Color(0xFF7A5C3A))),
    Watercolor(R.string.art_watercolor, R.string.art_watercolor_body, ArtTexture.Watercolor,
        listOf(Color(0xFFF3EEE6), Color(0xFF9CC9E8), Color(0xFFF2A7B5))),
    Neon(R.string.art_neon, R.string.art_neon_body, ArtTexture.Neon,
        listOf(Color(0xFF0B0820), Color(0xFF00E5FF), Color(0xFFFF2BD6))),
    Ink(R.string.art_ink, R.string.art_ink_body, ArtTexture.Ink,
        listOf(Color(0xFFF4F1EA), Color(0xFF8C8C8C), Color(0xFF1E1E1E))),
    Blossom(R.string.art_blossom, R.string.art_blossom_body, ArtTexture.Blossom,
        listOf(Color(0xFFFBEFF1), Color(0xFFF6B8C8), Color(0xFFB7D9C4))),
    Blueprint(R.string.art_blueprint, R.string.art_blueprint_body, ArtTexture.Blueprint,
        listOf(Color(0xFF1B4F8C), Color(0xFF7FB3E8), Color(0xFFEAF4FF))),
    GoldNoir(R.string.art_gold, R.string.art_gold_body, ArtTexture.Gold,
        listOf(Color(0xFF0E0B07), Color(0xFF6E5A2E), Color(0xFFE8C46A))),
    /** One's own (owner 2026-11-17): every colour and the texture chosen in the editor, from many presets. */
    Custom(R.string.art_custom, R.string.art_custom_body, ArtTexture.None,
        listOf(Color(0xFFFF8A65), Color(0xFF7E57C2), Color(0xFF26A69A)));

    /** The texture over the tiles; the custom style's comes from its editor. */
    val texture: ArtTexture get() = if (this == Custom) CustomArt.spec.value.texture else baseTexture

    /** The raster paint of this style; [dark] matters only for [Classic]. Pure. */
    fun paint(dark: Boolean): MapArtPaint = when (this) {
        Classic -> mapRasterPaint(dark).let {
            MapArtPaint(it.brightnessMin, it.brightnessMax, it.hueRotate, it.saturation, 0f,
                hexColor(if (dark) MAP_DARK_BACKGROUND_COLOR else MAP_BACKGROUND_COLOR))
        }
        Paper -> MapArtPaint(0.16f, 0.95f, 24f, -0.62f, -0.05f, Color(0xFFEAD9B5))
        Watercolor -> MapArtPaint(0.12f, 1f, -8f, 0.32f, -0.22f, Color(0xFFF3EEE6))
        Neon -> MapArtPaint(0.94f, 0.05f, 212f, 0.35f, 0.22f, Color(0xFF0B0820))
        Ink -> MapArtPaint(0.04f, 1f, 0f, -1f, 0.42f, Color(0xFFF4F1EA))
        Blossom -> MapArtPaint(0.06f, 1f, -28f, -0.18f, -0.16f, Color(0xFFFBEFF1))
        Blueprint -> MapArtPaint(0f, 1f, 0f, -1f, 0.35f, Color(0xFF1B4F8C), opacity = 0.42f)
        GoldNoir -> MapArtPaint(0.93f, 0.04f, 0f, -1f, 0.28f, Color(0xFF0E0B07))
        Custom -> CustomArt.paint.value
    }

    companion object {
        fun of(name: String?): MapArt = entries.firstOrNull { it.name == name } ?: Classic
    }
}

/**
 * The chosen style, on this device only (a look, not a memory). Process-wide so the map and Mori+ agree, and a
 * one-shot request for the map to open its picker (Mori+ → "Bản đồ nghệ thuật").
 */
class MapArtStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("map-art", Context.MODE_PRIVATE)
    init { CustomArt.load(context) }
    private val chosen = MutableStateFlow(MapArt.of(prefs.getString(KEY, null)))
    val art: StateFlow<MapArt> = chosen.asStateFlow()
    private val picker = MutableStateFlow(false)
    val pickerRequested: StateFlow<Boolean> = picker.asStateFlow()

    fun choose(art: MapArt) {
        chosen.value = art
        prefs.edit().putString(KEY, art.name).apply()
    }

    fun requestPicker() { picker.value = true }
    fun pickerShown() { picker.value = false }

    companion object {
        private const val KEY = "art"
        @Volatile private var instance: MapArtStore? = null
        fun of(context: Context): MapArtStore = instance ?: synchronized(this) {
            instance ?: MapArtStore(context.applicationContext).also { instance = it }
        }
    }
}

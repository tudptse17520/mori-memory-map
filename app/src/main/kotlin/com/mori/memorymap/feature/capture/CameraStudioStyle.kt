package com.mori.memorymap.feature.capture

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.mori.memorymap.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal enum class StudioFrame(@StringRes val title: Int) {
    Silk(R.string.studio_frame_silk), Halo(R.string.studio_frame_halo), Corners(R.string.studio_frame_corners),
    Film(R.string.studio_frame_film), None(R.string.studio_none)
}

internal enum class StudioOrnament(@StringRes val title: Int) {
    None(R.string.studio_none), Petals(R.string.studio_petals), Leaves(R.string.studio_leaves),
    Stars(R.string.studio_stars), Bubbles(R.string.studio_bubbles), Fireflies(R.string.studio_fireflies),
    Rain(R.string.studio_rain), Snow(R.string.studio_snow)
}

internal enum class StudioPlacement(@StringRes val title: Int) {
    Corners(R.string.studio_place_corners), Sides(R.string.studio_place_sides), Bottom(R.string.studio_place_bottom)
}

internal enum class StudioIcon(@StringRes val title: Int) {
    Camera(R.string.studio_icon_camera), Lens(R.string.studio_icon_lens), Spark(R.string.studio_icon_spark),
    Instant(R.string.studio_icon_instant)
}

internal enum class StudioBackdrop(@StringRes val title: Int) {
    Aurora(R.string.studio_bg_aurora), Silk(R.string.studio_bg_silk), Ripples(R.string.studio_bg_ripples),
    Still(R.string.studio_bg_still)
}

@Immutable
internal data class StudioStyle(
    val enabled: Boolean = false,
    val top: Int = 0xFF485FCF.toInt(),
    val bottom: Int = 0xFF32B6AA.toInt(),
    val accent: Int = 0xFFCFDEFF.toInt(),
    val backdrop: StudioBackdrop = StudioBackdrop.Aurora,
    val frame: StudioFrame = StudioFrame.Silk,
    val ornament: StudioOrnament = StudioOrnament.Stars,
    val particles: StudioOrnament = StudioOrnament.Fireflies,
    val placement: StudioPlacement = StudioPlacement.Corners,
    val icon: StudioIcon = StudioIcon.Camera,
    val intensity: Int = 55,
    val speed: Int = 45,
    val moving: Boolean = true,
)

internal enum class StudioPreset(@StringRes val title: Int, val style: StudioStyle) {
    Tidal(R.string.studio_preset_tidal, StudioStyle(true)),
    Spring(R.string.studio_preset_spring, StudioStyle(true, 0xFFAD528C.toInt(), 0xFFE47764.toInt(), 0xFFFFC7DA.toInt(),
        StudioBackdrop.Silk, StudioFrame.Halo, StudioOrnament.Petals, StudioOrnament.Petals, StudioPlacement.Sides, StudioIcon.Instant)),
    Forest(R.string.studio_preset_forest, StudioStyle(true, 0xFF1D6967.toInt(), 0xFF808E3B.toInt(), 0xFFDAF5AC.toInt(),
        StudioBackdrop.Aurora, StudioFrame.Corners, StudioOrnament.Leaves, StudioOrnament.Fireflies, StudioPlacement.Bottom, StudioIcon.Lens)),
    Cosmos(R.string.studio_preset_cosmos, StudioStyle(true, 0xFF2B3F98.toInt(), 0xFF8B3FB9.toInt(), 0xFFBDEBFF.toInt(),
        StudioBackdrop.Ripples, StudioFrame.Halo, StudioOrnament.Stars, StudioOrnament.Stars, StudioPlacement.Corners, StudioIcon.Spark)),
    Film(R.string.studio_preset_film, StudioStyle(true, 0xFF9A3F2D.toInt(), 0xFFCD8D3D.toInt(), 0xFFFFE0A5.toInt(),
        StudioBackdrop.Silk, StudioFrame.Film, StudioOrnament.None, StudioOrnament.Fireflies, StudioPlacement.Sides, StudioIcon.Instant)),
    Winter(R.string.studio_preset_winter, StudioStyle(true, 0xFF3767AB.toInt(), 0xFF4CA9CD.toInt(), 0xFFD5F7FF.toInt(),
        StudioBackdrop.Ripples, StudioFrame.Corners, StudioOrnament.Snow, StudioOrnament.Snow, StudioPlacement.Corners, StudioIcon.Lens)),
    Rain(R.string.studio_preset_rain, StudioStyle(true, 0xFF37638E.toInt(), 0xFF526588.toInt(), 0xFFA9D8EC.toInt(),
        StudioBackdrop.Ripples, StudioFrame.Silk, StudioOrnament.Bubbles, StudioOrnament.Rain, StudioPlacement.Bottom, StudioIcon.Camera)),
    Coral(R.string.studio_preset_coral, StudioStyle(true, 0xFFC14F5E.toInt(), 0xFFBD7B59.toInt(), 0xFFFFD7B3.toInt(),
        StudioBackdrop.Silk, StudioFrame.Halo, StudioOrnament.Bubbles, StudioOrnament.Bubbles, StudioPlacement.Sides, StudioIcon.Spark))
}

internal class CameraStudioStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("camera-studio", Context.MODE_PRIVATE)
    private inline fun <reified T : Enum<T>> choice(key: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == prefs.getString(key, null) } ?: fallback

    private val saved = MutableStateFlow(StudioStyle(
        enabled = prefs.getBoolean("enabled", false),
        top = prefs.getInt("top", StudioStyle().top),
        bottom = prefs.getInt("bottom", StudioStyle().bottom),
        accent = prefs.getInt("accent", StudioStyle().accent),
        backdrop = choice("backdrop", StudioBackdrop.Aurora),
        frame = choice("frame", StudioFrame.Silk),
        ornament = choice("ornament", StudioOrnament.Stars),
        particles = choice("particles", StudioOrnament.Fireflies),
        placement = choice("placement", StudioPlacement.Corners),
        icon = choice("icon", StudioIcon.Camera),
        intensity = prefs.getInt("intensity", 55).coerceIn(0, 100),
        speed = prefs.getInt("speed", 45).coerceIn(0, 100),
        moving = prefs.getBoolean("moving", true),
    ))
    val style = saved.asStateFlow()

    fun set(style: StudioStyle) {
        prefs.edit().putBoolean("enabled", style.enabled).putInt("top", style.top).putInt("bottom", style.bottom)
            .putInt("accent", style.accent).putString("backdrop", style.backdrop.name).putString("frame", style.frame.name)
            .putString("ornament", style.ornament.name).putString("particles", style.particles.name)
            .putString("placement", style.placement.name).putString("icon", style.icon.name)
            .putInt("intensity", style.intensity).putInt("speed", style.speed).putBoolean("moving", style.moving).apply()
        saved.value = style
    }

    companion object {
        @Volatile private var instance: CameraStudioStore? = null
        fun of(context: Context): CameraStudioStore = instance ?: synchronized(this) {
            instance ?: CameraStudioStore(context.applicationContext).also { instance = it }
        }
    }
}

internal class CameraStudioViewModel(private val store: CameraStudioStore) : ViewModel() {
    private val draft = MutableStateFlow(store.style.value)
    val state = draft.asStateFlow()
    fun edit(change: (StudioStyle) -> StudioStyle) { draft.update(change) }
    fun apply() { store.set(draft.value) }
}

private val rgbHex = Regex("[0-9A-Fa-f]{6}")

internal fun studioColor(value: String): Int? =
    value.removePrefix("#").takeIf(rgbHex::matches)?.toIntOrNull(16)?.or(0xFF000000.toInt())

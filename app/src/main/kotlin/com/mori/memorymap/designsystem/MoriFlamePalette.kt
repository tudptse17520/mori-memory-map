package com.mori.memorymap.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The colours of one flame. [hueOffset] non-null makes it shimmer through the hues (the celestial flame of every year
 * past the second); the stored colours are then only its starting point.
 */
@Immutable
data class FlamePalette(
    val tip: Color,
    val body: Color,
    val base: Color,
    val coreTop: Color,
    val coreBase: Color,
    val spark: Color,
    val halo: Color,
    val hueOffset: Float? = null,
) {
    /** The colours at [seconds]: itself, or for a shimmering flame the hues of that moment. */
    fun at(seconds: Float): FlamePalette {
        val offset = hueOffset ?: return this
        val hue = (seconds * SHIMMER_DEGREES_PER_SECOND + offset) % 360f
        fun hsv(shift: Float, saturation: Float, value: Float) = Color.hsv((hue + shift) % 360f, saturation, value)
        return copy(tip = hsv(0f, 0.28f, 1f), body = hsv(40f, 0.62f, 1f), base = hsv(85f, 0.78f, 0.96f),
            coreTop = Color.White, coreBase = hsv(20f, 0.18f, 1f), spark = hsv(180f, 0.3f, 1f), halo = hsv(40f, 0.62f, 1f))
    }

    private companion object {
        const val SHIMMER_DEGREES_PER_SECOND = 36f
    }
}

/**
 * One flame colour per milestone (owner request 2026-11-11): the flame changes when a streak passes 3, 7, 30, 100 and
 * 365 days, and from the second year on it shimmers, starting from a different hue each year.
 */
enum class FlameTier(val fromDays: Int, val palette: FlamePalette) {
    /** Before the first milestone: the Figma streak gradient (Mori Camera / Premium Warm Gradient). */
    Ember(0, FlamePalette(Color(0xFFFFC45E), Color(0xFFFF9470), Color(0xFFFF547C), Color(0xFFFFF3C4), Color(0xFFFFC45E),
        Color(0xFFFFD27A), Color(0xFFFF9470))),
    Gold(3, FlamePalette(Color(0xFFFFF3A0), Color(0xFFFFD447), Color(0xFFFF9A1F), Color(0xFFFFFFF2), Color(0xFFFFE98A),
        Color(0xFFFFF0A0), Color(0xFFFFC93C))),
    Rose(7, FlamePalette(Color(0xFFFFC2E2), Color(0xFFFF6FB1), Color(0xFFE8337E), Color(0xFFFFF0F6), Color(0xFFFFB0D4),
        Color(0xFFFFC6E0), Color(0xFFFF6FB1))),
    Violet(30, FlamePalette(Color(0xFFE4C8FF), Color(0xFFB37BFF), Color(0xFF7A3CE8), Color(0xFFF7EEFF), Color(0xFFD7B5FF),
        Color(0xFFE9D4FF), Color(0xFFA66BFF))),
    Azure(100, FlamePalette(Color(0xFFD6F4FF), Color(0xFF5EC8FF), Color(0xFF2F6BFF), Color(0xFFFFFFFF), Color(0xFFB8EBFF),
        Color(0xFFCFF2FF), Color(0xFF4FB4FF))),
    Aurora(365, FlamePalette(Color(0xFFD2FFE9), Color(0xFF3EE6B0), Color(0xFF0FA3A3), Color(0xFFF2FFFA), Color(0xFFA8F5DA),
        Color(0xFFC9FFEA), Color(0xFF36D9A8))),
    Celestial(730, FlamePalette(Color(0xFFFFFFFF), Color(0xFFFFD6F5), Color(0xFF9FB4FF), Color(0xFFFFFFFF), Color(0xFFF0F4FF),
        Color(0xFFE6FBFF), Color(0xFFC9B8FF), hueOffset = 0f));

    companion object {
        private const val YEAR_DAYS = 365
        private const val HUE_STEP_PER_YEAR = 72f

        /** The tier a run of [days] has reached. Pure. */
        fun of(days: Int): FlameTier = entries.last { it.fromDays <= days }
    }

    /** This tier's colours for a run of [days]: each year past the second starts its shimmer from a new hue. Pure. */
    fun paletteFor(days: Int): FlamePalette =
        if (this != Celestial) palette else palette.copy(hueOffset = ((days / YEAR_DAYS - 2).coerceAtLeast(0) * HUE_STEP_PER_YEAR) % 360f)
}

/** Shortcut: the palette for a run of [days]. Pure. */
fun flamePalette(days: Int): FlamePalette = FlameTier.of(days).paletteFor(days)

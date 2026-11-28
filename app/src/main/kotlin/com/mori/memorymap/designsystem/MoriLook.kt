package com.mori.memorymap.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * A colour palette for the whole app (Mori+, owner 2026-11-16: "make the app your own"). Only the accent family changes
 * (the sapphire of the approved look): [accent] in light, [accentDark] in dark, and [ramp], the four stops of the brand
 * gradient. Every other tone is worked out from them, and pushed until text keeps ≥ 4.5:1 on its base in both palettes.
 * [credit]: the open palette it comes from, if any (MIT; named in Licences).
 */
@Immutable
data class MoriAccentPalette(val id: String, val accent: Color, val accentDark: Color, val ramp: List<Color>, val credit: String? = null)

/** How the screens' background is drawn (the approved calm background unless chosen otherwise). */
enum class MoriBackdropKind { Calm, Plain, Gradient, Aurora, Dots, Waves, Mesh, Stars, Paper }

@Immutable
data class MoriBackdropStyle(val id: String, val kind: MoriBackdropKind, val colors: List<Color> = emptyList(), val darkColors: List<Color> = colors)

/** The person's look: null parts keep the approved design. Set by [MoriPalette.look]. */
@Immutable
data class MoriLook(val palette: MoriAccentPalette? = null, val backdrop: MoriBackdropStyle? = null)

private fun c(hex: Long) = Color(hex)

/** WCAG contrast ratio of [a] on [b]. Pure. */
fun contrast(a: Color, b: Color): Float {
    val l1 = a.luminance() + 0.05f
    val l2 = b.luminance() + 0.05f
    return if (l1 > l2) l1 / l2 else l2 / l1
}

/** [color] moved towards black (on a light [base]) or white (on a dark one) until it reaches [ratio] on [base]. Pure. */
fun ensureContrast(color: Color, base: Color, ratio: Float = 4.5f): Color {
    val target = if (base.luminance() > 0.4f) Color.Black else Color.White
    var t = 0f
    var out = color
    while (contrast(out, base) < ratio && t < 1f) { t += 0.04f; out = lerp(color, target, t) }
    return out
}

/** The tones the app uses, worked out from a palette for light ([dark] false) or dark. Pure. */
data class AccentTones(val warm: Color, val deep: Color, val soft: Color, val fill: Color, val background: Color, val cream: Color,
    val lightPeach: Color, val softPeach: Color, val onRamp: Color)

private val LightBase = Color(0xFFF7F9FF)
private val DarkBase = Color(0xFF0D111E)

fun accentTones(p: MoriAccentPalette, dark: Boolean): AccentTones {
    val accent = if (dark) p.accentDark else p.accent
    val background = if (dark) accent.copy(alpha = 0.08f).compositeOver(DarkBase) else accent.copy(alpha = 0.04f).compositeOver(Color.White)
    val warm = ensureContrast(accent, background)
    val deep = if (dark) ensureContrast(lerp(warm, Color.White, 0.25f), background, 7f) else ensureContrast(lerp(warm, Color.Black, 0.25f), background, 7f)
    val soft = if (dark) accent.copy(alpha = 0.22f).compositeOver(DarkBase) else accent.copy(alpha = 0.12f).compositeOver(Color.White)
    // A fill under white text: dark enough for 4.5:1 with white in both palettes.
    var fill = p.accent
    var t = 0f
    while (contrast(Color.White, fill) < 4.5f && t < 1f) { t += 0.04f; fill = lerp(p.accent, Color.Black, t) }
    val middle = p.ramp.getOrElse(1) { accent }
    val onRamp = if (contrast(Color.White, middle) >= contrast(Color(0xFF1B1405), middle)) Color.White else Color(0xFF1B1405)
    return AccentTones(warm, deep, soft, fill, background,
        cream = if (dark) accent.copy(alpha = 0.06f).compositeOver(DarkBase) else accent.copy(alpha = 0.03f).compositeOver(Color.White),
        lightPeach = if (dark) accent.copy(alpha = 0.16f).compositeOver(DarkBase) else accent.copy(alpha = 0.10f).compositeOver(Color.White),
        softPeach = if (dark) accent.copy(alpha = 0.26f).compositeOver(DarkBase) else accent.copy(alpha = 0.18f).compositeOver(Color.White),
        onRamp = onRamp)
}

private fun ramp(vararg hex: Long) = hex.map { c(it) }

/**
 * The palettes: Mori's own first, then well-known open palettes (MIT-licensed colour schemes: Catppuccin, Nord, Dracula,
 * Rosé Pine, Tokyo Night, Gruvbox, Solarized, Everforest, Kanagawa, One Dark), then Mori's moods.
 */
val MoriAccentPalettes: List<MoriAccentPalette> = listOf(
    MoriAccentPalette("sapphire", c(0xFF2546D6), c(0xFF8FA8FF), ramp(0xFF4A68EE, 0xFF3354E0, 0xFF3B5BEA, 0xFF1F38B8)),
    MoriAccentPalette("catppuccin_latte", c(0xFF8839EF), c(0xFFCBA6F7), ramp(0xFFEA76CB, 0xFF8839EF, 0xFF7287FD, 0xFF1E66F5), "Catppuccin"),
    MoriAccentPalette("catppuccin_mocha", c(0xFF7287FD), c(0xFFB4BEFE), ramp(0xFFF5C2E7, 0xFFCBA6F7, 0xFF89B4FA, 0xFF74C7EC), "Catppuccin"),
    MoriAccentPalette("nord", c(0xFF5E81AC), c(0xFF88C0D0), ramp(0xFF8FBCBB, 0xFF88C0D0, 0xFF81A1C1, 0xFF5E81AC), "Nord"),
    MoriAccentPalette("dracula", c(0xFF7C4DDB), c(0xFFBD93F9), ramp(0xFFFF79C6, 0xFFBD93F9, 0xFF8BE9FD, 0xFF6272A4), "Dracula"),
    MoriAccentPalette("rose_pine", c(0xFFB4637A), c(0xFFEBBCBA), ramp(0xFFEBBCBA, 0xFFEB6F92, 0xFFC4A7E7, 0xFF31748F), "Rosé Pine"),
    MoriAccentPalette("rose_pine_dawn", c(0xFF907AA9), c(0xFFC4A7E7), ramp(0xFFD7827E, 0xFFB4637A, 0xFF907AA9, 0xFF56949F), "Rosé Pine"),
    MoriAccentPalette("tokyo_night", c(0xFF3D59A1), c(0xFF7AA2F7), ramp(0xFFBB9AF7, 0xFF7AA2F7, 0xFF7DCFFF, 0xFF2AC3DE), "Tokyo Night"),
    MoriAccentPalette("gruvbox", c(0xFFAF3A03), c(0xFFFE8019), ramp(0xFFFABD2F, 0xFFFE8019, 0xFFFB4934, 0xFFD3869B), "Gruvbox"),
    MoriAccentPalette("solarized", c(0xFF268BD2), c(0xFF6CA9DC), ramp(0xFFB58900, 0xFFCB4B16, 0xFF6C71C4, 0xFF268BD2), "Solarized"),
    MoriAccentPalette("everforest", c(0xFF5C8A3A), c(0xFFA7C080), ramp(0xFFA7C080, 0xFF83C092, 0xFF7FBBB3, 0xFFDBBC7F), "Everforest"),
    MoriAccentPalette("kanagawa", c(0xFF957FB8), c(0xFF7E9CD8), ramp(0xFFE6C384, 0xFFFFA066, 0xFF957FB8, 0xFF7E9CD8), "Kanagawa"),
    MoriAccentPalette("one_dark", c(0xFF4078F2), c(0xFF61AFEF), ramp(0xFFE5C07B, 0xFFC678DD, 0xFF61AFEF, 0xFF56B6C2), "One Dark"),
    MoriAccentPalette("sakura", c(0xFFD6336C), c(0xFFF783AC), ramp(0xFFFFC9DE, 0xFFF783AC, 0xFFE64980, 0xFFC2255C)),
    MoriAccentPalette("ocean", c(0xFF0B7285), c(0xFF66D9E8), ramp(0xFF99E9F2, 0xFF3BC9DB, 0xFF1098AD, 0xFF0B7285)),
    MoriAccentPalette("forest", c(0xFF2B8A3E), c(0xFF8CE99A), ramp(0xFFB2F2BB, 0xFF69DB7C, 0xFF37B24D, 0xFF2B8A3E)),
    MoriAccentPalette("sunset", c(0xFFD9480F), c(0xFFFFA94D), ramp(0xFFFFD43B, 0xFFFF922B, 0xFFF76707, 0xFFE8590C)),
    MoriAccentPalette("lavender", c(0xFF7048E8), c(0xFFB197FC), ramp(0xFFD0BFFF, 0xFFB197FC, 0xFF845EF7, 0xFF6741D9)),
    MoriAccentPalette("midnight", c(0xFF364FC7), c(0xFF91A7FF), ramp(0xFF748FFC, 0xFF5C7CFA, 0xFF4263EB, 0xFF364FC7)),
    MoriAccentPalette("coffee", c(0xFF7B4F2C), c(0xFFD9B99B), ramp(0xFFE6CCB2, 0xFFDDB892, 0xFFB08968, 0xFF7F5539)),
    MoriAccentPalette("mint", c(0xFF087F5B), c(0xFF63E6BE), ramp(0xFF96F2D7, 0xFF38D9A9, 0xFF12B886, 0xFF087F5B)),
    MoriAccentPalette("cherry", c(0xFFC92A2A), c(0xFFFF8787), ramp(0xFFFFA8A8, 0xFFFF6B6B, 0xFFF03E3E, 0xFFC92A2A)),
    MoriAccentPalette("lemon", c(0xFF946C00), c(0xFFFFD43B), ramp(0xFFFFEC99, 0xFFFFD43B, 0xFFFAB005, 0xFFF08C00)),
    MoriAccentPalette("monochrome", c(0xFF343A40), c(0xFFCED4DA), ramp(0xFFADB5BD, 0xFF868E96, 0xFF495057, 0xFF212529)),
    MoriAccentPalette("ruby", c(0xFFA61E4D), c(0xFFFAA2C1), ramp(0xFFF06595, 0xFFD6336C, 0xFFC2255C, 0xFFA61E4D)),
    MoriAccentPalette("emerald", c(0xFF2F9E44), c(0xFF69DB7C), ramp(0xFF8CE99A, 0xFF51CF66, 0xFF2F9E44, 0xFF2B8A3E)),
    MoriAccentPalette("amethyst", c(0xFF9C36B5), c(0xFFE599F7), ramp(0xFFEEBEFA, 0xFFDA77F2, 0xFFBE4BDB, 0xFF9C36B5)),
    MoriAccentPalette("coral_reef", c(0xFFE8590C), c(0xFFFF8787), ramp(0xFFFFC078, 0xFFFF8787, 0xFFFF6B6B, 0xFF3BC9DB)),
    MoriAccentPalette("aurora", c(0xFF1C7ED6), c(0xFF74C0FC), ramp(0xFF63E6BE, 0xFF4DABF7, 0xFF9775FA, 0xFFF783AC)),
    MoriAccentPalette("peach", c(0xFFC2410C), c(0xFFFDBA74), ramp(0xFFFED7AA, 0xFFFDBA74, 0xFFFB923C, 0xFFEA580C)),
)

/** The backgrounds: the approved calm one, then plain, gradients (in the spirit of the open uiGradients set) and drawn ones. */
val MoriBackdrops: List<MoriBackdropStyle> = listOf(
    MoriBackdropStyle("calm", MoriBackdropKind.Calm),
    MoriBackdropStyle("plain", MoriBackdropKind.Plain),
    MoriBackdropStyle("sunrise", MoriBackdropKind.Gradient, ramp(0xFFFFF1EB, 0xFFACE0F9), ramp(0xFF1B1F3A, 0xFF0D2538)),
    MoriBackdropStyle("peach", MoriBackdropKind.Gradient, ramp(0xFFFFECD2, 0xFFFCB69F), ramp(0xFF2A1A14, 0xFF3A1F18)),
    MoriBackdropStyle("lagoon", MoriBackdropKind.Gradient, ramp(0xFFE0F7FA, 0xFFB2EBF2, 0xFF80DEEA), ramp(0xFF06232B, 0xFF0A3540)),
    MoriBackdropStyle("lilac", MoriBackdropKind.Gradient, ramp(0xFFF3E7FF, 0xFFE0C3FC, 0xFFC2E9FB), ramp(0xFF1D1530, 0xFF16213A)),
    MoriBackdropStyle("mojito", MoriBackdropKind.Gradient, ramp(0xFFE8FFF1, 0xFFC3F5D6, 0xFFA8E6CF), ramp(0xFF0D241A, 0xFF12301F)),
    MoriBackdropStyle("dusk", MoriBackdropKind.Gradient, ramp(0xFFFFE6E6, 0xFFD9AFD9, 0xFF97D9E1), ramp(0xFF221326, 0xFF102A33)),
    MoriBackdropStyle("aurora", MoriBackdropKind.Aurora, ramp(0xFF6EE7B7, 0xFF60A5FA, 0xFFC084FC), ramp(0xFF0F766E, 0xFF1D4ED8, 0xFF7E22CE)),
    MoriBackdropStyle("mesh", MoriBackdropKind.Mesh, ramp(0xFFFFD6E8, 0xFFC9E4FF, 0xFFFFF1C1, 0xFFD5F5E3), ramp(0xFF3B1A2E, 0xFF13294B, 0xFF3A3010, 0xFF123A26)),
    MoriBackdropStyle("dots", MoriBackdropKind.Dots),
    MoriBackdropStyle("waves", MoriBackdropKind.Waves),
    MoriBackdropStyle("stars", MoriBackdropKind.Stars, ramp(0xFFEEF2FF, 0xFFE0E7FF), ramp(0xFF070B1E, 0xFF141B3D)),
    MoriBackdropStyle("paper", MoriBackdropKind.Paper, ramp(0xFFFBF6EC), ramp(0xFF1C1914)),
)

fun accentPalette(id: String?): MoriAccentPalette? = MoriAccentPalettes.firstOrNull { it.id == id }?.takeIf { it.id != "sapphire" }
fun backdropStyle(id: String?): MoriBackdropStyle? = MoriBackdrops.firstOrNull { it.id == id }?.takeIf { it.kind != MoriBackdropKind.Calm }

/** The look being shown: read as snapshot state, so a change repaints every open screen at once. */
object MoriLookState {
    var look: MoriLook by mutableStateOf(MoriLook())
    private var cachedKey: Pair<String, Boolean>? = null
    private var cached: AccentTones? = null

    /** The palette's tones for the current light/dark, worked out once per change (tokens are read on every frame). */
    internal val tones: AccentTones?
        get() {
            val p = look.palette ?: return null
            val key = p.id to MoriPalette.dark
            if (key != cachedKey) { cached = accentTones(p, key.second); cachedKey = key }
            return cached
        }
    internal val ramp: List<Color>? get() = look.palette?.ramp

    fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMoriBackdropOf(style: MoriBackdropStyle) = drawMoriBackdrop(style)
}

/**
 * Draws a chosen background over the whole box: still pictures only (gradients, glows, dots, waves, stars, paper), never
 * an animation, so a screen at rest draws nothing (smoothness first). Colours follow light/dark.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMoriBackdrop(style: MoriBackdropStyle) {
    val dark = MoriPalette.dark
    val base = MoriColorPrimitives.background
    val accent = MoriColorPrimitives.warm
    val colors = if (dark) style.darkColors else style.colors
    val w = size.width
    val h = size.height
    fun glow(color: Color, cx: Float, cy: Float, r: Float, alpha: Float) = drawCircle(
        androidx.compose.ui.graphics.Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
            androidx.compose.ui.geometry.Offset(cx, cy), r), r, androidx.compose.ui.geometry.Offset(cx, cy))
    when (style.kind) {
        MoriBackdropKind.Calm, MoriBackdropKind.Plain -> drawRect(base)
        MoriBackdropKind.Gradient -> drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(colors.ifEmpty { listOf(base, base) }))
        MoriBackdropKind.Aurora -> {
            drawRect(base)
            colors.forEachIndexed { i, col -> glow(col, w * (0.2f + 0.3f * i), h * (0.15f + 0.22f * i), maxOf(w, h) * 0.55f, if (dark) 0.35f else 0.45f) }
        }
        MoriBackdropKind.Mesh -> {
            drawRect(base)
            val spots = listOf(0f to 0f, 1f to 0.15f, 0.1f to 0.85f, 0.95f to 1f)
            colors.forEachIndexed { i, col -> val (x, y) = spots[i % spots.size]; glow(col, w * x, h * y, maxOf(w, h) * 0.6f, if (dark) 0.55f else 0.85f) }
        }
        MoriBackdropKind.Dots -> {
            drawRect(base)
            val step = 22.dp.toPx()
            val r = 1.6.dp.toPx()
            var y = step / 2
            while (y < h) { var x = step / 2; while (x < w) { drawCircle(accent.copy(alpha = 0.16f), r, androidx.compose.ui.geometry.Offset(x, y)); x += step }; y += step }
        }
        MoriBackdropKind.Waves -> {
            drawRect(base)
            for (band in 0 until 3) {
                val path = androidx.compose.ui.graphics.Path()
                val top = h * (0.55f + band * 0.14f)
                path.moveTo(0f, top)
                var x = 0f
                while (x <= w) { path.lineTo(x, top + kotlin.math.sin(x / w * 6.283f * 1.3f + band) * h * 0.025f); x += 8f }
                path.lineTo(w, h); path.lineTo(0f, h); path.close()
                drawPath(path, accent.copy(alpha = 0.05f + band * 0.03f))
            }
        }
        MoriBackdropKind.Stars -> {
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(colors.ifEmpty { listOf(base, base) }))
            for (i in 0 until 90) {
                val x = ((i * 0.618034f) % 1f) * w
                val y = ((i * 0.381966f * 1.7f) % 1f) * h
                val r = (0.6f + (i % 5) * 0.35f) * density
                drawCircle((if (dark) Color.White else accent).copy(alpha = 0.25f + (i % 4) * 0.12f), r, androidx.compose.ui.geometry.Offset(x, y))
            }
        }
        MoriBackdropKind.Paper -> {
            drawRect(colors.firstOrNull() ?: base)
            val step = 28.dp.toPx()
            var y = step
            while (y < h) { drawLine(accent.copy(alpha = 0.07f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(w, y), 1f); y += step }
        }
    }
}

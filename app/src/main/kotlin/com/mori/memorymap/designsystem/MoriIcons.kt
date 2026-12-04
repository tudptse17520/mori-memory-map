package com.mori.memorymap.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Mori's bottom-bar line icons (owner request 2026-11-11: modern icons; the Profile rows use `line_icon_*` drawables). A 24-unit grid, rounded
 * 2.35-unit strokes, drawn as vectors so they stay crisp at any size and take any tint. The shapes follow Lucide
 * (https://lucide.dev, ISC licence, credited in the licences page). Each tab icon also has a [fill] shape: the selected
 * tab shows it softly behind its outline.
 */
object MoriIcons {
    // Bottom bar.
    val MapPin: ImageVector by lazy { line(PIN, circle(12f, 10f, 3f)) }
    val MapPinFill: ImageVector by lazy { fill(PIN) }
    val Clock: ImageVector by lazy { line(circle(12f, 12f, 10f), "M12 6.5V12l3.5 2") }
    val ClockFill: ImageVector by lazy { fill(circle(12f, 12f, 10f)) }
    val Friends: ImageVector by lazy {
        line("M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2", circle(9f, 7f, 4f), "M22 21v-2a4 4 0 0 0-3-3.87",
            "M16 3.13a4 4 0 0 1 0 7.75")
    }
    val FriendsFill: ImageVector by lazy { fill("M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2z", circle(9f, 7f, 4f)) }
    val Profile: ImageVector by lazy { line(circle(12f, 12f, 10f), circle(12f, 10f, 3.5f), "M6.4 19.1a6 6 0 0 1 11.2 0") }
    val ProfileFill: ImageVector by lazy { fill(circle(12f, 12f, 10f)) }
    val Camera: ImageVector by lazy {
        line("M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3z", circle(12f, 13f, 3.5f))
    }

}

private const val PIN =
    "M20 10c0 4.99-5.54 10.19-7.4 11.8a1 1 0 0 1-1.2 0C9.54 20.19 4 14.99 4 10a8 8 0 0 1 16 0"
/** A circle as path data (two arcs), for the icon builders. Pure. */
internal fun circle(cx: Float, cy: Float, r: Float): String = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

private fun builder() = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)

/** Outlines in black: a tint recolours them, and the rounded caps and joins keep the soft Mori look. */
internal fun line(vararg paths: String): ImageVector = builder().apply {
    paths.forEach { d ->
        addPath(PathParser().parsePathString(d).toNodes(), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2.35f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }
}.build()

/** Solid shapes in black, drawn softly behind an outline for a selected tab. */
internal fun fill(vararg paths: String): ImageVector = builder().apply {
    paths.forEach { d -> addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black)) }
}.build()

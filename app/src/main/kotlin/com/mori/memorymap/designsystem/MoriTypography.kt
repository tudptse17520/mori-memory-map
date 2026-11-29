package com.mori.memorymap.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R

/**
 * Approved Inter styles from Foundations 7:2 / 12:32 and the design contract.
 * Only verified properties are set; tracking/alignment remain unspecified.
 * Sizes use sp so the host's system font scaling continues to apply.
 * Line boxes follow Figma: every line is the full line height with the glyphs centred (half-leading on both sides),
 * and the first/last line are not trimmed, so a text box is lines × line height like the Figma text node (UI01).
 * Glyphs are laid out linearly with sub-pixel positions (TextMotion.Animated), like Figma's text renderer; the hinted
 * default snaps every advance to whole pixels and drifts along a line (UI01 measurement, same rule as CoreLabel).
 */
@Immutable
object MoriTypography {
    private val figmaLineBox = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

    /** The approved Inter. */
    val inter = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
    )

    /**
     * The font every style uses: Inter, or the one the person chose (Mori+, owner 2026-11-16). Snapshot state, so a
     * change re-lays every open screen at once.
     */
    var fontFamily: FontFamily by androidx.compose.runtime.mutableStateOf(inter)

    val display get() = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSynthesis = FontSynthesis.None,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        lineHeightStyle = figmaLineBox,
        textMotion = TextMotion.Animated,
    )
    val h1 get() = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSynthesis = FontSynthesis.None,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        lineHeightStyle = figmaLineBox,
        textMotion = TextMotion.Animated,
    )
    val h2 get() = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSynthesis = FontSynthesis.None,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        lineHeightStyle = figmaLineBox,
        textMotion = TextMotion.Animated,
    )
    val title get() = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSynthesis = FontSynthesis.None,
        fontSize = 18.sp,
        lineHeight = 26.sp,
        lineHeightStyle = figmaLineBox,
        textMotion = TextMotion.Animated,
    )
    val body get() = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSynthesis = FontSynthesis.None,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        lineHeightStyle = figmaLineBox,
        textMotion = TextMotion.Animated,
    )
    val secondary get() = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSynthesis = FontSynthesis.None,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        lineHeightStyle = figmaLineBox,
        textMotion = TextMotion.Animated,
    )
    val caption get() = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSynthesis = FontSynthesis.None,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        lineHeightStyle = figmaLineBox,
        textMotion = TextMotion.Animated,
    )
    val button get() = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSynthesis = FontSynthesis.None,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        lineHeightStyle = figmaLineBox,
        textMotion = TextMotion.Animated,
    )
}

package com.mori.memorymap.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R

/**
 * The colour of an icon tile (owner request 2026-11-11: more modern icons for the Profile, Settings and Privacy rows).
 * Each is a soft two-tone fill with a deeper ink for the line icon, in the Mori warm family plus a few cool accents so
 * neighbouring rows are easy to tell apart. Inferred, awaiting approval: Figma's rows use filled dark glyphs.
 */
enum class MoriTileHue(
    private val top: Color,
    private val bottom: Color,
    private val ink: Color,
    private val darkInk: Color,
) {
    Coral(Color(0xFFFFE6DA), Color(0xFFFFCDB9), Color(0xFFC8462F), Color(0xFFFF9A80)),
    Rose(Color(0xFFFFE4EB), Color(0xFFFFC6D4), Color(0xFFC7325A), Color(0xFFFF8AA6)),
    Gold(Color(0xFFFFF2D8), Color(0xFFFFE0A3), Color(0xFFAF6F12), Color(0xFFFFCB6B)),
    Violet(Color(0xFFEFE8FF), Color(0xFFDCD0FF), Color(0xFF6A4BD2), Color(0xFFB7A3FF)),
    Azure(Color(0xFFE3F0FF), Color(0xFFC8E0FF), Color(0xFF2F6CC4), Color(0xFF8DBBFF)),
    Mint(Color(0xFFDDF5EA), Color(0xFFC0EBD8), Color(0xFF1F8158), Color(0xFF7FD9B0)),
    Slate(Color(0xFFF0ECF2), Color(0xFFE1DBE6), Color(0xFF5B5563), Color(0xFFC9C1CE)),
    Danger(Color(0xFFFFE3E5), Color(0xFFFFC8CC), Color(0xFFD23C47), Color(0xFFFF8A92)),
    ;

    /** One colour for every tile (owner 2026-11-13): sapphire, or Mori+ gold; only [Danger] keeps its red meaning. */
    private val single: Boolean get() = this != Danger

    /** The line icon's colour in the current palette. */
    val iconColour: Color get() = when {
        !single -> if (MoriPalette.dark) darkInk else ink
        MoriPalette.plus -> if (MoriPalette.dark) Color(0xFFF2C46A) else Color(0xFF8A5A0E)
        else -> if (MoriPalette.dark) Color(0xFF8FA8FF) else Color(0xFF2546D6)
    }

    internal val featureInk: Color get() = if (MoriPalette.dark) darkInk else ink

    internal val featureFill: Brush get() = Brush.verticalGradient(if (MoriPalette.dark)
        listOf(darkInk.copy(alpha = .26f), darkInk.copy(alpha = .11f)) else listOf(top, bottom))

    /** The tile's fill: light at the top, a touch deeper at the bottom; on the dark palette a glow of the ink. */
    val fill: Brush
        get() = when {
            MoriPalette.dark -> Brush.verticalGradient(listOf(iconColour.copy(alpha = 0.24f), iconColour.copy(alpha = 0.13f)))
            !single -> Brush.verticalGradient(listOf(top, bottom))
            MoriPalette.plus -> Brush.verticalGradient(listOf(Color(0xFFFFF6E2), Color(0xFFF6E2B5)))
            else -> Brush.verticalGradient(listOf(Color(0xFFEEF2FF), Color(0xFFDCE4FF)))
        }
}

/** A line icon on its tile. */
@Immutable
data class MoriTileIcon(@DrawableRes val icon: Int, val hue: MoriTileHue)

private val TileShape = RoundedCornerShape(11.dp)
private val TileEdge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0f)))
private val TileEdgeDark = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0f)))

/** A 36 dp rounded tile with a soft gradient and a hairline of light on top, the line icon centred in its ink. */
@Composable
fun MoriIconTile(tile: MoriTileIcon, modifier: Modifier = Modifier, useFeatureColour: Boolean = false,
    interaction: InteractionSource? = null) {
    val pressed = interaction?.collectIsPressedAsState()?.value == true
    val tilt by animateFloatAsState(if (pressed && animatorScale() != 0f) 1f else 0f, MoriMotion.stiff(), label = "featureIcon")
    val ink = if (useFeatureColour) tile.hue.featureInk else tile.hue.iconColour
    val fill = if (useFeatureColour) tile.hue.featureFill else tile.hue.fill
    Box(modifier.size(36.dp).graphicsLayer {
        scaleX = 1f - .10f * tilt
        scaleY = scaleX
        rotationZ = -8f * tilt
    }.background(fill, TileShape)
        .border(1.dp, if (MoriPalette.dark) TileEdgeDark else TileEdge, TileShape)
        .clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Image(painterResource(tile.icon), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(ink))
    }
}

/** The quiet chevron at the end of a row that opens something. */
@Composable
fun MoriRowChevron(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.line_icon_chevron_right), null, modifier.size(18.dp).clearAndSetSemantics { },
        colorFilter = ColorFilter.tint(MoriColorPrimitives.globalSecondaryText.copy(alpha = 0.7f)))
}

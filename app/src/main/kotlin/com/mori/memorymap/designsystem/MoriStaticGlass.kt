package com.mori.memorymap.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Figma Mori Glass / Elevated's paint, without the refraction: fill, top sheen, warm foot, highlight rim. */
private object StaticGlassPaint {
    // Sapphire glass (owner 2026-11-13), and Mori+'s gold-breathed ivory.
    val fill get() = themed(Color(0xD4F7F9FF), Color(0xD61A2030), Color(0xD4FFFAF0), Color(0xD6221B10))
    val sheen get() = themed(Color(0x5EFFFFFF), Color(0x1AFFFFFF))
    val foot get() = themed(Color(0x12A9BEFF), Color(0x0FA9BEFF), Color(0x14F0D49A), Color(0x10F0D49A))
    val rim get() = themed(Color(0xA6FFFFFF), Color(0x26FFFFFF))
    val shadow get() = themed(Color(0x1A24356E), Color(0x66020308), Color(0x1A6B4A12), Color(0x66050302))
}

/**
 * Mori Glass / Elevated for surfaces that scroll in long lists over the calm background (UI20.F scrolling fix). The
 * refraction shader samples a flat gradient there, which shows almost nothing yet cost the GPU most of each 120 Hz
 * frame for every card on screen; this draws the same layers of paint as plain fills and keeps scrolling smooth.
 */
@Composable
internal fun MoriStaticGlass(radius: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(radius)
    Box(modifier.shadow(14.dp, shape, ambientColor = StaticGlassPaint.shadow, spotColor = StaticGlassPaint.shadow)
        .clip(shape)
        .background(StaticGlassPaint.fill)
        .background(Brush.verticalGradient(0f to StaticGlassPaint.sheen, 0.43f to Color.Transparent, 1f to StaticGlassPaint.foot))
        .border(1.dp, Brush.verticalGradient(0f to StaticGlassPaint.rim, 0.5f to Color.Transparent), shape), content = content)
}

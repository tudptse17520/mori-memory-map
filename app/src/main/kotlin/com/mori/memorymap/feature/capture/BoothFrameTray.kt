package com.mori.memorymap.feature.capture

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives as Ink
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography

@Composable
internal fun BoothFrameTray(total: Int, taking: Int?, frames: List<ImageBitmap>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        val edge = minOf(maxHeight - 12.dp, (maxWidth - 20.dp - 6.dp * (total - 1)) / total, 48.dp).coerceAtLeast(12.dp)
        val outline = RoundedCornerShape(20.dp)
        Row(Modifier.clip(outline).background(Ink.surface.copy(alpha = .94f))
            .border(1.dp, Ink.warm.copy(alpha = .19f), outline).padding(horizontal = 9.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(total) { index ->
                val filled = frames.getOrNull(index)
                val next = index + 1 == (taking ?: 1) && filled == null
                val border by animateColorAsState(if (next) Ink.warm else Ink.globalSecondaryText.copy(alpha = .18f),
                    MoriMotion.stiff(), label = "boothFrameEdge")
                val shape = RoundedCornerShape(11.dp)
                Box(Modifier.size(edge).clip(shape).background(if (next) Ink.softWarm else Ink.background)
                    .border(1.dp, border, shape).padding(3.dp), contentAlignment = Alignment.Center) {
                    if (filled == null) {
                        Text((index + 1).toString(), color = if (next) Ink.deepWarm else Ink.globalSecondaryText,
                            style = MoriTypography.caption, maxLines = 1)
                    }
                    androidx.compose.animation.AnimatedVisibility(filled != null, enter = fadeIn(tween(140)) + scaleIn(MoriMotion.soft(), initialScale = .79f) +
                        slideInVertically(MoriMotion.soft()) { it / 5 }) {
                        if (filled != null) Image(filled, stringResource(R.string.camera_booth_thumbnail, index + 1),
                            Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                    }
                }
            }
        }
    }
}

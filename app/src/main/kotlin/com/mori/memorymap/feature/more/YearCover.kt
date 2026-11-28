package com.mori.memorymap.feature.more

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriPalette
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress

@Composable
internal fun YearCover(year: Int, action: String, modifier: Modifier = Modifier, summary: String? = null,
    showYear: Boolean = false, onOpen: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(28.dp)
    val tint = if (MoriPalette.plus) Color(0xFFFFCB88) else Color(0xFFCAB6FF)
    val ground = if (MoriPalette.plus) listOf(Color(0xFF2C1828), Color(0xFF654333))
        else listOf(Color(0xFF241D47), Color(0xFF463070))
    Box(modifier.fillMaxWidth().moriPress(interaction).clip(shape)
        .background(Brush.linearGradient(ground)).border(1.dp, Color.White.copy(alpha = .18f), shape)
        .clickable(interaction, indication = null, role = Role.Button, onClick = onOpen)) {
        YearOrbits(tint, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(19.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The compact profile card already names the year in its action.
            if (showYear) {
                Text(year.toString(), color = Color.White,
                    style = MoriTypography.h1.copy(fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.Bold))
            }
            summary?.let { Text(it, color = Color(0xFFEDE2FC), style = MoriTypography.secondary) }
            Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(action, Modifier.weight(1f), color = Color.White, style = MoriTypography.button)
                Box(Modifier.size(38.dp).background(tint, CircleShape), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.line_icon_chevron_right), null, Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(ground.first()))
                }
            }
        }
    }
}

@Composable
internal fun YearOrbits(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val anchor = Offset(size.width * .87f, size.height * .34f)
        val radius = minOf(size.width, size.height) * .54f
        if (radius <= 0f) return@Canvas
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = .20f), Color.Transparent), anchor, radius * 1.3f),
            radius * 1.3f, anchor)
        rotate(-28f, anchor) {
            for (ring in 0..2) {
                val distance = radius * (.64f + .33f * ring)
                drawOval(tint.copy(alpha = .24f - ring * .045f),
                    Offset(anchor.x - distance, anchor.y - distance * .52f), Size(distance * 2f, distance * 1.04f),
                    style = Stroke(1.dp.toPx()))
            }
            drawCircle(tint.copy(alpha = .84f), radius * .036f, Offset(anchor.x - radius * .70f, anchor.y - radius * .31f))
        }
    }
}

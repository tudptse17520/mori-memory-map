package com.mori.memorymap.feature.friends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriEnter
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.MoriSheetGlyph
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.designsystem.moriFloat
import com.mori.memorymap.designsystem.moriPress

@Composable
internal fun InviteHub(onTap: () -> Unit, onMethod: (InviteMethod) -> Unit) {
    MoriEntranceHost {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InviteHero(R.string.friends_invite_hub_heading, R.string.friends_invite_hub_note)
            InviteMethodRow(InviteGlyph.Tap, R.string.mori_tap_entry, R.string.friends_invite_tap_note, onTap)
            InviteMethodRow(InviteGlyph.Qr, R.string.mori_tap_method_qr, R.string.friends_invite_qr_note) { onMethod(InviteMethod.Qr) }
            InviteMethodRow(InviteGlyph.Code, R.string.friends_invite_code_method, R.string.friends_invite_code_note) { onMethod(InviteMethod.Code) }
            InviteMethodRow(InviteGlyph.Link, R.string.mori_tap_method_share, R.string.friends_invite_link_note) { onMethod(InviteMethod.Link) }
        }
    }
}

@Composable
internal fun InviteHero(title: Int, body: Int) {
    val ink = MoriColorPrimitives.warm
    val surface = MoriColorPrimitives.surface
    val tint = lerp(surface, MoriColorPrimitives.softWarm, .87f)
    val shape = RoundedCornerShape(MoriShapes.radius24)
    Column(
        Modifier.fillMaxWidth().moriEntrance().clip(shape).background(tint)
            .border(1.dp, ink.copy(alpha = .11f), shape).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(104.dp).moriFloat(seed = .35f, amplitude = 2.dp)) {
            val u = minOf(size.width / 290f, size.height / 110f)
            drawCircle(ink.copy(alpha = .10f), 46f * u)
            drawCircle(ink.copy(alpha = .18f), 48f * u, style = Stroke(1.2f * u))
            val left = center - Offset(43f * u, 3f * u)
            val right = center + Offset(43f * u, 3f * u)
            drawLine(ink.copy(alpha = .43f), left, right, 4f * u, StrokeCap.Round)
            inviteCard(left, u, -13f, surface, ink)
            inviteCard(right, u, 12f, lerp(surface, ink, .14f), ink)
            drawCircle(ink, 10f * u)
            drawLine(surface, center - Offset(4f * u, 0f), center + Offset(4f * u, 0f), 1.7f * u, StrokeCap.Round)
            drawLine(surface, center - Offset(0f, 4f * u), center + Offset(0f, 4f * u), 1.7f * u, StrokeCap.Round)
        }
        Heading(stringResource(title))
        Secondary(stringResource(body))
    }
}

private fun DrawScope.inviteCard(pivot: Offset, u: Float, angle: Float, fill: Color, ink: Color) {
    rotate(angle, pivot) {
        val corner = CornerRadius(9f * u)
        val top = pivot - Offset(27f * u, 37f * u)
        val card = Size(54f * u, 74f * u)
        drawRoundRect(ink.copy(alpha = .11f), top + Offset(0f, 4f * u), card, corner)
        drawRoundRect(fill, top, card, corner)
        drawRoundRect(ink.copy(alpha = .25f), top, card, corner, style = Stroke(1.3f * u))
        drawCircle(ink.copy(alpha = .17f), 14f * u, pivot - Offset(0f, 9f * u))
        drawCircle(ink, 4.5f * u, pivot - Offset(0f, 13f * u))
        drawArc(ink, 180f, 180f, false, pivot - Offset(8f * u, 6f * u), Size(16f * u, 14f * u),
            style = Stroke(2.4f * u, cap = StrokeCap.Round))
        drawLine(ink.copy(alpha = .42f), pivot + Offset(-11f * u, 16f * u), pivot + Offset(11f * u, 16f * u),
            2f * u, StrokeCap.Round)
        drawLine(ink.copy(alpha = .23f), pivot + Offset(-6f * u, 22f * u), pivot + Offset(6f * u, 22f * u),
            1.8f * u, StrokeCap.Round)
    }
}

internal enum class InviteGlyph { Tap, Qr, Code, Link, Check, Retry }

@Composable
internal fun InviteMethodRow(glyph: InviteGlyph, title: Int, subtitle: Int, onClick: () -> Unit) {
    val ink = MoriColorPrimitives.warm
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).moriEntrance().clip(shape)
            .background(MoriColorPrimitives.surface).border(1.dp, ink.copy(alpha = .10f), shape)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}.padding(horizontal = 13.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InviteIcon(glyph, Modifier.moriPress(source))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(title), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            Secondary(stringResource(subtitle))
        }
        MoriSheetGlyph(SheetGlyph.Right, ink, Modifier.size(16.dp))
    }
}

@Composable
internal fun InviteIcon(glyph: InviteGlyph, modifier: Modifier = Modifier, large: Boolean = false) {
    val ink = MoriColorPrimitives.warm
    Box(
        modifier.size(if (large) 70.dp else 44.dp)
            .background(MoriColorPrimitives.softWarm, RoundedCornerShape(if (large) 23.dp else 14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(if (large) 32.dp else 22.dp)) {
            val u = size.width / 24f
            fun point(x: Float, y: Float) = Offset(x * u, y * u)
            fun line(x: Float, y: Float, xx: Float, yy: Float) =
                drawLine(ink, point(x, y), point(xx, yy), 2f * u, StrokeCap.Round)
            val stroke = Stroke(1.8f * u, cap = StrokeCap.Round)
            when (glyph) {
                InviteGlyph.Tap -> {
                    drawRoundRect(ink, point(2f, 4f), Size(7f * u, 16f * u), CornerRadius(2f * u), style = stroke)
                    drawRoundRect(ink, point(15f, 4f), Size(7f * u, 16f * u), CornerRadius(2f * u), style = stroke)
                    drawCircle(ink, 1.4f * u, center)
                }
                InviteGlyph.Qr -> {
                    for (i in 0..2) {
                        val p = point(if (i == 1) 15f else 3f, if (i == 2) 15f else 3f)
                        drawRoundRect(ink, p, Size(6f * u, 6f * u), CornerRadius(1f * u), style = stroke)
                    }
                    line(15f, 16f, 19f, 16f)
                    line(20f, 19f, 20f, 22f)
                }
                InviteGlyph.Code -> {
                    line(9f, 3f, 6f, 21f)
                    line(17f, 3f, 14f, 21f)
                    line(4f, 9f, 21f, 9f)
                    line(3f, 15f, 20f, 15f)
                }
                InviteGlyph.Link -> {
                    rotate(-42f) {
                        drawRoundRect(ink, point(1f, 8f), Size(11f * u, 8f * u), CornerRadius(4f * u), style = stroke)
                        drawRoundRect(ink, point(12f, 8f), Size(11f * u, 8f * u), CornerRadius(4f * u), style = stroke)
                        line(8f, 12f, 16f, 12f)
                    }
                }
                InviteGlyph.Check -> {
                    line(5f, 12f, 10f, 17f)
                    line(10f, 17f, 20f, 7f)
                }
                InviteGlyph.Retry -> {
                    drawArc(ink, -67f, 291f, false, point(4f, 4f), Size(16f * u, 16f * u), style = stroke)
                    line(13f, 3f, 18f, 3f)
                    line(18f, 3f, 18f, 8f)
                }
            }
        }
    }
}

@Composable
internal fun InviteMethodHeading(glyph: InviteGlyph, title: Int, body: Int? = null) {
    MoriEntranceHost {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InviteIcon(glyph, Modifier.moriEntrance(EntranceStyle.Pop), large = true)
            MoriEnter { Heading(stringResource(title)) }
            body?.let { MoriEnter { Secondary(stringResource(it)) } }
        }
    }
}

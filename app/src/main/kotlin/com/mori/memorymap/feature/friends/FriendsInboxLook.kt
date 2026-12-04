package com.mori.memorymap.feature.friends

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriSheetGlyph
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriPress
import kotlinx.coroutines.delay

/**
 * The Friends chat list's own look (owner 2026-12-03: "đẹp mắt hơn, sang hơn, chuyên nghiệp hơn… mượt mà không giật
 * lag"): a large title with what is unread, round actions with badges, a slim search pill, chips that ease their colour,
 * and rows that rise in once. Everything animates for a moment on a change and then rests; no blur in the scrolling list.
 */

/** The unread accent: a deep blue to violet gradient. */
internal val InboxAccent = Brush.linearGradient(listOf(Color(0xFF3E5BFF), Color(0xFF8A4DFF)))

/** "Đoạn chat", how many are unread under it, and the round actions on the right. */
@Composable
internal fun InboxTitle(unread: Int, waiting: Int, onRequests: () -> Unit, onNewGroup: (() -> Unit)?, onInvite: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            // Owner 2026-12-03 (every screen size): one line always; on a narrow screen (a fold's cover) the title steps down to fit.
            BasicText(stringResource(R.string.friends_chats_title), Modifier.semantics { heading() },
                style = MoriTypography.h1.copy(color = MoriColorPrimitives.globalText), maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 28.sp, stepSize = 1.sp))
            AnimatedVisibility(unread > 0, enter = fadeIn(tween(220)), exit = fadeOut(tween(160))) {
                Text(stringResource(R.string.friends_unread_summary, unread), color = Color(0xFF5B6CFF),
                    style = MoriTypography.secondary.copy(fontWeight = FontWeight.SemiBold))
            }
        }
        InboxRoundAction(stringResource(R.string.friends_requests_chip, waiting), R.drawable.line_icon_users, badge = waiting, onClick = onRequests)
        if (onNewGroup != null) InboxRoundAction(stringResource(R.string.groups_new), R.drawable.line_icon_user_round_pen, onClick = onNewGroup)
        InboxRoundAction(stringResource(R.string.friends_invite), null, prominent = true, onClick = onInvite)
    }
}

/** A 46 dp round action; [badge] > 0 shows a count that pops in. Prominent: the warm gradient with "+". */
@Composable
internal fun InboxRoundAction(label: String, icon: Int?, badge: Int = 0, prominent: Boolean = false, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(Modifier.size(46.dp)) {
        Box(Modifier.matchParentSize().moriPress(press).clip(CircleShape)
            .background(if (prominent) Brush.linearGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange, MoriColorPrimitives.pink))
                else SolidColor(MoriColorPrimitives.surface.copy(alpha = .92f)))
            .then(if (prominent) Modifier else Modifier.border(1.dp, MoriColorPrimitives.hairline, CircleShape))
            .clickable(press, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
            if (icon != null) Image(painterResource(icon), null, Modifier.size(21.dp), colorFilter = ColorFilter.tint(MoriColorPrimitives.globalText))
            else Text("+", color = Color.White, style = MoriTypography.title)
        }
        AnimatedVisibility(badge > 0, Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp),
            enter = scaleIn(spring(dampingRatio = .5f, stiffness = 600f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
            Box(Modifier.heightIn(min = 18.dp).widthIn(min = 18.dp).background(InboxAccent, CircleShape)
                .border(2.dp, MoriColorPrimitives.cream, CircleShape).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                Text(if (badge > 9) "9+" else badge.toString(), color = Color.White, style = MoriTypography.caption.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

/** The slim search pill bound to the list's search text. */
@Composable
internal fun InboxSearch(state: TextFieldState, label: Int) {
    val hint = stringResource(label)
    val empty = state.text.isEmpty()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
        .background(MoriColorPrimitives.surface.copy(alpha = .9f)).border(1.dp, MoriColorPrimitives.hairline, RoundedCornerShape(24.dp))
        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(R.drawable.line_icon_search), null, Modifier.size(18.dp),
            colorFilter = ColorFilter.tint(MoriColorPrimitives.globalSecondaryText))
        Box(Modifier.weight(1f)) {
            if (empty) Text(hint, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body, maxLines = 1)
            BasicTextField(state, Modifier.fillMaxWidth().semantics { contentDescription = hint },
                textStyle = MoriTypography.body.copy(color = MoriColorPrimitives.globalText), lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(MoriColorPrimitives.warm))
        }
        AnimatedVisibility(!empty, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(MoriColorPrimitives.hairline)
                .clickable(role = Role.Button) { state.clearText() }, contentAlignment = Alignment.Center) {
                MoriSheetGlyph(SheetGlyph.Close, MoriColorPrimitives.globalSecondaryText, Modifier.size(12.dp))
            }
        }
    }
}

/** One filter chip; the chosen one fills dark and the colour eases over in 220 ms. */
@Composable
internal fun InboxChip(label: String, selected: Boolean, count: Int = 0, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) MoriColorPrimitives.globalText else MoriColorPrimitives.surface.copy(alpha = .85f),
        tween(220), label = "chipFill")
    val ink by animateColorAsState(if (selected) MoriColorPrimitives.cream else MoriColorPrimitives.globalText, tween(220), label = "chipInk")
    val press = remember { MutableInteractionSource() }
    Row(Modifier.heightIn(min = 38.dp).moriPress(press).clip(CircleShape).background(fill)
        .then(if (selected) Modifier else Modifier.border(1.dp, MoriColorPrimitives.hairline, CircleShape))
        .selectable(selected, press, indication = null, role = Role.Tab, onClick = onClick).padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = ink, style = MoriTypography.secondary.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            maxLines = 1)
        if (count > 0) Box(Modifier.heightIn(min = 18.dp).widthIn(min = 18.dp).background(InboxAccent, CircleShape)
            .padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
            Text(if (count > 99) "99+" else count.toString(), color = Color.White, style = MoriTypography.caption.copy(fontWeight = FontWeight.Bold))
        }
    }
}

/** A horizontal row of chips that scrolls when they do not fit. */
@Composable
internal fun InboxChips(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically, content = content)
}

/**
 * Rows rise in the first time the list shows: each fades and slides 18 dp, 30 ms after the one above (the first ten only),
 * then never again while the screen lives.
 */
@Composable
internal fun Modifier.inboxRise(key: String, index: Int, shown: MutableSet<String>): Modifier {
    val moving = animatorScale() != 0f
    val first = remember(key) { key !in shown && moving && index < 10 }
    val rise = remember(key) { Animatable(if (first) 0f else 1f) }
    LaunchedEffect(key) {
        shown += key
        if (rise.value < 1f) {
            delay(index * 30L)
            rise.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
    }
    return graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 18.dp.toPx() }
}

/** The unread count of a row: a gradient pill that pops when it appears. */
@Composable
internal fun UnreadPill(count: Int) {
    AnimatedVisibility(count > 0, enter = scaleIn(spring(dampingRatio = .5f, stiffness = 600f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
        Box(Modifier.heightIn(min = 21.dp).widthIn(min = 21.dp).background(InboxAccent, CircleShape).padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center) {
            Text(if (count > 99) "99+" else count.toString(), color = Color.White, style = MoriTypography.caption.copy(fontWeight = FontWeight.Bold))
        }
    }
}

/** A friend's face in the top row, ringed with the accent while they have unread messages for me. */
@Composable
internal fun RingedFace(name: String, avatar: ByteArray?, avatarAt: Long, size: Dp, unread: Boolean, birthday: Boolean) {
    Box(Modifier.size(size + 8.dp).then(if (unread) Modifier.border(2.5.dp, InboxAccent, CircleShape) else Modifier),
        contentAlignment = Alignment.Center) {
        FriendAvatar(name, avatar, avatarAt, size, ring = birthday, birthday = birthday)
    }
}

package com.mori.memorymap.feature.capture

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.spring
import com.mori.memorymap.feature.friends.Friend
import com.mori.memorymap.feature.friends.FriendAvatar
import com.mori.memorymap.feature.friends.FriendProfile
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextOverflow
import com.mori.memorymap.designsystem.MoriSheetGlyph
import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.designsystem.glyphTint
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.permission.PermissionGrant

@Composable
internal fun PermissionOrUnavailablePanel(
    grant: PermissionGrant,
    noCamera: Boolean,
    request: () -> Unit,
    openSettings: () -> Unit,
) {
    // Technical state (no Figma camera-permission variant): text on the card + one warm action.
    Column(Modifier.fillMaxSize().padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        val text = when {
            noCamera -> R.string.capture_unavailable
            grant == PermissionGrant.Blocked -> R.string.capture_permission_blocked
            else -> R.string.capture_permission_needed
        }
        Text(stringResource(text), color = Color.White, style = MoriTypography.body, textAlign = TextAlign.Center)
        if (!noCamera) {
            val blocked = grant == PermissionGrant.Blocked
            val label = stringResource(if (blocked) R.string.capture_open_settings else R.string.capture_allow)
            CameraSurfaceBox(CameraSurface.Warm, CircleShape, Modifier.heightIn(min = 48.dp).widthIn(min = 200.dp)
                .clickable(role = Role.Button, onClick = if (blocked) openSettings else request)) {
                Text(label, Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = CameraText,
                    style = MoriTypography.button)
            }
        }
    }
}

/** Top bar: close (the only left control: it has a real action), "N Bạn bè" in the middle, the avatar on the right. */
@Composable
internal fun TopBar(state: CaptureUiState, onClose: () -> Unit, onNavigate: (CaptureDestination) -> Unit,
                   onFriends: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = TopBarHeight)) {
        Box(Modifier.align(Alignment.CenterStart)) {
            DarkIconButton(R.drawable.camera_icon_close, stringResource(R.string.capture_close), onClose)
        }
        val friends = state.friendCount?.let { pluralStringResource(R.plurals.capture_friends_count, it, it) }
            ?: stringResource(R.string.capture_friends)
        CameraSurfaceBox(CameraSurface.Cream, CircleShape, Modifier.align(Alignment.Center).heightIn(min = 44.dp)
            .clickable(role = Role.Button, onClick = onFriends)
            .semantics { contentDescription = friends }) {
            Row(Modifier.clearAndSetSemantics { }.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.nav_icon_friends), null, Modifier.size(20.dp),
                    colorFilter = glyphTint(R.drawable.nav_icon_friends))
                Text(friends, color = CameraText, style = MoriTypography.button)
            }
        }
        val profile = stringResource(R.string.capture_profile)
        Box(Modifier.align(Alignment.CenterEnd).size(48.dp).clickable(role = Role.Button) {
            onNavigate(CaptureDestination.Profile)
        }.semantics { contentDescription = profile }, contentAlignment = Alignment.Center) {
            CameraSurfaceBox(CameraSurface.Warm, CircleShape, Modifier.size(44.dp)) {
                val initials = state.initials
                if (initials != null) {
                    Text(initials, Modifier.clearAndSetSemantics { }, color = Color.White, style = MoriTypography.button)
                } else {
                    Image(painterResource(R.drawable.auth_icon_user), null, Modifier.size(22.dp),
                        colorFilter = ColorFilter.tint(Color.White))
                }
            }
        }
    }
}

/**
 * "Bạn bè" drop-down (owner request 2026-11-04): unfolds from the top bar with the soft spring; every accepted friend
 * is a row that opens that friend; "Xem tất cả" opens the Friends tab; no friend yet → "Mời bạn bè". A tap outside or
 * Back folds it. Animator scale 0: it appears and disappears at once.
 */
@Composable
internal fun FriendsDropDown(open: Boolean, friends: List<Friend>, profiles: Map<String, FriendProfile>, top: Dp,
                            onClose: () -> Unit, onFriend: (Friend) -> Unit, onAll: () -> Unit, onInvite: () -> Unit) {
    AnimatedVisibility(open, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .19f))
            .pointerInput(onClose) { detectTapGestures { onClose() } }.clearAndSetSemantics { })
    }
    AnimatedVisibility(open, Modifier.fillMaxWidth().padding(top = top, start = 20.dp, end = 20.dp)
        .wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 400.dp),
        enter = expandVertically(MoriMotion.soft(), expandFrom = Alignment.Top) + fadeIn(MoriMotion.smartAnimate()),
        exit = shrinkVertically(MoriMotion.stiff(), shrinkTowards = Alignment.Top) + fadeOut(MoriMotion.smartAnimate())) {
        val title = stringResource(R.string.capture_friends_list)
        val shell = RoundedCornerShape(26.dp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val height = (maxHeight - 16.dp).coerceIn(0.dp, 360.dp)
            Column(Modifier.fillMaxWidth().heightIn(max = height).shadow(8.dp, shell).clip(shell)
                .background(MoriColorPrimitives.surface).border(1.dp, MoriColorPrimitives.warm.copy(alpha = .19f), shell)
                .pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = title }
                .verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                    val label = stringResource(R.string.capture_friends_close)
                    val interaction = remember { MutableInteractionSource() }
                    Box(Modifier.size(44.dp).moriPress(interaction).clip(CircleShape)
                        .clickable(interaction, indication = null, role = Role.Button, onClick = onClose)
                        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                        MoriSheetGlyph(SheetGlyph.Close, MoriColorPrimitives.globalSecondaryText, Modifier.size(19.dp))
                    }
                }
                if (friends.isEmpty()) {
                    Text(stringResource(R.string.capture_friends_none), Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                    DropAction(stringResource(R.string.friends_invite_title), onInvite)
                } else friends.forEach { friend -> key(friend.uid) {
                    val profile = profiles[friend.uid]
                    val name = profile?.name?.takeIf { it.isNotBlank() } ?: friend.name
                    DropRow(name, onClick = { onFriend(friend) }) {
                        FriendAvatar(name, profile?.avatar, profile?.avatarAt ?: 0L, size = 38.dp)
                    }
                } }
                DropAction(stringResource(R.string.capture_friends_all), onAll)
            }
        }
    }
}

@Composable
private fun DropAction(label: String, onClick: () -> Unit) = DropRow(label, true, onClick)

@Composable
private fun DropRow(label: String, accent: Boolean = false, onClick: () -> Unit, avatar: (@Composable () -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val ink = if (accent) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalText
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).moriPress(interaction).clip(RoundedCornerShape(15.dp))
        .background(if (accent) MoriColorPrimitives.softWarm else MoriColorPrimitives.cream)
        .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        avatar?.invoke()
        Text(label, Modifier.weight(1f), color = ink, style = if (accent) MoriTypography.button else MoriTypography.body,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        MoriSheetGlyph(SheetGlyph.Right, ink.copy(alpha = .69f), Modifier.size(16.dp))
    }
}

package com.mori.memorymap.feature.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion

internal data class NavBadges(
    val newPins: Boolean = false,
    val memories: Int = 0,
    val newCameraPhotos: Boolean = false,
    val friends: Int = 0,
    val update: Boolean = false,
)

internal data class NavBadge(val count: Int?, val description: String)
internal val LocalNavBadges = compositionLocalOf { NavBadges() }
internal val LocalFriendMemoryPins = compositionLocalOf { emptyList<FriendMemoryPin>() }

@Composable
internal fun NavBadges.forTab(tab: MainTab): NavBadge? = when (tab) {
    MainTab.Map -> if (newPins) NavBadge(null, stringResource(R.string.nav_new_pins)) else null
    MainTab.Timeline -> if (memories > 0) NavBadge(memories, stringResource(R.string.nav_new_history, memories)) else null
    MainTab.Capture -> if (newCameraPhotos) NavBadge(null, stringResource(R.string.nav_new_camera_history)) else null
    MainTab.Friends -> if (friends > 0) NavBadge(friends, stringResource(R.string.nav_unread_activity, friends)) else null
    MainTab.Profile -> if (update) NavBadge(null, stringResource(R.string.nav_update_ready)) else null
}

@Composable
internal fun NavBadgeView(badge: NavBadge?, modifier: Modifier) {
    AnimatedVisibility(badge != null, modifier,
        enter = fadeIn(MoriMotion.stiff()) + scaleIn(MoriMotion.stiff(), initialScale = .68f),
        exit = fadeOut() + scaleOut(targetScale = .72f)) {
        val accent = Color(0xFFB82241)
        val border = MoriColorPrimitives.surface
        val number = badge?.count
        if (number == null) Box(Modifier.size(10.dp).clip(CircleShape).background(accent).border(1.dp, border, CircleShape))
        else Box(Modifier.animateContentSize().defaultMinSize(17.dp, 17.dp)
            .clip(CircleShape).background(accent).border(1.dp, border, CircleShape).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center) {
            Text(if (number > 99) "99+" else number.toString(), color = Color.White, fontSize = 9.sp,
                lineHeight = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

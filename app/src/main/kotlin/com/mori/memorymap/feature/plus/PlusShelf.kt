package com.mori.memorymap.feature.plus

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriIconTile
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriStaticGlass
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.feature.control.AppControlStore

/** One Mori+ feature on a shelf: where it goes, its icon on its tile, its name. */
@Immutable
data class PlusShortcut(val destination: PlusDestination, @DrawableRes val icon: Int, val hue: MoriTileHue, @StringRes val title: Int)

/** The Mori+ features that belong with one's own memories (on Profile). */
val ProfileShelf = listOf(
    PlusShortcut(PlusDestination.Jar, R.drawable.line_icon_jar, MoriTileHue.Gold, R.string.plus_jar),
    PlusShortcut(PlusDestination.Constellation, R.drawable.line_icon_scan_search, MoriTileHue.Violet, R.string.plus_constellation),
    PlusShortcut(PlusDestination.Capsules, R.drawable.line_icon_hourglass, MoriTileHue.Violet, R.string.plus_capsule),
    PlusShortcut(PlusDestination.Flames, R.drawable.line_icon_flame, MoriTileHue.Gold, R.string.plus_flames),
    PlusShortcut(PlusDestination.Look, R.drawable.line_icon_brush, MoriTileHue.Violet, R.string.plus_look),
)

/** The Mori+ features made with friends (on Friends). */
val FriendsShelf = listOf(
    PlusShortcut(PlusDestination.Duo, R.drawable.line_icon_heart, MoriTileHue.Rose, R.string.plus_duo),
    PlusShortcut(PlusDestination.Crossings, R.drawable.line_icon_users, MoriTileHue.Coral, R.string.plus_crossings),
    PlusShortcut(PlusDestination.Live, R.drawable.line_icon_locate_fixed, MoriTileHue.Mint, R.string.plus_live),
)

/** The Mori+ features of the map, behind its "Khám phá" button. */
val MapShelf = listOf(
    PlusShortcut(PlusDestination.Trips, R.drawable.line_icon_map_pinned, MoriTileHue.Mint, R.string.plus_trips),
    PlusShortcut(PlusDestination.World, R.drawable.line_icon_user_round, MoriTileHue.Gold, R.string.plus_world),
    PlusShortcut(PlusDestination.Passport, R.drawable.line_icon_stamp, MoriTileHue.Coral, R.string.plus_passport),
)

/** The shortcuts the admin has not paused (owner 2026-11-14: features can be paused from the admin page). */
@Composable
fun enabledShortcuts(items: List<PlusShortcut>): List<PlusShortcut> {
    val control by AppControlStore.state.collectAsState()
    return items.filter { control.enabled(it.destination) }
}

/**
 * Mori+ where it belongs (owner 2026-11-17: the features in the screens they belong to, not only on the Mori+ page): a
 * small crowned heading and a row of glass cards, each a feature's tile and name. Paused features are left out; with none
 * left, nothing is shown.
 */
@Composable
fun PlusShelf(@StringRes title: Int, items: List<PlusShortcut>, onOpen: (PlusDestination) -> Unit, modifier: Modifier = Modifier) {
    val shown = enabledShortcuts(items)
    if (shown.isEmpty()) return
    Column(modifier.moriEntrance().fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(R.drawable.line_icon_crown), null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(MoriColorPrimitives.deepWarm))
            Text(stringResource(title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.caption, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            shown.forEach { item ->
                MoriStaticGlass(MoriShapes.radius16, Modifier.width(112.dp).height(112.dp)
                    .clickable(role = Role.Button) { onOpen(item.destination) }) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoriIconTile(MoriTileIcon(item.icon, item.hue))
                        Text(stringResource(item.title), color = MoriColorPrimitives.globalText, style = MoriTypography.caption,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * A Mori+ feature introduced where it would be (plain Mori, owner 2026-11-17): its tile, its name with the gold Mori+
 * badge, one line on what it does; a tap opens the Mori+ page.
 */
@Composable
fun PlusTeaser(@DrawableRes icon: Int, @StringRes title: Int, @StringRes body: Int, onClick: () -> Unit) {
    MoriStaticGlass(MoriShapes.radius16, Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MoriIconTile(MoriTileIcon(icon, MoriTileHue.Gold))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(title), color = MoriColorPrimitives.globalText, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
                Text(stringResource(body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
            }
            com.mori.memorymap.designsystem.MoriPlusBadge()
        }
    }
}

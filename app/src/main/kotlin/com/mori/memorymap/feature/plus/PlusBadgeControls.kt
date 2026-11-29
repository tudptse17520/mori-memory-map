package com.mori.memorymap.feature.plus

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriPlusBadge
import com.mori.memorymap.designsystem.MoriPlusColours
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.friends.FriendsResult

/**
 * Writes the person's badge choice to their profile for friends (users/{uid}.plusBadge) only when it differs from what
 * was last written; signed out or offline it simply tries again next time. Never writes "true" without Mori+.
 */
object PlusBadgeSync {
    suspend fun sync(context: Context) {
        val status = MoriPlusStatus.of(context)
        val uid = status.accountUid.value ?: return
        if (MoriPlusStatus.signedInUid(context) != uid) return
        val want = status.badgeForFriends
        val synced = status.syncedBadge(uid)
        if (synced == want) return
        // Nothing was ever written and there is no badge to show: no profile is created just to say "no".
        if (synced == null && !want) return
        val friends = runCatching { CloudServices.of(context).friends }.getOrNull() ?: return
        if (friends.setPlusBadge(uid, want) is FriendsResult.Ok) status.setSyncedBadge(uid, want)
    }
}

/** "Cho bạn bè thấy nhãn Mori+": the person's choice, saved at once and sent to their profile. */
@Composable
fun PlusBadgeFriendsSwitch(status: MoriPlusStatus, modifier: Modifier = Modifier) {
    val show by status.showToFriends.collectAsState()
    Row(modifier.fillMaxWidth().toggleable(show, role = Role.Switch, onValueChange = status::setShowToFriends),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.plus_badge_friends), color = MoriColorPrimitives.globalText, style = MoriTypography.body,
                fontWeight = FontWeight.SemiBold)
            Text(stringResource(if (show) R.string.plus_badge_friends_on else R.string.plus_badge_friends_off),
                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
        Switch(show, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = MoriPlusColours.Gold,
            checkedThumbColor = MoriPlusColours.Night, checkedBorderColor = MoriPlusColours.GoldDeep))
    }
}

/** Settings row (Profile → Settings): the Mori+ badge and the friends switch, on painted glass like the rows above. */
@Composable
fun PlusBadgeSettingsRow() {
    val status = MoriPlusStatus.of(LocalContext.current)
    val on by status.active.collectAsState()
    if (!on) return
    com.mori.memorymap.designsystem.MoriStaticGlass(com.mori.memorymap.designsystem.MoriShapes.radius16, Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MoriPlusBadge()
            PlusBadgeFriendsSwitch(status, Modifier.weight(1f))
        }
    }
}

/**
 * The status at the top of the Mori+ screen. Development builds and opt-in tester APKs show the preview switch.
 */
@Composable
fun PlusStatusCard(modifier: Modifier = Modifier) {
    val status = MoriPlusStatus.of(LocalContext.current)
    val on by status.active.collectAsState()
    val account by status.accountUid.collectAsState()
    if (!on && (!status.canPreview || account == null)) return
    Column(modifier.fillMaxWidth()
        .background(Brush.linearGradient(listOf(MoriPlusColours.Night, MoriPlusColours.Violet)), RoundedCornerShape(22.dp))
        .border(1.dp, MoriPlusColours.goldRim, RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (on) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoriPlusBadge(celebrate = true)
                Text(stringResource(R.string.plus_status_on), color = Color.White, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
            }
        }
        if (status.canPreview) {
            Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { status.setPreview(it) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.plus_preview), color = Color.White, style = MoriTypography.body, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.plus_preview_body), color = Color(0xB3FFFFFF), style = MoriTypography.secondary)
                }
                Switch(on, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = MoriPlusColours.Gold,
                    checkedThumbColor = MoriPlusColours.Night))
            }
        }
    }
}

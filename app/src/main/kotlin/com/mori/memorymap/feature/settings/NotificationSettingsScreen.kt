package com.mori.memorymap.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageCard
import com.mori.memorymap.feature.common.MoriPageHeading
import com.mori.memorymap.feature.control.NotificationOptionsStore
import com.mori.memorymap.feature.control.MoriPush
import com.mori.memorymap.feature.onboarding.GuideKind
import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.streak.ChatReminderViewModel
import com.mori.memorymap.feature.streak.ReminderViewModel

@Composable
internal fun NotificationSettingsScreen(photo: ReminderViewModel, chat: ChatReminderViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { NotificationOptionsStore.of(context) }
    val preferences by store.state.collectAsState()
    val photoState by photo.state.collectAsState()
    val chatState by chat.prefs.collectAsState()
    val deviceAllows = photoState.deviceAllows
    LaunchedEffect(context) { MoriPush.setupChannels(context) }
    LifecycleResumeEffect(photo) {
        photo.refresh()
        onPauseOrDispose { }
    }
    MoriInfoPage(stringResource(R.string.settings_notifications), onBack) { backdrop ->
        MoriPageCard(backdrop) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(if (deviceAllows) R.string.notification_phone_on else R.string.notification_phone_off),
                    color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                Text(stringResource(R.string.notification_phone_help), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
                MoriSheetButton(stringResource(R.string.notification_phone_open), {
                    runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                }, Modifier.fillMaxWidth().guideAnchor(R.string.notification_phone_open), prominent = !deviceAllows,
                    glyph = SheetGlyph.Right)
            }
        }
        MoriPageHeading(stringResource(R.string.notification_activity))
        MoriPageCard(backdrop) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                NotificationToggle(R.string.notification_chat, R.string.notification_chat_detail, preferences.chat) { value ->
                    store.change { it.copy(chat = value) }
                }
                NotificationDivider()
                NotificationToggle(R.string.notification_photos, R.string.notification_photos_detail, preferences.photos) { value ->
                    store.change { it.copy(photos = value) }
                }
                NotificationDivider()
                NotificationToggle(R.string.notification_friends, R.string.notification_friends_detail, preferences.friends) { value ->
                    store.change { it.copy(friends = value) }
                }
                NotificationDivider()
                NotificationToggle(R.string.notification_reactions, R.string.notification_reactions_detail, preferences.reactions) { value ->
                    store.change { it.copy(reactions = value) }
                }
                NotificationDivider()
                NotificationToggle(R.string.notification_news, R.string.notification_news_detail, preferences.news) { value ->
                    store.change { it.copy(news = value) }
                }
            }
        }
        MoriPageHeading(stringResource(R.string.notification_reminders))
        MoriPageCard(backdrop) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                NotificationToggle(R.string.notification_photo, R.string.notification_photo_detail, photoState.prefs.photoOn, photo::setOn)
                NotificationDivider()
                NotificationToggle(R.string.notification_streak, R.string.notification_streak_detail, chatState.on) { value ->
                    chat.set(chatState.copy(on = value))
                }
            }
        }
        MoriPageHeading(stringResource(R.string.notification_display))
        MoriPageCard(backdrop) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                NotificationToggle(R.string.notification_banners, R.string.notification_banners_detail, preferences.banners) { value ->
                    store.change { it.copy(banners = value) }
                }
                NotificationDivider()
                NotificationToggle(R.string.notification_preview, R.string.notification_preview_detail, preferences.previewOnLockScreen) { value ->
                    store.change { it.copy(previewOnLockScreen = value) }
                }
            }
        }
    }
}

@Composable
private fun NotificationDivider() {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(MoriColorPrimitives.hairline))
}

@Composable
internal fun NotificationToggle(@StringRes title: Int, @StringRes detail: Int, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().guideAnchor(title, detail, GuideKind.Toggle)
        .toggleable(checked, role = Role.Switch, onValueChange = change).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(title), color = MoriColorPrimitives.globalText, style = MoriTypography.button)
            Text(stringResource(detail), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        }
        val translation by animateDpAsState(if (checked) 21.dp else 3.dp, label = "moriNotificationSwitch")
        val ink = MoriColorPrimitives.deepWarm
        Box(Modifier.size(49.dp, 29.dp).background(
            if (checked) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface, CircleShape),
            contentAlignment = Alignment.CenterStart) {
            Box(Modifier.offset(x = translation).size(24.dp)
                .background(if (checked) ink else MoriColorPrimitives.globalSecondaryText, CircleShape),
                contentAlignment = Alignment.Center) {
                if (checked) MoriSheetGlyph(SheetGlyph.Check, MoriColorPrimitives.cream, Modifier.size(16.dp))
            }
        }
    }
}

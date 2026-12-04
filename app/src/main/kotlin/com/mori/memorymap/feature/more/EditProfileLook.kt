package com.mori.memorymap.feature.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.auth.AuthField
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.profile.AvatarImage
import com.mori.memorymap.feature.profile.ProfileExtrasStore
import com.mori.memorymap.feature.settings.SettingsTopNavigation

/**
 * Edit profile, redesigned (owner 2026-12-03: "làm lại giao diện phần chỉnh sửa hồ sơ cho đẹp hơn"): a soft gradient
 * cover with the photo large in a gradient ring and a camera badge; the name as it will look, and the e-mail; then two
 * cards — the display name with a character count, and "Thông tin thêm" (birthday, home province) as rows with coloured
 * tiles — and a save button that stays at the foot. The photo springs in, the parts rise in once; nothing moves at rest.
 */
@Composable
internal fun EditProfileLook(viewModel: EditProfileViewModel, state: EditProfileUiState, extras: ProfileExtrasStore,
    onBack: () -> Unit, onAvatar: () -> Unit, onBirthday: () -> Unit) {
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)).imePadding()) {
            SettingsTopNavigation(stringResource(R.string.profile_edit), onBack)
            Box(Modifier.weight(1f).fillMaxWidth()) { MoriEntranceHost(once = "edit-profile") {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    ProfileCover(viewModel.name, state.email, extras, onAvatar)
                    val error = when (state.problem) {
                        NameProblem.Empty -> stringResource(R.string.edit_profile_empty)
                        NameProblem.TooLong -> stringResource(R.string.edit_profile_too_long)
                        null -> null
                    }
                    ProfileSection(R.string.edit_profile_section_name, Modifier.moriEntrance()) {
                        AuthField(viewModel.name, R.string.edit_profile_placeholder, R.drawable.auth_icon_user, backdrop,
                            error = error, readOnly = state.step != EditProfileStep.Editing && state.step != EditProfileStep.Failed,
                            imeAction = ImeAction.Done, onImeAction = viewModel::save, label = R.string.edit_profile_name,
                            capitalization = KeyboardCapitalization.Words)
                        val length = viewModel.name.text.trim().length
                        val counter by animateColorAsState(if (length > 60) MoriColorPrimitives.warm else MoriColorPrimitives.globalSecondaryText,
                            tween(200), label = "nameCount")
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                            Text(stringResource(R.string.edit_profile_name_hint), Modifier.weight(1f), color = MoriColorPrimitives.globalSecondaryText,
                                style = MoriTypography.caption)
                            Text("$length/60", color = counter, style = MoriTypography.caption.copy(fontFeatureSettings = "tnum"))
                        }
                    }
                    ProfileSection(R.string.edit_profile_section_more, Modifier.moriEntrance()) {
                        val birthday by extras.birthday.collectAsState()
                        val value = birthday
                        ProfileInfoRow(MoriTileIcon(R.drawable.streak_icon_calendar, MoriTileHue.Coral), stringResource(R.string.birthday_title),
                            if (value == null) stringResource(R.string.birthday_none) else stringResource(R.string.birthday_value, value.day, value.month, value.year),
                            onBirthday)
                        Box(Modifier.padding(start = 62.dp).fillMaxWidth().height(1.dp).background(MoriColorPrimitives.hairline))
                        com.mori.memorymap.feature.stats.OriginRows(backdrop) { title, shown, open ->
                            ProfileInfoRow(MoriTileIcon(R.drawable.line_icon_map_pin, MoriTileHue.Azure), stringResource(title), shown, open)
                        }
                    }
                    AnimatedVisibility(state.step == EditProfileStep.Failed, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        Text(stringResource(R.string.edit_profile_failed), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
                            .background(MoriColorPrimitives.warm.copy(alpha = .12f), RoundedCornerShape(16.dp)).padding(14.dp),
                            color = MoriColorPrimitives.warm, style = MoriTypography.secondary)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            } }
            // The save button stays at the foot, above the keyboard.
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, MoriColorPrimitives.cream.copy(alpha = .9f))))
                .windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 20.dp, vertical = 12.dp)) {
                val save = stringResource(if (state.step == EditProfileStep.Saving) R.string.edit_profile_saving else R.string.edit_profile_save)
                MoriPrimaryAction(save, viewModel::save, Modifier.fillMaxWidth(),
                    enabled = state.step == EditProfileStep.Editing || state.step == EditProfileStep.Failed)
            }
        }
    }
}

/** The cover: a soft gradient, the photo in a gradient ring with a camera badge, the live name and the e-mail. */
@Composable
private fun ProfileCover(name: TextFieldState, email: String?, extras: ProfileExtrasStore, onAvatar: () -> Unit) {
    val version by extras.avatarVersion.collectAsState()
    val label = stringResource(R.string.avatar_edit)
    val moving = animatorScale() != 0f
    val pop = remember { Animatable(if (moving) .82f else 1f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .55f, stiffness = 380f)) }
    val press = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Box(Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(MoriColorPrimitives.gold.copy(alpha = .55f), MoriColorPrimitives.pink.copy(alpha = .45f),
                Color(0xFF8A7BFF).copy(alpha = .40f)))))
        Column(Modifier.fillMaxWidth().padding(top = 58.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
                Box(Modifier.size(124.dp).moriPress(press).shadow(12.dp, CircleShape, ambientColor = MoriColorPrimitives.deepWarm.copy(alpha = .3f),
                    spotColor = MoriColorPrimitives.deepWarm.copy(alpha = .3f)).clip(CircleShape)
                    .background(Brush.sweepGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange, MoriColorPrimitives.pink,
                        Color(0xFF8A7BFF), MoriColorPrimitives.gold)))
                    .padding(4.dp).clip(CircleShape).background(MoriColorPrimitives.cream).padding(3.dp).clip(CircleShape)
                    .background(MoriColorPrimitives.softWarm)
                    .clickable(press, indication = null, role = Role.Button, onClick = onAvatar).semantics { contentDescription = label },
                    contentAlignment = Alignment.Center) {
                    AvatarImage(extras.avatarFile, version, Modifier.fillMaxSize()) {
                        Text(name.text.toString().trim().take(1).uppercase().ifEmpty { "+" }, color = MoriColorPrimitives.deepWarm, style = MoriTypography.h1)
                    }
                }
                Box(Modifier.align(Alignment.BottomEnd).offset(x = (-2).dp, y = (-2).dp).size(38.dp).shadow(6.dp, CircleShape).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(MoriColorPrimitives.orange, MoriColorPrimitives.pink)))
                    .border(3.dp, MoriColorPrimitives.cream, CircleShape)
                    .clickable(role = Role.Button, onClick = onAvatar), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.line_icon_camera), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(Color.White))
                }
            }
            Text(name.text.toString().trim().ifEmpty { stringResource(R.string.edit_profile_name) }, Modifier.moriEntrance().semantics { heading() },
                color = MoriColorPrimitives.globalText, style = MoriTypography.h2, textAlign = TextAlign.Center, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            if (email != null) Text(email, Modifier.moriEntrance().background(MoriColorPrimitives.surface.copy(alpha = .8f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 5.dp), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        }
    }
}

/** A titled card of the edit page. */
@Composable
private fun ProfileSection(title: Int, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title).uppercase(), Modifier.padding(start = 6.dp).semantics { heading() },
            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption.copy(fontWeight = FontWeight.SemiBold))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MoriColorPrimitives.surface.copy(alpha = .9f))
            .border(1.dp, MoriColorPrimitives.hairline, RoundedCornerShape(24.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** A row with a coloured tile, its title and value, and a chevron; presses softly. */
@Composable
private fun ProfileInfoRow(tile: MoriTileIcon, title: String, value: String, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).moriPress(press).clip(RoundedCornerShape(16.dp))
        .clickable(press, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        MoriIconTile(tile, useFeatureColour = true, interaction = press)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.body)
            Text(value, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Image(painterResource(R.drawable.line_icon_chevron_right), null, Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(MoriColorPrimitives.globalSecondaryText))
    }
}

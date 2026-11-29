package com.mori.memorymap.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.common.MoriPageCard

/** Profile / Editable Avatar 386:751: the avatar, a tap opens the flow. */
@Composable
internal fun EditableAvatar(extras: ProfileExtrasStore, onClick: () -> Unit) {
    val version by extras.avatarVersion.collectAsState()
    val label = stringResource(R.string.avatar_edit)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(MoriColorPrimitives.softWarm)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
            AvatarImage(extras.avatarFile, version, Modifier.size(88.dp)) {
                Text("+", color = MoriColorPrimitives.deepWarm, style = MoriTypography.h1)
            }
        }
        Text(label, Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
            color = MoriColorPrimitives.deepWarm, style = MoriTypography.secondary)
    }
}

/** Profile / Birthday Selector 386:945: the saved date, or that none is added; a tap opens Birthday. */
@Composable
internal fun BirthdayRow(extras: ProfileExtrasStore, backdrop: CoreBackdropHandle, onClick: () -> Unit) {
    val birthday by extras.birthday.collectAsState()
    val value = birthday
    MoriPageCard(backdrop, Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.birthday_title), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
            Text(if (value == null) stringResource(R.string.birthday_none) else stringResource(R.string.birthday_value, value.day, value.month, value.year),
                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
}

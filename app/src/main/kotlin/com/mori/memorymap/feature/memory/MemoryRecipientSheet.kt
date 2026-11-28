package com.mori.memorymap.feature.memory

import com.mori.memorymap.designsystem.SheetGlyph
import com.mori.memorymap.designsystem.MoriSheetGlyph
import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriBottomSheet
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.friends.friendsFailureText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemoryRecipientSheet(vm: MemoryRecipients, memory: Memory?, hasPlace: Boolean, onAddPlace: (() -> Unit)? = null, onSave: () -> Unit) {
    val state by vm.state.collectAsState()
    val group = state.group ?: return
    val busy = state.sending || state.waitingForSave
    MoriBottomSheet(onDismissRequest = vm::dismiss, dismissEnabled = !busy, containerColor = MoriColorPrimitives.cream) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), contentPadding = PaddingValues(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Text(stringResource(audienceLabel(group)), style = MoriTypography.h2, color = MoriColorPrimitives.globalText)
                Text(stringResource(when {
                    group == Audience.Private -> R.string.recipient_revoke
                    memory != null -> R.string.recipient_edit
                    else -> R.string.recipient_choose
                }), Modifier.padding(vertical = 8.dp), style = MoriTypography.secondary, color = MoriColorPrimitives.globalSecondaryText)
                if (group != Audience.Private) Text(stringResource(if (hasPlace) R.string.recipient_pin else R.string.recipient_no_pin),
                    style = MoriTypography.caption, color = MoriColorPrimitives.globalSecondaryText)
            }
            if (!hasPlace && group != Audience.Private && onAddPlace != null) item {
                MoriSheetButton(stringResource(R.string.memory_location_add), onAddPlace, glyph = SheetGlyph.Plus)
            }
            if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (state.ready && group != Audience.Private && state.friends.isEmpty()) item {
                Text(stringResource(if (group == Audience.CloseFriends) R.string.recipient_no_close else R.string.recipient_no_friends))
            }
            if (state.friends.size > 1) item {
                MoriSheetButton(stringResource(if (state.selected.size == state.friends.size) R.string.map_pin_clear else R.string.map_pin_all),
                    vm::toggleAll, enabled = !busy)
            }
            items(state.friends, key = { it.uid }) { friend ->
                val checked = friend.uid in state.selected
                Surface(shape = RoundedCornerShape(16.dp), color = if (checked) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp)
                        .toggleable(checked, enabled = !busy, role = Role.Checkbox) { vm.toggle(friend.uid) }
                        .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(friend.name, Modifier.weight(1f), style = MoriTypography.title, color = MoriColorPrimitives.globalText)
                        val ink = if (checked) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalSecondaryText
                        Box(Modifier.size(23.dp).background(
                            if (checked) MoriColorPrimitives.cream else MoriColorPrimitives.surface, CircleShape)
                            .border(1.dp, ink.copy(alpha = .55f), CircleShape), contentAlignment = Alignment.Center) {
                            if (checked) MoriSheetGlyph(SheetGlyph.Check, ink, Modifier.size(16.dp))
                        }
                    }
                }
            }
            state.failure?.let { failure -> item { Text(stringResource(friendsFailureText(failure)), color = MoriColorPrimitives.globalText) } }
        }
        MoriSheetButton(stringResource(when {
            busy -> R.string.map_pin_saving
            !state.ready -> R.string.friends_retry
            group == Audience.Private -> R.string.recipient_make_private
            else -> R.string.map_pin_apply
        }), onClick = {
            if (!state.ready) vm.open(group, memory) else vm.confirm(memory, onSave)
        }, enabled = !busy && !state.loading && (group == Audience.Private || hasPlace) &&
            (state.failure != null || state.ready && (group == Audience.Private || state.selected.isNotEmpty())),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), prominent = true)
    }
}

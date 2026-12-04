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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.friends.friendsFailureText
import com.mori.memorymap.feature.friends.CloseFriendStar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemoryRecipientSheet(
    vm: MemoryRecipients,
    memory: Memory?,
    hasPlace: Boolean,
    onAddPlace: (() -> Unit)? = null,
    stageOnly: Boolean = false,
    onSave: (() -> Unit)? = null,
) {
    val state by vm.state.collectAsState()
    val group = state.group ?: return
    val busy = state.busy
    val existing = onSave == null
    val picking = stageOnly && memory == null && !busy
    MoriBottomSheet(onDismissRequest = vm::dismiss, dismissEnabled = !busy, containerColor = MoriColorPrimitives.cream) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Text(stringResource(audienceLabel(group)), Modifier.semantics { heading() },
                    style = MoriTypography.h2, color = MoriColorPrimitives.globalText)
                Text(stringResource(when {
                    group == Audience.Private -> R.string.recipient_revoke
                    existing -> R.string.recipient_edit
                    else -> R.string.recipient_choose
                }), Modifier.padding(vertical = 8.dp), style = MoriTypography.secondary, color = MoriColorPrimitives.globalSecondaryText)
            }
            if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.failure?.let { failure -> item {
                Text(stringResource(friendsFailureText(failure)), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MoriTypography.secondary, color = MoriColorPrimitives.globalText)
                if (memory != null && !existing) {
                    Text(stringResource(R.string.recipient_saved_on_device),
                        style = MoriTypography.secondary, color = MoriColorPrimitives.globalSecondaryText)
                }
            } }
            if (state.ready && group != Audience.Private && state.friends.isEmpty() && state.selected.isEmpty()) item {
                Text(stringResource(if (group == Audience.CloseFriends) R.string.recipient_no_close else R.string.recipient_no_friends),
                    style = MoriTypography.secondary, color = MoriColorPrimitives.globalSecondaryText)
                if (group == Audience.CloseFriends) MoriSheetButton(stringResource(R.string.recipient_show_friends),
                    { vm.open(Audience.Friends, memory) }, modifier = Modifier.padding(top = 6.dp))
            }
            if (state.ready && (state.friends.isNotEmpty() || state.selected.isNotEmpty()) && group != Audience.Private) item {
                Text(if (state.selected.isEmpty()) stringResource(R.string.recipient_select_one)
                    else pluralStringResource(R.plurals.recipient_selected_count, state.selected.size, state.selected.size),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MoriTypography.caption, color = MoriColorPrimitives.globalSecondaryText)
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
                        if (friend.closeFriend) CloseFriendStar(Modifier.padding(end = 8.dp))
                        val ink = if (checked) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalSecondaryText
                        Box(Modifier.size(23.dp).background(
                            if (checked) MoriColorPrimitives.cream else MoriColorPrimitives.surface, CircleShape)
                            .border(1.dp, ink.copy(alpha = .55f), CircleShape), contentAlignment = Alignment.Center) {
                            if (checked) MoriSheetGlyph(SheetGlyph.Check, ink, Modifier.size(16.dp))
                        }
                    }
                }
            }
            if (state.ready && (state.friends.isNotEmpty() || state.selected.isNotEmpty()) && group != Audience.Private) item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (hasPlace) {
                        Row(Modifier.fillMaxWidth().toggleable(state.includeLocation, enabled = !busy, role = Role.Switch,
                            onValueChange = vm::includeLocation), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.memory_publish_show_map), Modifier.weight(1f),
                                style = MoriTypography.title, color = MoriColorPrimitives.globalText)
                            Switch(checked = state.includeLocation, onCheckedChange = null, enabled = !busy)
                        }
                    } else if (onAddPlace != null && memory == null) {
                        MoriSheetButton(stringResource(R.string.memory_location_add), onAddPlace, glyph = SheetGlyph.Plus)
                    }
                    Text(stringResource(if (hasPlace && state.includeLocation) R.string.recipient_pin else R.string.recipient_no_pin),
                        style = MoriTypography.caption, color = MoriColorPrimitives.globalSecondaryText)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val empty = state.ready && group != Audience.Private && state.friends.isEmpty() && state.selected.isEmpty()
            if (!empty && !state.loading) {
                MoriSheetButton(stringResource(when {
                    busy -> R.string.map_pin_saving
                    state.failure != null -> R.string.friends_retry
                    group == Audience.Private -> R.string.recipient_make_private
                    picking -> R.string.recipient_done
                    existing -> R.string.recipient_apply_changes
                    else -> R.string.recipient_send
                }), onClick = {
                    when {
                        !state.ready -> vm.open(group, memory)
                        picking -> vm.finishPicking(hasPlace)
                        else -> vm.confirm(memory, onSave ?: {})
                    }
                }, enabled = state.canConfirm || (!state.ready && state.failure != null),
                    modifier = Modifier.fillMaxWidth(), prominent = true)
            }
            if (!busy) {
                MoriSheetButton(stringResource(if (memory != null && !existing) R.string.recipient_return_to_map
                    else R.string.recipient_cancel), vm::dismiss, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

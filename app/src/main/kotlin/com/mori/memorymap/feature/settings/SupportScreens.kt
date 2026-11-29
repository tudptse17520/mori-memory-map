package com.mori.memorymap.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import java.text.DateFormat
import java.util.Date

// "Góp ý & hỗ trợ" inside Help (owner decision 2026-11-15): my requests, a new one, one conversation with Mori.

private val Field get() = MoriColorPrimitives.surface.copy(alpha = 0.9f)

@Composable
private fun kindText(kind: String) = stringResource(when (kind) {
    "export" -> R.string.support_kind_export
    "delete" -> R.string.support_kind_delete
    else -> R.string.support_kind_support
})

@Composable
private fun statusText(t: SupportTicket) = stringResource(when {
    t.status == "solved" -> R.string.support_status_solved
    t.lastFromAdmin -> R.string.support_status_answered
    else -> R.string.support_status_sent
})

private fun whenText(at: Long?): String = at?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it)) } ?: ""

/** The part of Help that lists my requests and opens a new one. */
@Composable
internal fun SupportSection(viewModel: SupportViewModel, onNew: () -> Unit, onOpen: (String) -> Unit) {
    val feed by viewModel.tickets.collectAsState()
    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.support_title), color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
        Text(stringResource(R.string.support_body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        PrimaryPill(stringResource(R.string.support_new), enabled = true, onClick = onNew)
        when (val f = feed) {
            is SupportFeed.Ready -> f.items.forEach { t ->
                Row(Modifier.fillMaxWidth().background(Field, RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button) { onOpen(t.id) }.padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.subject, color = MoriColorPrimitives.globalText, style = MoriTypography.body, maxLines = 2)
                        Text("${kindText(t.kind)} · ${whenText(t.updatedAt)}", color = MoriColorPrimitives.globalSecondaryText,
                            style = MoriTypography.secondary)
                    }
                    Text(statusText(t), Modifier.background(
                        if (t.lastFromAdmin && t.status != "solved") MoriColorPrimitives.warm else MoriColorPrimitives.softWarm, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                        color = if (t.lastFromAdmin && t.status != "solved") Color.White else MoriColorPrimitives.globalText,
                        style = MoriTypography.secondary)
                }
            }
            is SupportFeed.Failed -> Text(stringResource(R.string.support_offline), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            SupportFeed.Loading -> Unit
        }
    }
}

@Composable
private fun PrimaryPill(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .background(if (enabled) MoriColorPrimitives.warm else MoriColorPrimitives.softWarm, RoundedCornerShape(26.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, style = MoriTypography.button)
    }
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit) {
    Text(label, Modifier.background(if (on) MoriColorPrimitives.warm else Field, CircleShape)
        .border(1.dp, if (on) Color.Transparent else MoriColorPrimitives.softWarm, CircleShape)
        .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }
        .padding(horizontal = 14.dp, vertical = 8.dp),
        color = if (on) Color.White else MoriColorPrimitives.globalText, style = MoriTypography.secondary)
}

@Composable
private fun InputBox(state: TextFieldState, hint: String, lines: Int, max: Int) {
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).background(Field, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp)) {
        if (state.text.isEmpty()) Text(hint, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
        BasicTextField(state, Modifier.fillMaxWidth().semantics { contentDescription = hint },
            textStyle = MoriTypography.body.copy(color = MoriColorPrimitives.globalText),
            lineLimits = if (lines == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(minHeightInLines = lines, maxHeightInLines = 10),
            inputTransformation = androidx.compose.foundation.text.input.InputTransformation { if (length > max) revertAllChanges() },
            cursorBrush = SolidColor(MoriColorPrimitives.warm))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SupportCompose(viewModel: SupportViewModel, onSent: (String) -> Unit) {
    val draft by viewModel.draft.collectAsState()
    val ready = supportDraft(viewModel.subject.text.toString(), viewModel.body.text.toString()) != null
    Column(Modifier.fillMaxWidth().padding(20.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.support_kind_label), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TicketKind.entries.forEach { k -> Choice(kindText(k.key), draft.kind == k) { viewModel.setKind(k) } }
        }
        if (draft.kind == TicketKind.Support) {
            Text(stringResource(R.string.support_category_label), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TicketCategory.entries.forEach { c -> Choice(stringResource(categoryText(c)), draft.category == c) { viewModel.setCategory(c) } }
            }
        } else {
            Text(stringResource(if (draft.kind == TicketKind.Export) R.string.support_export_note else R.string.support_delete_note),
                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
        InputBox(viewModel.subject, stringResource(R.string.support_subject), 1, SUPPORT_SUBJECT_MAX)
        InputBox(viewModel.body, stringResource(R.string.support_message), 5, SUPPORT_TEXT_MAX)
        if (draft.failed) Text(stringResource(R.string.support_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MoriColorPrimitives.warm, style = MoriTypography.secondary)
        PrimaryPill(stringResource(if (draft.sending) R.string.support_sending else R.string.support_send), enabled = ready && !draft.sending) {
            viewModel.send(onSent)
        }
    }
}

private fun categoryText(c: TicketCategory) = when (c) {
    TicketCategory.Account -> R.string.support_cat_account
    TicketCategory.Sync -> R.string.support_cat_sync
    TicketCategory.Map -> R.string.support_cat_map
    TicketCategory.Friends -> R.string.support_cat_friends
    TicketCategory.Plus -> R.string.support_cat_plus
    TicketCategory.Bug -> R.string.support_cat_bug
    TicketCategory.Idea -> R.string.support_cat_idea
    TicketCategory.Other -> R.string.support_cat_other
}

/** One request: the messages with Mori, live, and a reply box. */
@Composable
internal fun SupportThread(viewModel: SupportViewModel) {
    val feed by viewModel.messages.collectAsState()
    val replying by viewModel.replying.collectAsState()
    val list = (feed as? SupportFeed.Ready)?.items.orEmpty()
    val state = rememberLazyListState()
    LaunchedEffect(list.size) { if (list.isNotEmpty()) state.animateScrollToItem(list.lastIndex) }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state, contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { m ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (m.fromAdmin) Alignment.CenterStart else Alignment.CenterEnd) {
                    Column(Modifier.widthIn(max = 300.dp).background(if (m.fromAdmin) Field else MoriColorPrimitives.warm, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(stringResource(if (m.fromAdmin) R.string.support_from_mori else R.string.support_from_you),
                            color = if (m.fromAdmin) MoriColorPrimitives.warm else Color.White.copy(alpha = 0.85f), style = MoriTypography.secondary)
                        Text(m.text, color = if (m.fromAdmin) MoriColorPrimitives.globalText else Color.White, style = MoriTypography.body)
                        Text(if (m.pending) stringResource(R.string.support_sending) else whenText(m.at),
                            color = if (m.fromAdmin) MoriColorPrimitives.globalSecondaryText else Color.White.copy(alpha = 0.75f), style = MoriTypography.secondary)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(12.dp),
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { InputBox(viewModel.reply, stringResource(R.string.support_reply_hint), 1, SUPPORT_TEXT_MAX) }
            val canSend = !replying && viewModel.reply.text.isNotBlank()
            Box(Modifier.size(52.dp).background(if (canSend) MoriColorPrimitives.warm else MoriColorPrimitives.softWarm, CircleShape)
                .clickable(enabled = canSend, role = Role.Button, onClick = viewModel::sendReply), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.support_send), color = Color.White, style = MoriTypography.secondary)
            }
        }
    }
}

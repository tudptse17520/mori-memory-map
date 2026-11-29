package com.mori.memorymap.feature.gallery

import com.mori.memorymap.designsystem.MoriBottomSheet
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.MemoryReactions
import com.mori.memorymap.feature.friends.QuickReactions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** My feeling for each memory, kept on this phone (the photo viewer's "Thêm cảm xúc"). */
class MemoryFeelings private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("mori-feelings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(prefs.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap())
    val all: StateFlow<Map<String, String>> = state.asStateFlow()

    fun set(memoryId: String, emoji: String?) {
        prefs.edit().apply { if (emoji == null) remove(memoryId) else putString(memoryId, emoji) }.apply()
        state.value = if (emoji == null) state.value - memoryId else state.value + (memoryId to emoji)
    }

    companion object {
        @Volatile private var instance: MemoryFeelings? = null
        fun of(context: Context): MemoryFeelings = instance ?: synchronized(this) {
            instance ?: MemoryFeelings(context.applicationContext).also { instance = it }
        }
    }
}

/**
 * "Thêm cảm xúc" (owner 2026-11-16: no static buttons): my feeling for this memory, one tap (again to take it back),
 * sent on its shares too so the friends who have it see it; then what each friend chose, live.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemoryReactionsSheet(memoryId: String, friends: FriendsRepository?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val feelings = MemoryFeelings.of(context)
    val all by feelings.all.collectAsState()
    val mine = all[memoryId]
    val flow = remember(memoryId, friends) { friends?.memoryReactions(memoryId) ?: flowOf(MemoryReactions(loaded = true)) }
    val remote by flow.collectAsState(MemoryReactions())
    val scope = rememberCoroutineScope()
    MoriBottomSheet(onDismissRequest = onDismiss,
        containerColor = MoriColorPrimitives.cream) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.memory_reactions_mine), Modifier.semantics { heading() },
                color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (emoji in QuickReactions) {
                    val chosen = emoji == mine
                    Box(Modifier.size(48.dp).background(if (chosen) MoriColorPrimitives.warmFill.copy(alpha = 0.32f) else MoriColorPrimitives.globalText.copy(alpha = 0.06f), CircleShape)
                        .semantics { selected = chosen }
                        .clickable(role = Role.Button) {
                            val next = if (chosen) null else emoji
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            feelings.set(memoryId, next)
                            if (friends != null) scope.launch { remote.shareIds.forEach { friends.react(it, next) } }
                        }, contentAlignment = Alignment.Center) {
                        Text(emoji, style = MoriTypography.title)
                    }
                }
            }
            Text(stringResource(R.string.memory_reactions_mine_note), color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.caption)
            Text(stringResource(R.string.memory_reactions_friends), Modifier.padding(top = 8.dp).semantics { heading() },
                color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            val status = when {
                friends == null -> stringResource(R.string.memory_reactions_signed_out)
                !remote.loaded -> stringResource(R.string.memory_reactions_loading)
                remote.failed -> stringResource(R.string.memory_reactions_failed)
                remote.sharedWith == 0 -> stringResource(R.string.memory_reactions_not_shared)
                remote.friends.isEmpty() -> pluralStringResource(R.plurals.memory_reactions_none, remote.sharedWith, remote.sharedWith)
                else -> null
            }
            if (status != null) Text(status, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            for (r in remote.friends) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(r.emoji, style = MoriTypography.title)
                    Text(r.name ?: stringResource(R.string.memory_reactions_friend), Modifier.weight(1f), color = MoriColorPrimitives.globalText,
                        style = MoriTypography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

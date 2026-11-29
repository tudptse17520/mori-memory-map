package com.mori.memorymap.feature.settings

import com.mori.memorymap.designsystem.MoriBottomSheet
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.friends.SharedMemory
import com.mori.memorymap.feature.live.LiveLocationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the privacy rows say for real (owner 2026-11-16: no static rows): shared memories, live location. */
@Immutable
data class PrivacyExtras(val shares: List<SharedMemory>? = null, val liveWith: Int? = null)

class PrivacyExtrasViewModel(private val friends: FriendsRepository?, private val live: LiveLocationRepository?,
    private val clock: () -> Long = System::currentTimeMillis,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) : ViewModel(scope) {
    private val mutable = MutableStateFlow(PrivacyExtras())
    val state: StateFlow<PrivacyExtras> = mutable.asStateFlow()

    /** On every resume: friends may have shared or stopped sharing meanwhile. */
    fun refresh() {
        viewModelScope.launch {
            val overview = (friends?.overview() as? FriendsResult.Ok)?.value
            val shares = overview?.let { (it.received + it.sent).sortedByDescending { s -> s.sentAtMillis ?: s.capturedAt } }
            mutable.update { it.copy(shares = shares ?: it.shares) }
        }
        viewModelScope.launch {
            val consents = live?.let { withTimeoutOrNull(5_000) { it.consents().first() } }
            if (consents != null) mutable.update { it.copy(liveWith = consents.count { c -> c.mine(clock()) }) }
        }
    }
}

/** "Ký ức chung": every memory shared between me and a friend, both ways, newest first; a tap opens it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SharedMemoriesSheet(shares: List<SharedMemory>, onOpen: (SharedMemory) -> Unit, onDismiss: () -> Unit) {
    MoriBottomSheet(onDismissRequest = onDismiss,
        containerColor = MoriColorPrimitives.cream) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.privacy_shared_memories), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
                style = MoriTypography.h2)
            if (shares.isEmpty()) Text(stringResource(R.string.privacy_shared_none), color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.secondary)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shares, key = { it.id }) { share ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MoriColorPrimitives.surface)
                        .clickable(role = Role.Button) { onOpen(share) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val image = remember(share.id) {
                            share.thumbnail?.let { b -> runCatching { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull() }
                        }
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(MoriColorPrimitives.softWarm)) {
                            if (image != null) Image(image, null, Modifier.size(56.dp), contentScale = ContentScale.Crop)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(share.title ?: stringResource(R.string.friends_untitled), color = MoriColorPrimitives.globalText,
                                style = MoriTypography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(if (share.incoming) R.string.privacy_shared_from else R.string.privacy_shared_to,
                                share.otherName.ifEmpty { "…" }), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** The privacy policy inside the app (res/raw/privacy_policy.txt, made from docs/store/privacy-policy.md). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PolicySheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val blocks = remember {
        val raw = runCatching { context.resources.openRawResource(R.raw.privacy_policy).bufferedReader(Charsets.UTF_8).readText() }.getOrDefault("")
        // Joins wrapped lines into paragraphs and bullets.
        val out = mutableListOf<String>()
        raw.split('\n').forEach { line ->
            when {
                line.isBlank() -> out += ""
                line.startsWith("  ") && out.isNotEmpty() && out.last().isNotEmpty() -> out[out.lastIndex] = out.last() + " " + line.trim()
                out.isNotEmpty() && out.last().isNotEmpty() && !line.startsWith("#") && !line.startsWith("- ") &&
                    !out.last().startsWith("#") -> out[out.lastIndex] = out.last() + " " + line.trim()
                else -> out += line
            }
        }
        out.filter { it.isNotEmpty() }
    }
    MoriBottomSheet(onDismissRequest = onDismiss,
        containerColor = MoriColorPrimitives.cream) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(blocks) { b ->
                when {
                    b.startsWith("## ") -> Text(b.removePrefix("## "), Modifier.padding(top = 8.dp).semantics { heading() },
                        color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                    b.startsWith("# ") -> Text(b.removePrefix("# "), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
                        style = MoriTypography.h2)
                    b.startsWith("- ") -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("•", color = MoriColorPrimitives.warm, style = MoriTypography.body, fontWeight = FontWeight.Bold)
                        Text(b.removePrefix("- "), color = MoriColorPrimitives.globalText, style = MoriTypography.secondary)
                    }
                    else -> Text(b, color = MoriColorPrimitives.globalText, style = MoriTypography.secondary)
                }
            }
            item { Box(Modifier.padding(bottom = 24.dp)) }
        }
    }
}

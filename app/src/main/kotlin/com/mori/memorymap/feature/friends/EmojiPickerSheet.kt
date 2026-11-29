package com.mori.memorymap.feature.friends

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import kotlinx.coroutines.launch

private enum class EmojiSection(val glyph: String, @StringRes val title: Int) {
    Recent("\u25F7", R.string.emoji_recent), Faces("😀", R.string.emoji_faces), People("✋", R.string.emoji_people),
    Nature("🌿", R.string.emoji_nature), Food("🍓", R.string.emoji_food), Travel("🧭", R.string.emoji_travel),
    Activities("⚽", R.string.emoji_activities), Objects("💡", R.string.emoji_objects), Symbols("💠", R.string.emoji_symbols),
    Flags("🏳️", R.string.emoji_flags),
}

private object EmojiCatalog {
    private var cached: List<List<List<String>>>? = null

    @Synchronized
    fun read(context: Context): List<List<List<String>>> = cached ?: context.assets
        .open("emoji/catalog17.txt").bufferedReader().use { reader ->
            reader.readText().trim().split("\n\n").map { section -> section.lineSequence().map { it.split('\t') }.toList() }
        }.also { cached = it }
}

@Composable
internal fun EmojiPickerSheet(
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    panel: Color? = null,
    inkOverride: Color? = null,
) {
    val theme = LocalChatTheme.current
    val ink = inkOverride ?: theme.panelInk
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("mori-emoji-picker", Context.MODE_PRIVATE) }
    val all = remember(context) { EmojiCatalog.read(context) }
    val recents = remember { prefs.getString("recent", null)?.split('\n') ?: QuickReactions.take(7) }
    val sections = remember(all, recents) { listOf(recents.filter { it.isNotBlank() }.map(::listOf)) + all }
    val starts = remember(sections) { sections.runningFold(0) { start, section -> start + section.size + 1 }.dropLast(1) }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val active by remember(grid, starts) { derivedStateOf { starts.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceAtLeast(0) } }
    var tones by remember { mutableStateOf<List<String>?>(null) }
    val choose: (String) -> Unit = { emoji ->
        prefs.edit().putString("recent", (listOf(emoji) + recents).distinct().take(28).joinToString("\n")).apply()
        onPick(emoji)
    }
    MoriBottomSheet(onDismissRequest = onDismiss, containerColor = panel ?: theme.panelSurface, contentColor = ink) {
        Column(Modifier.fillMaxWidth().heightIn(max = 490.dp).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 7.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (tones == null) R.string.emoji_picker_title else R.string.emoji_skin),
                    Modifier.weight(1f).semantics { heading() }, color = ink, style = MoriTypography.title)
                MoriSheetIcon(stringResource(R.string.map_pin_close), SheetGlyph.Close,
                    onClick = { if (tones == null) onDismiss() else tones = null }, ink = ink, fill = ink.copy(alpha = .08f))
            }
            val alternatives = tones
            if (alternatives == null) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    EmojiSection.entries.forEachIndexed { index, section ->
                        val label = stringResource(section.title)
                        val selected = index == active
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                            .background(ink.copy(alpha = if (selected) .16f else .04f))
                            .selectable(selected, role = Role.Tab) { scope.launch { grid.scrollToItem(starts[index]) } }
                            .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                            Text(section.glyph, Modifier.clearAndSetSemantics {}, color = ink, fontSize = 20.sp)
                        }
                    }
                }
                LazyVerticalGrid(GridCells.Adaptive(minSize = 44.dp), Modifier.fillMaxWidth().weight(1f), state = grid,
                    contentPadding = PaddingValues(bottom = 6.dp)) {
                    sections.forEachIndexed { section, choices ->
                        item(key = "heading-$section", span = { GridItemSpan(maxLineSpan) }) {
                            Text(stringResource(EmojiSection.entries[section].title),
                                Modifier.padding(start = 8.dp, top = 12.dp, bottom = 5.dp).semantics { heading() },
                                color = ink, style = MoriTypography.caption)
                        }
                        items(choices, key = { "$section/${it.first()}" }) { variants ->
                            MoriEmojiButton(variants.first(), choose,
                                more = if (variants.size > 1) ({ tones = variants }) else null, ink = ink)
                        }
                    }
                }
            } else {
                LazyVerticalGrid(GridCells.Adaptive(46.dp), Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                    items(alternatives, key = { it }) { MoriEmojiButton(it, choose, ink = ink) }
                }
            }
        }
    }
}

@Composable
internal fun MoriEmojiButton(emoji: String, onPick: (String) -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, checked: Boolean = false, more: (() -> Unit)? = null,
    ink: Color = MoriColorPrimitives.globalText) {
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(R.string.emoji_choose, emoji)
    val shape = RoundedCornerShape(13.dp)
    Box(modifier.heightIn(min = 44.dp).moriPress(interaction).clip(shape)
        .background(ink.copy(alpha = if (checked) .17f else .03f))
        .then(if (checked) Modifier.border(1.dp, ink.copy(alpha = .4f), shape) else Modifier)
        .combinedClickable(interactionSource = interaction, indication = null, enabled = enabled,
            role = Role.Button, onClick = { onPick(emoji) }, onLongClick = more)
        .semantics { contentDescription = label; selected = checked }, contentAlignment = Alignment.Center) {
        Text(emoji, Modifier.clearAndSetSemantics {}, fontSize = 22.sp,
            color = ink.copy(alpha = if (enabled) 1f else .4f))
        if (more != null) Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).size(3.dp)
            .background(ink.copy(alpha = .5f), CircleShape))
    }
}

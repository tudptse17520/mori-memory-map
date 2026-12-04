package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.onboarding.GuideKind
import com.mori.memorymap.feature.onboarding.guideAnchor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.settings.SettingsRowView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Immutable
data class ChatStyleUi(val saving: Boolean = false, val failure: com.mori.memorymap.feature.cloud.CloudFailure? = null)

/** The chat's look for one pair: read live, changed for both (owner 2026-11-16). */
class ChatStyleViewModel(private val repository: ChatStyleRepository, private val pairId: String,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) : ViewModel(scope) {
    val style: StateFlow<ChatStyle> = repository.style(pairId).stateIn(viewModelScope, SharingStarted.Eagerly, ChatStyle())
    private val ui = MutableStateFlow(ChatStyleUi())
    val state: StateFlow<ChatStyleUi> = ui.asStateFlow()

    private fun run(block: suspend () -> FriendsResult<Unit>) {
        ui.value = ChatStyleUi(saving = true)
        viewModelScope.launch {
            ui.value = when (val r = block()) {
                is FriendsResult.Ok -> ChatStyleUi()
                is FriendsResult.Failed -> ChatStyleUi(failure = r.failure)
            }
        }
    }

    fun theme(id: String) = run { repository.setTheme(pairId, id) }
    fun quick(list: List<String>) = run { repository.setQuick(pairId, list) }
    fun addEffect(effect: WordEffect) = run {
        val rest = style.value.effects.filterNot { foldWords(it.word) == foldWords(effect.word) }
        repository.setEffects(pairId, (listOf(effect) + rest).take(CHAT_EFFECTS_MAX))
    }
    fun removeEffect(word: String) = run { repository.setEffects(pairId, style.value.effects.filterNot { it.word == word }) }
}

/** "Tuỳ chỉnh đoạn chat" on the friend's page: theme, quick reactions, word effects, each in its own sheet. */
@Composable
internal fun ChatCustomizeSection(vm: ChatStyleViewModel, backdrop: CoreBackdropHandle) {
    val style by vm.style.collectAsState()
    var sheet by remember { mutableIntStateOf(0) }
    SettingsRowView(stringResource(R.string.chat_style_theme), stringResource(themeName(style.themeId)), null, backdrop,
        tile = MoriTileIcon(R.drawable.line_icon_palette, MoriTileHue.Violet), onClick = { sheet = 1 })
    SettingsRowView(stringResource(R.string.chat_style_quick), style.quick.joinToString(" "), null, backdrop,
        tile = MoriTileIcon(R.drawable.line_icon_heart, MoriTileHue.Rose), onClick = { sheet = 2 })
    SettingsRowView(stringResource(R.string.chat_style_effects), stringResource(R.string.chat_style_effects_count, style.effects.size),
        null, backdrop, tile = MoriTileIcon(R.drawable.line_icon_flame, MoriTileHue.Gold), onClick = { sheet = 3 })
    val writeState by vm.state.collectAsState()
    writeState.failure?.let { Text(stringResource(friendsFailureText(it)), color = MoriColorPrimitives.warm) }
    androidx.compose.runtime.CompositionLocalProvider(LocalChatTheme provides style.theme) {
    when (sheet) {
        1 -> ThemeSheet(style.themeId, onPick = vm::theme, onDismiss = { sheet = 0 })
        2 -> QuickSheet(style.quick, onSave = { vm.quick(it) }, onDismiss = { sheet = 0 })
        3 -> EffectsSheet(style.effects, onAdd = vm::addEffect, onRemove = vm::removeEffect, onDismiss = { sheet = 0 })
        }
    }
}

/** The theme's name in the app's words. */
internal fun themeName(id: String): Int = when (id) {
    "dalat_sunset" -> R.string.theme_dalat_sunset
    "hoian_lantern" -> R.string.theme_hoian_lantern
    "nhatrang_sea" -> R.string.theme_nhatrang_sea
    "saigon_neon" -> R.string.theme_saigon_neon
    "milk_coffee" -> R.string.theme_milk_coffee
    "lotus" -> R.string.theme_lotus
    "aurora" -> R.string.theme_aurora
    "cherry_blossom" -> R.string.theme_cherry_blossom
    "pine_forest" -> R.string.theme_pine_forest
    "starry_night" -> R.string.theme_starry_night
    "cotton_candy" -> R.string.theme_cotton_candy
    "lavender" -> R.string.theme_lavender
    "deep_ocean" -> R.string.theme_deep_ocean
    "rainy_day" -> R.string.theme_rainy_day
    "autumn_maple" -> R.string.theme_autumn_maple
    "mint_lime" -> R.string.theme_mint_lime
    "bubble_tea" -> R.string.theme_bubble_tea
    "galaxy" -> R.string.theme_galaxy
    "strawberry" -> R.string.theme_strawberry
    "morning_mist" -> R.string.theme_morning_mist
    "golden_hour" -> R.string.theme_golden_hour
    "matcha" -> R.string.theme_matcha
    "snow" -> R.string.theme_snow
    else -> R.string.theme_mori
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoriSheet(title: Int, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ChatPanel(onDismiss, androidx.compose.ui.platform.LocalContext.current.resources.getResourceEntryName(title)) {
        Text(stringResource(title), Modifier.guideAnchor(title, kind = GuideKind.Screen).semantics { heading() },
            color = LocalChatTheme.current.panelInk, style = MoriTypography.h2)
        content()
    }
}

/** Every theme as a small live preview (its background, a bubble of each side, its motif); the chosen one ringed. */
@Composable
internal fun ThemeSheet(chosen: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    MoriSheet(R.string.chat_style_theme, onDismiss) {
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().heightIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(ChatThemes, key = { it.id }) { theme ->
                val on = theme.id == chosen
                val ring by animateFloatAsState(if (on) 1f else 0f, MoriMotion.stiff(), label = "ring")
                val name = stringResource(themeName(theme.id))
                Column(Modifier.guideAnchor(name, GuideKind.Choice).graphicsLayer { scaleX = 1f + 0.04f * ring; scaleY = scaleX }
                    .semantics { selected = on; contentDescription = name }
                    .clickable(role = Role.RadioButton) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onPick(theme.id) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemePreview(theme, Modifier.fillMaxWidth().aspectRatio(0.72f)
                        .border(3.dp, LocalChatTheme.current.panelAccent.copy(alpha = ring), RoundedCornerShape(18.dp)))
                    Text(name, color = LocalChatTheme.current.panelInk, style = MoriTypography.caption, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun ThemePreview(theme: ChatTheme, modifier: Modifier) {
    val bg = if (theme.background.isEmpty()) Brush.verticalGradient(listOf(MoriColorPrimitives.cream, MoriColorPrimitives.softWarm))
        else Brush.verticalGradient(theme.background)
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(bg).padding(10.dp)) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.width(52.dp).height(18.dp).background(if (theme.mine.isEmpty()) SolidColor(MoriColorPrimitives.surface)
                else SolidColor(theme.theirs), RoundedCornerShape(9.dp)))
            Box(Modifier.align(Alignment.End).width(60.dp).height(18.dp).background(if (theme.mine.isEmpty())
                SolidColor(MoriColorPrimitives.warmFill) else Brush.linearGradient(theme.mine), RoundedCornerShape(9.dp)))
        }
        theme.motif?.let { Text(it, Modifier.align(Alignment.TopEnd), fontSize = 18.sp) }
    }
}

/** The quick reactions: up to 8, the first is the one-tap send; tap one to change it, hold to take it away. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun QuickSheet(current: List<String>, onSave: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var list by remember { mutableStateOf(current) }
    var picking by remember { mutableStateOf(false) }
    val view = LocalView.current
    ChatPanel(onDismiss, "chat-quick-reactions") {
        Text(stringResource(R.string.chat_style_quick), color = LocalChatTheme.current.panelInk, style = MoriTypography.h2)
        Text(stringResource(R.string.chat_style_quick_hint), color = LocalChatTheme.current.panelInk.copy(alpha = .82f), style = MoriTypography.secondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            list.forEachIndexed { i, emoji ->
                Box(Modifier.size(56.dp).background(if (i == 0) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface, CircleShape)
                    .border(if (i == 0) 2.dp else 0.dp, if (i == 0) LocalChatTheme.current.panelAccent else Color.Transparent, CircleShape)
                    .combinedClickable(onClick = { list = (listOf(emoji) + list).distinct() }, onLongClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        if (list.size > 1) list = list.filterIndexed { j, _ -> j != i }
                    }).semantics { contentDescription = emoji; selected = i == 0 }, contentAlignment = Alignment.Center) {
                    Text(emoji, fontSize = 26.sp)
                }
            }
            Box(Modifier.size(56.dp).border(2.dp, MoriColorPrimitives.hairline, CircleShape)
                .clickable(role = Role.Button) { picking = true }, contentAlignment = Alignment.Center) {
                Text("+", color = LocalChatTheme.current.panelAccent, style = MoriTypography.h2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetButton(stringResource(R.string.chat_style_reset), primary = false) { list = DefaultQuickReactions }
            SheetButton(stringResource(R.string.chat_style_save), primary = true) { onSave(list); onDismiss() }
        }
    }
    if (picking) {
        EmojiPickerSheet(onPick = { emoji ->
            list = (listOf(emoji) + list).distinct().take(CHAT_QUICK_MAX)
            picking = false
        }, onDismiss = { picking = false })
    }
}

/**
 * Word effects: the chat's own words, each with an emoji or a small image of one's own, then Mori's defaults. Adding:
 * type the word, pick an emoji or an image, see it rain, save.
 */
@Composable
private fun EffectsSheet(effects: List<WordEffect>, onAdd: (WordEffect) -> Unit, onRemove: (String) -> Unit, onDismiss: () -> Unit) {
    val word = rememberTextFieldState()
    var emoji by remember { mutableStateOf<String?>(null) }
    var icon by remember { mutableStateOf<ByteArray?>(null) }
    var picking by remember { mutableStateOf(false) }
    var preview by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.IO) { effectIcon(context, uri) }
            if (bytes != null) { icon = bytes; emoji = null }
        }
    }
    MoriSheet(R.string.chat_style_effects, onDismiss) {
      Box {
       Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.chat_style_effects_hint), color = LocalChatTheme.current.panelInk.copy(alpha = .75f), style = MoriTypography.secondary)
            // Adding one
            Column(Modifier.fillMaxWidth().background(LocalChatTheme.current.panelTint, RoundedCornerShape(20.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val placeholder = stringResource(R.string.chat_style_effect_word)
                Box(Modifier.fillMaxWidth().background(LocalChatTheme.current.panelSurface, RoundedCornerShape(14.dp)).padding(12.dp)) {
                    if (word.text.isEmpty()) Text(placeholder, color = LocalChatTheme.current.panelInk.copy(alpha = .75f), style = MoriTypography.body)
                    BasicTextField(word, Modifier.fillMaxWidth().semantics { contentDescription = placeholder },
                        textStyle = MoriTypography.body.copy(color = LocalChatTheme.current.panelInk), lineLimits = TextFieldLineLimits.SingleLine,
                        cursorBrush = SolidColor(MoriColorPrimitives.warm))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EffectGlyph(WordEffect("", emoji, icon), 48)
                    SheetButton(stringResource(R.string.chat_style_effect_emoji), primary = false) { picking = true }
                    SheetButton(stringResource(R.string.chat_style_effect_image), primary = false) {
                        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                }
                val ready = word.text.trim().isNotEmpty() && word.text.length <= CHAT_EFFECT_WORD_MAX && (emoji != null || icon != null)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SheetButton(stringResource(R.string.chat_style_effect_preview), primary = false, enabled = emoji != null || icon != null) { preview++ }
                    SheetButton(stringResource(R.string.chat_style_save), primary = true, enabled = ready) {
                        onAdd(WordEffect(word.text.toString().trim(), emoji, icon))
                        word.edit { replace(0, length, "") }; emoji = null; icon = null
                    }
                }
            }
            // The chat's own, then Mori's
            Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                effects.forEach { e -> EffectRow(e, removable = true) { onRemove(e.word) } }
                Text(stringResource(R.string.chat_style_effects_defaults).uppercase(), Modifier.padding(top = 6.dp),
                    color = LocalChatTheme.current.panelInk.copy(alpha = .75f), style = MoriTypography.caption)
                DefaultWordEffects.filterNot { d -> effects.any { foldWords(it.word) == foldWords(d.word) } }
                    .forEach { e -> EffectRow(e, removable = false) {} }
            }
       }
        // The preview rains over the sheet itself (the sheet is its own window).
        WordRain(if (preview > 0) WordEffect("", emoji, icon) else null, preview, Modifier.matchParentSize())
      }
    }
    if (picking) EmojiPickerSheet(onPick = { emoji = it; icon = null; picking = false }, onDismiss = { picking = false })
}

@Composable
private fun EffectRow(effect: WordEffect, removable: Boolean, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(LocalChatTheme.current.panelTint.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
        .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        EffectGlyph(effect, 32)
        Text(effect.word, Modifier.weight(1f), color = LocalChatTheme.current.panelInk, style = MoriTypography.body, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        if (removable) {
            val remove = stringResource(R.string.chat_style_effect_remove, effect.word)
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove)
                .semantics { contentDescription = remove }, contentAlignment = Alignment.Center) {
                Text("✕", color = LocalChatTheme.current.panelInk.copy(alpha = .75f), style = MoriTypography.body)
            }
        }
    }
}

@Composable
private fun EffectGlyph(effect: WordEffect, sizeDp: Int) {
    val image = remember(effect.icon) { effect.icon?.let { b -> runCatching { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull() } }
    Box(Modifier.size(sizeDp.dp).background(MoriColorPrimitives.softWarm, CircleShape), contentAlignment = Alignment.Center) {
        when {
            image != null -> Image(image, null, Modifier.size((sizeDp * 0.72f).dp).clip(RoundedCornerShape(8.dp)))
            effect.emoji != null -> Text(effect.emoji, fontSize = (sizeDp * 0.5f).sp)
            else -> Text("?", color = LocalChatTheme.current.panelInk.copy(alpha = .75f))
        }
    }
}

@Composable
private fun SheetButton(label: String, primary: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp).clip(CircleShape)
        .background(if (!enabled) LocalChatTheme.current.panelTint.copy(alpha = 0.55f) else if (primary) LocalChatTheme.current.panelAccent else LocalChatTheme.current.panelTint)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (primary && enabled) { if (LocalChatTheme.current.panelAccent.luminance() > .4f) Color.Black else Color.White } else LocalChatTheme.current.panelInk.copy(alpha = if (enabled) 1f else .45f),
            style = MoriTypography.secondary, maxLines = 1)
    }
}

/** A square image of one's own for a word effect: 96 px, small enough for the chat document (≤ 16 KB). */
internal fun effectIcon(context: Context, uri: Uri): ByteArray? = runCatching {
    val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = 4 })
    } ?: return null
    val side = minOf(decoded.width, decoded.height)
    val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
    for ((size, quality) in listOf(96 to 85, 96 to 70, 72 to 70, 64 to 60)) {
        val out = ByteArrayOutputStream()
        Bitmap.createScaledBitmap(square, size, size, true).compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (out.size() <= CHAT_EFFECT_ICON_MAX_BYTES) return out.toByteArray()
    }
    null
}.getOrNull()

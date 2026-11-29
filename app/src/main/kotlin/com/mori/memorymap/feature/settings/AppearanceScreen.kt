package com.mori.memorymap.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlinx.coroutines.flow.asStateFlow
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.onboarding.calmBackground

@Immutable
data class AppearanceUiState(val saved: Appearance, val saving: Boolean = false, val saveFailed: Boolean = false)

class AppearanceViewModel(
    private val store: AppearanceStore,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val mutable = MutableStateFlow(AppearanceUiState(store.appearance.value))
    val state: StateFlow<AppearanceUiState> = mutable.asStateFlow()

    fun pick(appearance: Appearance) {
        if (mutable.value.saving || appearance == mutable.value.saved && !mutable.value.saveFailed) return
        mutable.value = mutable.value.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            val success = store.set(appearance)
            mutable.value = AppearanceUiState(store.appearance.value, saveFailed = !success)
        }
    }
}

/** Card border of 1076:3828 (Streak/History Information: rgba(255, 128, 106, 0.4)). */
private val AppearanceCardBorder = Color(0x66FF806A)

/** Apply the selected palette immediately and stay on the selection screen. */
@Composable
internal fun AppearanceScreen(viewModel: AppearanceViewModel, onBack: () -> Unit, onPlus: () -> Unit = {}) {
    val state by viewModel.state.collectAsState()
    BackHandler(state.saving) { /* Wait for the single durable write before leaving. */ }
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.appearance_title), onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                for (appearance in Appearance.entries) {
                    AppearanceCard(stringResource(appearanceName(appearance)), stringResource(appearanceLine(appearance)),
                        appearance, appearance == state.saved, !state.saving, backdrop) { viewModel.pick(appearance) }
                }
                if (state.saveFailed) {
                    Text(stringResource(R.string.appearance_save_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MoriColorPrimitives.error, style = MoriTypography.secondary)
                }
                // Mori+: the person's own palette, background and font (owner 2026-11-16).
                if (com.mori.memorymap.feature.plus.rememberPlusOn()) MoriLookSection(onPlus)
            }
        }
    }
}

internal fun appearanceName(appearance: Appearance): Int = when (appearance) {
    Appearance.System -> R.string.appearance_system
    Appearance.Light -> R.string.settings_appearance_light
    Appearance.Dark -> R.string.settings_appearance_dark
}

/** Figma's Theo thiết bị line ("Bản mẫu ghi nhớ lựa chọn…") describes the prototype; these describe this build. */
internal fun appearanceLine(appearance: Appearance): Int = when (appearance) {
    Appearance.System -> R.string.appearance_system_line
    Appearance.Light -> R.string.appearance_light_line
    Appearance.Dark -> R.string.appearance_dark_line
}

/** One card, read as one radio button; the picked one is announced as selected and has the warm border. */
@Composable
private fun AppearanceCard(
    title: String,
    line: String,
    appearance: Appearance,
    picked: Boolean,
    enabled: Boolean,
    backdrop: CoreBackdropHandle,
    onPick: () -> Unit,
) {
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
                Text(line, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            }
            AppearancePreview(appearance)
        }
    }
    val shape = RoundedCornerShape(MoriShapes.radius16)
    val border = if (picked) MoriColorPrimitives.warm else AppearanceCardBorder
    MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius16, unavailable = {
        Box(Modifier.matchParentSize().background(SettingsRowFallback, shape))
        content()
    }, Modifier.fillMaxWidth().clip(shape).border(if (picked) 2.dp else 1.dp, border, shape)
        .selectable(selected = picked, enabled = enabled, role = Role.RadioButton, onClick = onPick), content = content)
}

/** Miniature header, photo tile, and navigation using the two theme palettes. */
@Composable
private fun AppearancePreview(appearance: Appearance) {
    Canvas(Modifier.size(72.dp, 50.dp).clip(RoundedCornerShape(10.dp))
        .border(1.dp, MoriColorPrimitives.globalSecondaryText.copy(alpha = .22f), RoundedCornerShape(10.dp))) {
        fun drawMode(dark: Boolean, start: Float, end: Float) {
            clipRect( left = size.width * start, right = size.width * end) {
                val surface = if (dark) Color(0xFF282A38) else Color.White
                val base = if (dark) Color(0xFF171927) else Color(0xFFEDF0FD)
                val ink = if (dark) Color(0xFFC6CCFD) else Color(0xFF344DC0)
                drawRect(base)
                drawRoundRect(surface, Offset(size.width * .08f, size.height * .12f),
                    Size(size.width * .84f, size.height * .19f), CornerRadius(4.dp.toPx()))
                drawRoundRect(ink, Offset(size.width * .17f, size.height * .19f),
                    Size(size.width * .28f, size.height * .045f), CornerRadius(1.dp.toPx()))
                drawRoundRect(ink.copy(alpha = .6f), Offset(size.width * .26f, size.height * .39f),
                    Size(size.width * .48f, size.height * .28f), CornerRadius(4.dp.toPx()))
                drawRoundRect(surface, Offset(size.width * .10f, size.height * .76f),
                    Size(size.width * .80f, size.height * .14f), CornerRadius(5.dp.toPx()))
                for (fraction in listOf(.27f, .50f, .73f)) {
                    drawCircle(ink, 1.7.dp.toPx(), Offset(size.width * fraction, size.height * .83f))
                }
            }
        }
        when (appearance) {
            Appearance.System -> { drawMode(false, 0f, .5f); drawMode(true, .5f, 1f) }
            Appearance.Light -> drawMode(false, 0f, 1f)
            Appearance.Dark -> drawMode(true, 0f, 1f)
        }
    }
}

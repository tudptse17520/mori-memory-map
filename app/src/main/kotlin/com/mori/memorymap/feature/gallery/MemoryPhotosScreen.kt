package com.mori.memorymap.feature.gallery

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsTopNavigation

/** Figma 21:151, local photos. Shared full media and video are visibly unavailable rather than invented. */
@Composable
internal fun MemoryGalleryScreen(vm: MemoryPhotosViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val s by vm.state.collectAsState()
    LifecycleResumeEffect(vm) { vm.recheck(); onPauseOrDispose { } }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            SettingsTopNavigation(pluralStringResource(R.plurals.photos_count, s.photos.size, s.photos.size), onBack)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup()
                .padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((index, label) in listOf(R.string.photos_all, R.string.photos_mine, R.string.photos_friends, R.string.photos_video).withIndex()) {
                    FilterPill(stringResource(label), filter == index) { filter = index }
                }
            }
            when {
                s.loading -> Text(stringResource(R.string.safety_loading), Modifier.padding(20.dp), color = MoriColorPrimitives.globalSecondaryText)
                !s.available || s.memory == null -> Text(stringResource(R.string.photos_not_found), Modifier.padding(20.dp), color = MoriColorPrimitives.globalSecondaryText)
                filter == 2 || filter == 3 -> Text(stringResource(if (filter == 2) R.string.photos_shared_unavailable else R.string.photos_video_unavailable),
                    Modifier.padding(20.dp), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
                else -> LazyVerticalStaggeredGrid(StaggeredGridCells.Adaptive(156.dp), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalItemSpacing = 8.dp) {
                    itemsIndexed(s.photos, key = { _, photo -> photo.name }) { index, photo ->
                        val image = rememberThumbnail(photo.file, 540)
                        val label = stringResource(R.string.photos_open, index + 1, s.photos.size)
                        Box(Modifier.fillMaxWidth().aspectRatio(if (index % 2 == 0) .75f else 1.1f)
                            .clip(RoundedCornerShape(20.dp)).background(MoriColorPrimitives.softWarm)
                            .clickable(role = Role.Button, onClickLabel = label) { onOpen(photo.name) }.semantics { contentDescription = label }) {
                            if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Text(stringResource(R.string.detail_photo_missing), Modifier.align(Alignment.Center).padding(8.dp),
                                color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                        }
                    }
                }
            }
        }
    }
}

/** A filter of the gallery: a pill, warm when chosen; colours move with the stiff spring. One radio button each. */
@Composable
private fun FilterPill(label: String, chosen: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(if (chosen) MoriColorPrimitives.warmFill else MoriColorPrimitives.surface.copy(alpha = 0.72f),
        MoriMotion.stiff(), label = "pillFill")
    val ink by animateColorAsState(if (chosen) MoriColorPrimitives.white else MoriColorPrimitives.globalText,
        MoriMotion.stiff(), label = "pillInk")
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(percent = 50)
    Box(Modifier.heightIn(min = 48.dp).moriPress(interaction), contentAlignment = Alignment.Center) {
        Text(label, Modifier.clip(shape).background(fill, shape)
            .border(1.dp, if (chosen) Color.Transparent else MoriColorPrimitives.hairline, shape)
            .selectable(chosen, interaction, null, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp), color = ink, style = MoriTypography.button)
    }
}

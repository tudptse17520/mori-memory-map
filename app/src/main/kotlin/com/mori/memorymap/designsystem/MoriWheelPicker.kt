package com.mori.memorymap.designsystem

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Which item of a wheel sits on its centre line, from the list's scroll position. Pure. */
fun wheelCentre(firstVisible: Int, firstOffsetPx: Int, itemPx: Int, count: Int): Int {
    if (count <= 0 || itemPx <= 0) return 0
    return (firstVisible + if (firstOffsetPx * 2 >= itemPx) 1 else 0).coerceIn(0, count - 1)
}

/**
 * A scroll wheel (owner 2026-11-16: the birthday is picked by turning wheels, not by tapping + and −). The chosen item
 * rests on the centre band; the others shrink, fade and tilt away. It snaps to an item, ticks once per item passed and
 * reports [onSelected] when it settles. Moved only in the layer: scrolling never recomposes the items. For TalkBack it
 * is one control named [label] whose value is the chosen item, with "next" and "previous" actions.
 */
@Composable
fun MoriWheelPicker(
    items: List<String>,
    selected: Int,
    onSelected: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 44.dp,
    visible: Int = 5,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selected.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val itemPx = with(LocalDensity.current) { itemHeight.roundToPx() }
    val report by rememberUpdatedState(onSelected)
    val count by rememberUpdatedState(items.size)
    // The value changed from outside (a shorter month cut the day): the wheel follows without a fling.
    LaunchedEffect(selected, items.size) {
        val target = selected.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        if (wheelCentre(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset, itemPx, items.size) != target &&
            !state.isScrollInProgress) state.scrollToItem(target)
    }
    // One tick per item passed; the choice is reported when the wheel comes to rest.
    LaunchedEffect(state, itemPx) {
        snapshotFlow { wheelCentre(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset, itemPx, count) }
            .distinctUntilChanged().collect { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
    LaunchedEffect(state, itemPx) {
        snapshotFlow { state.isScrollInProgress }.distinctUntilChanged().filter { !it }.collect {
            report(wheelCentre(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset, itemPx, count))
        }
    }
    val pad = itemHeight * ((visible - 1) / 2)
    val chosen = items.getOrNull(selected).orEmpty()
    Box(modifier.height(itemHeight * visible).clearAndSetSemantics {
        contentDescription = label
        stateDescription = chosen
        customActions = listOf(
            CustomAccessibilityAction("+1") { if (selected < items.size - 1) scope.launch { state.animateScrollToItem(selected + 1); report(selected + 1) }; true },
            CustomAccessibilityAction("-1") { if (selected > 0) scope.launch { state.animateScrollToItem(selected - 1); report(selected - 1) }; true },
        )
    }, contentAlignment = Alignment.Center) {
        // The centre band the chosen item rests on.
        Box(Modifier.fillMaxWidth().height(itemHeight).background(MoriColorPrimitives.softWarm, RoundedCornerShape(12.dp)))
        LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(vertical = pad),
            flingBehavior = rememberSnapFlingBehavior(state)) {
            itemsIndexed(items) { index, text ->
                Text(text, Modifier.fillMaxWidth().height(itemHeight).graphicsLayer {
                    // Distance from the centre line in items, read in the layer: no recomposition while turning.
                    val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                    val centre = (state.layoutInfo.viewportStartOffset + state.layoutInfo.viewportEndOffset) / 2f
                    val d = if (info == null) visible.toFloat() else (info.offset + info.size / 2f - centre) / itemPx
                    val t = (abs(d) / ((visible + 1) / 2f)).coerceIn(0f, 1f)
                    alpha = 1f - 0.75f * t
                    scaleX = 1f - 0.18f * t
                    scaleY = scaleX
                    rotationX = (-d * 18f).coerceIn(-60f, 60f)
                }.wrapContentHeight(Alignment.CenterVertically), color = MoriColorPrimitives.globalText, style = MoriTypography.title,
                    textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

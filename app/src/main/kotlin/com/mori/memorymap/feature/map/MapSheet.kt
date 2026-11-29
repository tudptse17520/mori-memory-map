package com.mori.memorymap.feature.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.designsystem.themed

/** Sheet fill (Mori Glass / Elevated paint #FFFAF6 at 84 %): the sheet's own backdrop for the glass inside it. */
private val SheetFill get() = themed(Color(0xD6F9FAFF), Color(0xD61A2030), Color(0xD6FFFCF5), Color(0xD6221B10))

/** Drag handle 42:1452 / 18:322: color/border #E9E4EC, 40 × 4, radius 999. */
private val DragHandle get() = themed(Color(0xFFE9E4EC), Color(0xFF4D4650))

/**
 * The bottom sheet shared by the Memory Map's Filter sheet 42:1451 and Cluster sheet 18:321: full width, radius 32,
 * Mori Glass / Elevated over the map, padding 20, centred column ([gap] between items) starting with the drag handle
 * and the H2 [title]. [content] gets the sheet's own backdrop for glass inside it. It scrolls when it is taller than
 * [maxHeight] (large font sizes); a tap above the sheet ([closeLabel], one accessible action) or Back closes it.
 */
@Composable
internal fun MapSheet(
    title: String,
    closeLabel: String,
    backdrop: CoreBackdropHandle,
    bottomClearance: Dp,
    gap: Dp,
    onClose: () -> Unit,
    maxHeight: Dp = 604.dp,
    content: @Composable ColumnScope.(CoreBackdropHandle) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null,
            onClick = onClose).semantics { contentDescription = closeLabel })
        val panel: @Composable BoxScope.() -> Unit = {
            val inner = rememberCoreBackdrop()
            // The source is laid out larger than the sheet (sampling margin for glass at its edges); the clip keeps
            // that margin from being drawn outside the sheet.
            Box(Modifier.matchParentSize().clip(RoundedCornerShape(MoriShapes.radius32))) {
                Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(inner, 0).background(SheetFill))
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(40.dp).height(4.dp).background(DragHandle, RoundedCornerShape(999.dp)))
                Text(title, Modifier.fillMaxWidth().semantics { heading() }, color = MoriColorPrimitives.globalText,
                    style = MoriTypography.h2, textAlign = TextAlign.Center)
                content(inner)
            }
        }
        // UI21 (owner: the cluster sheet stuttered while swiping): the sheet's fill is 84 % opaque, so its refraction of
        // the map hardly shows, yet it was recomputed on every frame the cards moved. The static glass paint looks
        // the same here and costs nothing per frame.
        com.mori.memorymap.designsystem.MoriStaticGlass(MoriShapes.radius32,
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = bottomClearance)
                .heightIn(max = maxHeight).clickable(remember { MutableInteractionSource() }, indication = null) {}
                .semantics { paneTitle = title }, content = panel)
    }
}

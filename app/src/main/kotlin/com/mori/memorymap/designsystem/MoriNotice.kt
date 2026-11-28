package com.mori.memorymap.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How long a notice stays (announced once through a polite live region). */
internal const val MORI_NOTICE_MILLIS = 4_000L

/**
 * Honest short notice (e.g. a destination that is not built yet). Technical surface, no Figma toast: opaque dark glass
 * token, white Secondary text, radius 16, above the navigation bar plus [lift] (screens with bottom chrome). It never
 * takes input, so the screen below stays usable while it shows.
 */
@Composable
internal fun MoriNotice(text: String, modifier: Modifier = Modifier, lift: Dp = 0.dp) {
    Box(modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = lift)
        .padding(horizontal = 20.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(text, Modifier.background(MoriColorPrimitives.darkGlass, RoundedCornerShape(MoriShapes.radius16))
            .padding(horizontal = 16.dp, vertical = 12.dp), color = MoriColorPrimitives.white,
            style = MoriTypography.secondary)
    }
}

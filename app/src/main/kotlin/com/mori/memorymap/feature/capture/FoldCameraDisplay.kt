package com.mori.memorymap.feature.capture

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.SheetGlyph

internal data class FoldCameraDisplay(val compact: Boolean = false, val showCoverHelp: Boolean = false,
    val foldable: Boolean = false)

/** A small, near-square physical panel plus a real hinge separates clamshell covers from regular phones and tablets. */
internal fun isCompactFoldCover(hasHinge: Boolean, widthDp: Float, heightDp: Float): Boolean {
    val narrow = minOf(widthDp, heightDp)
    val long = maxOf(widthDp, heightDp)
    return hasHinge && narrow in 180f..460f && long <= 520f && long / narrow <= 1.35f
}

@Composable
internal fun foldCameraDisplay(): FoldCameraDisplay {
    val context = LocalContext.current
    val hasHinge = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE) }
    if (!hasHinge) return FoldCameraDisplay()
    val configuration = LocalConfiguration.current
    val mode = LocalView.current.display?.mode
    val density = configuration.densityDpi / 160f
    val compact = if (mode != null && density > 0f) {
        isCompactFoldCover(true, mode.physicalWidth / density, mode.physicalHeight / density)
    } else false
    val flip = Build.MANUFACTURER.equals("samsung", ignoreCase = true) && Build.MODEL.startsWith("SM-F7", ignoreCase = true)
    return FoldCameraDisplay(compact, showCoverHelp = flip && !compact, foldable = true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FoldCoverHelpSheet(close: () -> Unit) {
    MoriBottomSheet(onDismissRequest = close, containerColor = MoriColorPrimitives.surface,
        contentColor = MoriColorPrimitives.globalText) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.camera_cover_title), Modifier.semantics { heading() },
                style = MoriTypography.title, color = MoriColorPrimitives.globalText)
            Text(stringResource(R.string.camera_cover_setup), style = MoriTypography.body, color = MoriColorPrimitives.globalText)
            Text(stringResource(R.string.camera_cover_open), style = MoriTypography.secondary,
                color = MoriColorPrimitives.globalSecondaryText)
            MoriSheetButton(stringResource(R.string.camera_tools_done), close, Modifier.fillMaxWidth(), prominent = true,
                glyph = SheetGlyph.Check)
        }
    }
}

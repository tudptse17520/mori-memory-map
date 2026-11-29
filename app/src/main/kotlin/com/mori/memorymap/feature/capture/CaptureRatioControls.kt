package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.onboarding.guideAnchor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography

/** Camera / Aspect Ratio Trigger 384:438: the current ratio on the dark camera glass, top right of the preview. */
@Composable
internal fun RatioButton(ratio: PhotoRatio, onClick: () -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.capture_ratio)
    Box(modifier.size(PreviewButton).guideAnchor(R.string.guide_camera_ratio).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label; stateDescription = ratio.label }, contentAlignment = Alignment.Center) {
        CameraSurfaceBox(CameraSurface.Dark, CircleShape, Modifier.size(PreviewButton)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RatioGlyph(ratio, MoriColorPrimitives.white, Modifier.size(14.dp))
                Text(ratio.label, Modifier.clearAndSetSemantics { }, color = MoriColorPrimitives.white, style = MoriTypography.caption)
            }
        }
    }
}

/**
 * Camera / Aspect Ratio Selection Panel 384:512: every ratio as its own shape and label in one dark glass capsule; the
 * chosen one is gold. Opens from the trigger (fade + scale from the top), scrolls sideways on a narrow card.
 */
@Composable
internal fun RatioPanel(open: Boolean, chosen: PhotoRatio, onPick: (PhotoRatio) -> Unit, modifier: Modifier) {
    AnimatedVisibility(open, modifier, enter = fadeIn(MoriMotion.smartAnimate()) +
        scaleIn(MoriMotion.soft(), initialScale = 0.9f, transformOrigin = TransformOrigin(0.5f, 0f)),
        exit = fadeOut(MoriMotion.smartAnimate()) + scaleOut(targetScale = 0.9f, transformOrigin = TransformOrigin(0.5f, 0f))) {
        CameraSurfaceBox(CameraSurface.Dark, RoundedCornerShape(24.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (ratio in PhotoRatio.entries) {
                    val picked = ratio == chosen
                    val ink by animateColorAsState(if (picked) MoriColorPrimitives.gold else MoriColorPrimitives.white,
                        MoriMotion.stiff(), label = "ratioInk")
                    Column(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .selectable(picked, role = Role.RadioButton) { onPick(ratio) }.padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        RatioGlyph(ratio, ink, Modifier.size(18.dp))
                        Text(ratio.label, color = ink, style = MoriTypography.caption)
                    }
                }
            }
        }
    }
}

/** Camera / Ratio Glyph 403:1039–1051: the ratio's own outline, centred in the box. */
@Composable
private fun RatioGlyph(ratio: PhotoRatio, colour: Color, modifier: Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        val (w, h) = ratioCardSize(size.width, size.height, ratio)
        val stroke = 1.6.dp.toPx()
        drawRoundRect(colour, Offset((size.width - w) / 2 + stroke / 2, (size.height - h) / 2 + stroke / 2),
            Size(w - stroke, h - stroke), CornerRadius(2.dp.toPx()), style = Stroke(stroke))
    }
}

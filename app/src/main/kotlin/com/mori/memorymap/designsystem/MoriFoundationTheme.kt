package com.mori.memorymap.designsystem

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode

// Neutral bootstrap only. Approved Figma tokens are integrated in a later step.
private val FoundationColors = lightColorScheme(
    background = Color(0xFFF8F8F8),
    onBackground = Color(0xFF242424),
    surface = Color(0xFFF8F8F8),
    onSurface = Color(0xFF242424),
    onSurfaceVariant = Color(0xFF555555),
)

// UI20 4a: the same neutral roles for the dark palette (Material components that inherit them stay readable).
private val FoundationDarkColors = darkColorScheme(
    background = Color(0xFF17120F),
    onBackground = Color(0xFFF4EFF2),
    surface = Color(0xFF2B2422),
    onSurface = Color(0xFFF4EFF2),
    onSurfaceVariant = Color(0xFFB8AFBB),
)

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun MoriFoundationTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (MoriPalette.dark) FoundationDarkColors else FoundationColors) {
        // The owner wants clear glass without the default grey press/hover layer. Custom control motion,
        // selection colours, focus rings and interaction events remain owned by each control.
        ProvideMoriAnimatorScale {
            CompositionLocalProvider(LocalIndication provides MoriClearIndication, LocalRippleConfiguration provides null,
                content = content)
        }
    }
}

private object MoriClearIndication : IndicationNodeFactory {
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = System.identityHashCode(this)
    override fun create(interactionSource: InteractionSource): DelegatableNode = ClearIndicationNode()
    private class ClearIndicationNode : Modifier.Node(), DrawModifierNode {
        override fun ContentDrawScope.draw() = drawContent()
    }
}

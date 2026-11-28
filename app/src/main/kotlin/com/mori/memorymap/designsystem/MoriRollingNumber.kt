package com.mori.memorymap.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle

/**
 * A number whose digits roll like an odometer when it changes (owner request 2026-11-12: capsules that count must feel
 * alive). On first show it rolls up from 0 once. Each digit slides from the side it moves to; only digits that change
 * move. Decorative: the caller describes the value for screen readers.
 */
@Composable
fun MoriRollingNumber(value: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier, rollIn: Boolean = true) {
    val moving = animatorScale() != 0f
    var shown by remember { mutableIntStateOf(if (rollIn && moving) 0 else value) }
    var rising by remember { mutableIntStateOf(1) }
    LaunchedEffect(value) {
        rising = if (value >= shown) 1 else -1
        shown = value
    }
    val digits = shown.toString()
    Row(modifier.clipToBounds().clearAndSetSemantics { }) {
        digits.forEachIndexed { index, digit ->
            // Keyed from the right so units stay units when the number gains a digit.
            val place = digits.length - index
            key(place) { AnimatedContent(digit, transitionSpec = {
                (slideInVertically(spring(dampingRatio = 0.72f, stiffness = 380f + place * 40f)) { it * rising } +
                    fadeIn(MoriMotion.smartAnimate())) togetherWith
                    (slideOutVertically(spring(dampingRatio = 0.72f, stiffness = 380f + place * 40f)) { -it * rising } +
                        fadeOut(MoriMotion.smartAnimate()))
            }, label = "digit$place") { d ->
                Text(d.toString(), color = color, style = style)
            } }
        }
    }
}

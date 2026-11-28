package com.mori.memorymap.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether the screen around is the tab being shown (owner decision 2026-11-12: the main tabs are kept alive, so a tab
 * stays composed while hidden behind another). One holder per tab, provided once and never replaced: a provided value
 * that changes makes Compose rebuild everything below it, which is exactly what keeping tabs alive avoids. Only the
 * places that read [shown] update when the tab is shown or hidden.
 */
@Stable
class TabShown(shown: Boolean = true) {
    var shown by mutableStateOf(shown)
}

private val AlwaysShown = TabShown()

val LocalTabShown = staticCompositionLocalOf { AlwaysShown }

/**
 * True while the user is looking at this screen. Effects that mean "the user sees this" (marking memories seen, moving
 * the bottom bar's indicator, sharing a photo's bounds with the next page) run only while it is true. Outside the kept
 * tabs it is always true.
 */
@Composable
fun tabShown(): Boolean = LocalTabShown.current.shown

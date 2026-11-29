package com.mori.memorymap.designsystem

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

/**
 * Owner request 2026-11-04 (UI/UX, Compose SharedTransitionLayout): a memory's photo moves and grows from its card
 * (Timeline, Search, Saved…) into the Detail hero and back, instead of the page simply sliding. The host provides the
 * two scopes around its route AnimatedContent; outside it (tests, previews, dialogs) nothing changes.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }

/** The route's AnimatedVisibilityScope (the AnimatedContent entry being shown or leaving). */
val LocalRouteScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The soft spring for the photo's bounds; with animator scale 0 the move is instant. */
@OptIn(ExperimentalSharedTransitionApi::class)
private val PhotoBounds = BoundsTransform { _: Rect, _: Rect -> spring(dampingRatio = 0.9f, stiffness = 380f,
    visibilityThreshold = Rect(0f, 0f, 1f, 1f)) }

/** Shares this photo's bounds between screens under [memoryId]; place it before the clip so the shape moves too. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.moriSharedPhoto(memoryId: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val route = LocalRouteScope.current ?: return this
    // A tab kept alive behind another (KeptTabs) must not lend its photo to the page opening in front.
    if (!tabShown()) return this
    return with(shared) {
        this@moriSharedPhoto.sharedElement(rememberSharedContentState("memory-photo-$memoryId"), route,
            boundsTransform = PhotoBounds)
    }
}

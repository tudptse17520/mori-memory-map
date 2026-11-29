package com.mori.memorymap.feature.onboarding

import com.mori.memorymap.designsystem.LogoPose
import com.mori.memorymap.designsystem.PiecePose
import kotlin.math.PI
import kotlin.math.sin

private fun ease(p: Float): Float = p * p * (3f - 2f * p)

/** The short launch sequence. The two arches hop apart and click back around the heart. */
internal fun launchLogoPose(t: Float): LogoPose {
    val depart = ease(filmWindow(t, 40f, 310f))
    val arrive = ease(filmWindow(t, 400f, 1_005f))
    val distance = depart * (1f - arrive)
    val lift = if (t < 1_015f) sin(PI.toFloat() * filmWindow(t, 260f, 1_015f)) else 0f
    return LogoPose(
        tile = PiecePose(scale = .72f + .28f * arrive, alpha = .18f * (1f - depart) + arrive),
        left = PiecePose(-.61f * distance, -.39f * lift, -37f * distance, .78f + .22f * arrive, ease(filmWindow(t, 0f, 160f))),
        right = PiecePose(.57f * distance, .21f * distance - .31f * lift, 43f * distance, .78f + .22f * arrive, ease(filmWindow(t, 60f, 230f))),
        heart = PiecePose(dy = .31f * distance - .44f * lift, scale = .58f + .42f * arrive,
            alpha = ease(filmWindow(t, 120f, 365f))),
        lines = filmWindow(t, 805f, 1_140f),
        art = ease(filmWindow(t, 830f, 1_110f)),
    )
}

/** The film opens on the assembled mark, then the arches split and lean toward the shutter beat. */
internal fun filmCharacterPose(t: Float): LogoPose {
    val appear = ease(filmWindow(t, 0f, 280f))
    val split = ease(filmWindow(t, 380f, 1_015f))
    val exit = 1f - ease(filmWindow(t, 1_420f, 1_780f))
    val recoil = sin(PI.toFloat() * filmWindow(t, 1_275f, 1_650f))
    val jump = sin(PI.toFloat() * filmWindow(t, 460f, 1_190f))
    return LogoPose(
        tile = PiecePose(scale = .85f + .15f * appear - .21f * split, alpha = appear * (1f - split) * exit),
        left = PiecePose(-.70f * split, -.49f * jump - .07f * recoil, -31f * split - 14f * recoil,
            .91f - .19f * split + .06f * recoil, appear * exit),
        right = PiecePose(.67f * split, -.28f * jump + .13f * split, 32f * split + 10f * recoil,
            .91f - .15f * split, appear * exit),
        heart = PiecePose(dy = -.27f * split - .29f * jump, scale = .9f + .21f * recoil, alpha = appear * exit),
        lines = filmWindow(t, 1_170f, 1_770f),
        art = 0f,
    )
}

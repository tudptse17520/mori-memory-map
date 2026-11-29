package com.mori.memorymap.feature.onboarding

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The splash entrance (UI17 H, made Mori's own at the owner's request 2026-11-11). The story in 1.2 s: scattered
 * memories (small warm lights, like photos on a map) twinkle in around an empty centre; the logo drops onto the map like
 * a pin, tilting flat as it lands; ripples spread from where it landed while the memories gather into it; "Mori"
 * rises letter by letter; the tagline follows with one pass of light. A warm aurora breathes behind everything.
 *
 * Every timed movement ends by [endMillis], within the splash timer ([OnboardingController.SPLASH_MILLIS]), so startup is
 * never longer; only the aurora keeps breathing until the splash leaves. With the system animation scale at 0 the
 * screen is drawn in its final state ([SplashFrame.Final]).
 */
internal object SplashIntro {
    const val AURORA_MILLIS = 700
    const val DOTS = 9
    const val DOT_STAGGER = 45
    const val DOT_IN_MILLIS = 340
    const val GATHER_AT = 620
    const val GATHER_MILLIS = 480
    const val LOGO_AT = 120
    const val LOGO_MILLIS = 560
    const val RIPPLES = 3
    // The ripples and the light pass wait for the logo to put itself together (2026-11-17, [LogoAssembly]).
    const val RIPPLE_AT = 1_000
    const val RIPPLE_STAGGER = 120
    const val RIPPLE_MILLIS = 520
    const val SWEEP_AT = 1_160
    const val SWEEP_MILLIS = 520
    const val NAME_AT = 360
    const val LETTER_STAGGER = 60
    const val LETTER_MILLIS = 420
    const val NAME_LETTERS = 4
    const val TAGLINE_AT = 1_100
    const val TAGLINE_MILLIS = 460
    const val SHIMMER_AT = 1_260
    const val SHIMMER_MILLIS = 420

    /** How far (dp) the logo drops from, and the letters and the tagline rise from. */
    const val LOGO_DROP_DP = 40f
    const val RISE_DP = 16f
    const val LOGO_START_SCALE = 0.72f
    const val LOGO_START_TILT = 28f

    /** When the last timed movement ends. */
    val endMillis: Int
        get() = maxOf(DOTS * DOT_STAGGER + DOT_IN_MILLIS, GATHER_AT + GATHER_MILLIS, LOGO_AT + LOGO_MILLIS,
            RIPPLE_AT + (RIPPLES - 1) * RIPPLE_STAGGER + RIPPLE_MILLIS, SWEEP_AT + SWEEP_MILLIS,
            NAME_AT + (NAME_LETTERS - 1) * LETTER_STAGGER + LETTER_MILLIS, TAGLINE_AT + TAGLINE_MILLIS, SHIMMER_AT + SHIMMER_MILLIS,
            com.mori.memorymap.designsystem.LogoAssembly.endMillis)
}

/** 0 before [at], 1 after [at] + [millis], linear between. Pure. */
internal fun stage(elapsed: Float, at: Int, millis: Int): Float = ((elapsed - at) / millis).coerceIn(0f, 1f)

internal fun easeOutCubic(t: Float): Float = 1f - (1f - t).pow(3)

/** Past 1 and back, like a spring that lands: ends exactly at 1. Pure. */
internal fun easeOutBack(t: Float, overshoot: Float = 1.7f): Float {
    val u = t - 1f
    return 1f + (overshoot + 1f) * u * u * u + overshoot * u * u
}

/** One memory light: its direction from the logo and how far it is, as a share of its starting distance. */
internal data class SplashDot(val angle: Float, val distance: Float, val alpha: Float, val scale: Float)

/** Everything the splash draws at one moment. Pure data from [splashFrame]. */
internal data class SplashFrame(
    val aurora: Float,
    val logoAlpha: Float,
    val logoScale: Float,
    val logoDrop: Float,
    val logoTilt: Float,
    val sweep: Float,
    val ripples: List<Float>,
    val dots: List<SplashDot>,
    val taglineAlpha: Float,
    val taglineRise: Float,
    val shimmer: Float,
) {
    companion object {
        val Final: SplashFrame = splashFrame(SplashIntro.endMillis.toFloat())
    }
}

/** The splash at [elapsed] ms. Pure, so the choreography is testable frame by frame. */
internal fun splashFrame(elapsed: Float): SplashFrame {
    val logo = stage(elapsed, SplashIntro.LOGO_AT, SplashIntro.LOGO_MILLIS)
    val gather = easeOutCubic(stage(elapsed, SplashIntro.GATHER_AT, SplashIntro.GATHER_MILLIS))
    val dots = (0 until SplashIntro.DOTS).map { i ->
        val appear = easeOutCubic(stage(elapsed, i * SplashIntro.DOT_STAGGER, SplashIntro.DOT_IN_MILLIS))
        // Spread evenly with a little irregularity, so they read as scattered memories, not a clock face.
        val angle = (i * 2f * PI.toFloat() / SplashIntro.DOTS) + sin(i * 2.3f) * 0.28f
        SplashDot(angle, 1f - gather * 0.82f, appear * (1f - gather), 0.6f + appear * 0.4f)
    }
    val ripples = (0 until SplashIntro.RIPPLES).map { i ->
        stage(elapsed, SplashIntro.RIPPLE_AT + i * SplashIntro.RIPPLE_STAGGER, SplashIntro.RIPPLE_MILLIS)
    }
    val tagline = easeOutCubic(stage(elapsed, SplashIntro.TAGLINE_AT, SplashIntro.TAGLINE_MILLIS))
    return SplashFrame(
        aurora = easeOutCubic(stage(elapsed, 0, SplashIntro.AURORA_MILLIS)),
        logoAlpha = (logo * 2.5f).coerceAtMost(1f),
        logoScale = SplashIntro.LOGO_START_SCALE + (1f - SplashIntro.LOGO_START_SCALE) * easeOutBack(logo),
        logoDrop = (1f - easeOutCubic(logo)) * SplashIntro.LOGO_DROP_DP,
        logoTilt = (1f - easeOutCubic(logo)) * SplashIntro.LOGO_START_TILT,
        sweep = stage(elapsed, SplashIntro.SWEEP_AT, SplashIntro.SWEEP_MILLIS),
        ripples = ripples,
        dots = dots,
        taglineAlpha = tagline,
        taglineRise = (1f - tagline) * SplashIntro.RISE_DP,
        shimmer = stage(elapsed, SplashIntro.SHIMMER_AT, SplashIntro.SHIMMER_MILLIS),
    )
}

/** Letter [index] of the name: (alpha, rise in dp). Each springs up a moment after the one before. Pure. */
internal fun letterPose(elapsed: Float, index: Int): Pair<Float, Float> {
    val t = stage(elapsed, SplashIntro.NAME_AT + index * SplashIntro.LETTER_STAGGER, SplashIntro.LETTER_MILLIS)
    return (t * 1.6f).coerceAtMost(1f) to (1f - easeOutBack(t)) * SplashIntro.RISE_DP
}

/** The aurora's slow drift at [seconds]: offsets of its three lights, as fractions of the screen. Pure. */
internal fun auroraDrift(seconds: Float): List<Pair<Float, Float>> = listOf(
    0.06f * sin(seconds * 0.7f) to 0.04f * cos(seconds * 0.5f),
    0.05f * cos(seconds * 0.6f + 1f) to 0.05f * sin(seconds * 0.45f + 2f),
    0.07f * sin(seconds * 0.5f + 3f) to 0.04f * cos(seconds * 0.65f + 1f),
)

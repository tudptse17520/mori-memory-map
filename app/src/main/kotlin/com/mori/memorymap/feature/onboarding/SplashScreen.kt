package com.mori.memorymap.feature.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriBrandLogo
import com.mori.memorymap.designsystem.drawLogoAssembly
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriPalette
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.skeletonAnimates
import com.mori.memorymap.designsystem.skeletonBandCentre
import com.mori.memorymap.designsystem.themed
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The glass sweep's highlight (UI17 H): white, soft enough to read as light on glass, not as a new shape. */
private val SplashSweep = Color.White.copy(alpha = 0.38f)

/** The brand gradient (sapphire; Mori+ gold, owner 2026-11-13), for the memories, the ripples and the aurora. */
private object SplashColours {
    val gold get() = MoriColorPrimitives.gold
    val coral get() = MoriColorPrimitives.orange
    val rose get() = MoriColorPrimitives.pink
    val auroraStrength get() = if (MoriPalette.dark) 0.22f else 0.30f
    val shimmer get() = themed(Color(0xCCFFFFFF), Color(0x99FFFFFF))
}

/** A.1 Splash 32:33 brand block: top at 270 of the 672 dp the 393×852 frame leaves around the 180 dp block. */
private const val SPLASH_BRAND_TOP_FRACTION = 270f / 672f

/** Where the memories start, from the logo's centre. */
private val DotRing = 118.dp
private val RippleFrom = 44.dp
private val RippleTo = 168.dp

/** The splash clock in ms, in a state object so only the draw and layer phases read it (no recomposition per frame). */
private class SplashClock(start: Float) {
    var millis by mutableFloatStateOf(start)
}

/**
 * A.1 Splash 32:33. Real system bars (no drawn status bar / home indicator). The Figma caption under the status bar
 * ("Những ngày bình thường. Ký ức phi thường.") is removed at the owner's request (2026-11-03, a change to the approved
 * frame). The brand block keeps its relative vertical position and stays clear of the status bar; at large font scales
 * the screen scrolls instead of clipping. The frame background is drawn by the host. [onShown] starts the splash timer.
 * The entrance is [SplashIntro]'s.
 */
@Composable
internal fun SplashScreen(onShown: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { onShown() }
    val animates = skeletonAnimates(animatorScale())
    val clock = remember { SplashClock(if (animates) 0f else SplashIntro.endMillis.toFloat()) }
    LaunchedEffect(animates) {
        if (!animates) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { now -> clock.millis = (now - start).toFloat() }
    }
    val frame = { if (animates) splashFrame(clock.millis) else SplashFrame.Final }
    val statusBars = WindowInsets.statusBars
    val navigationBars = WindowInsets.navigationBars
    BoxWithConstraints(modifier.fillMaxSize()) {
        Aurora(clock, animates, Modifier.matchParentSize())
        val viewport = constraints.maxHeight
        Layout(
            content = {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        MemoriesAndRipples(frame, Modifier.size(RippleTo * 2))
                        // The logo puts itself together from its pieces (owner request 2026-11-17), then the owner's
                        // M/heart artwork (the approved 80 × 80 slot, radius 24) fades in over them.
                        val plus = com.mori.memorymap.designsystem.MoriPalette.plus
                        androidx.compose.foundation.Canvas(Modifier.size(80.dp)) {
                            val pose = launchLogoPose(if (animates) clock.millis else 1_900f)
                            if (pose.art < 1f) drawLogoAssembly(pose, plus)
                        }
                        MoriBrandLogo(Modifier.size(80.dp)
                            .graphicsLayer {
                                alpha = launchLogoPose(if (animates) clock.millis else 1_900f).art
                            }
                            .graphicsLayer {
                                val f = frame()
                                scaleX = f.logoScale; scaleY = f.logoScale; alpha = f.logoAlpha
                                translationY = -f.logoDrop * density
                                rotationX = f.logoTilt
                                cameraDistance = 12f * density
                            }
                            .drawWithContent {
                                drawContent()
                                // A light glass sweep across the tile, once (none when animations are off).
                                val progress = frame().sweep
                                if (progress > 0f && progress < 1f) {
                                    val band = size.width * 0.45f
                                    val centre = skeletonBandCentre(progress, size.width, band)
                                    // Inside the tile's radius 24 only: the logo's holiday ring around it stays clear.
                                    drawRoundRect(Brush.linearGradient(listOf(Color.Transparent, SplashSweep, Color.Transparent),
                                        start = Offset(centre - band, 0f), end = Offset(centre + band, size.height)),
                                        cornerRadius = CornerRadius(24.dp.toPx()))
                                }
                            })
                    }
                    BrandName(clock, animates)
                    Text(stringResource(R.string.brand_tagline),
                        Modifier.graphicsLayer {
                            val f = frame()
                            translationY = f.taglineRise * density; alpha = f.taglineAlpha
                            compositingStrategy = CompositingStrategy.Offscreen
                        }.drawWithContent {
                            drawContent()
                            // One pass of light along the words, drawn only on the letters themselves.
                            val pass = frame().shimmer
                            if (pass > 0f && pass < 1f) {
                                val band = size.width * 0.3f
                                val centre = -band + (size.width + 2 * band) * pass
                                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, SplashColours.shimmer, Color.Transparent),
                                    startX = centre - band, endX = centre + band), blendMode = BlendMode.SrcAtop)
                            }
                        },
                        color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.body, textAlign = TextAlign.Center)
                }
            },
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val top = statusBars.getTop(this)
            val bottom = navigationBars.getBottom(this)
            val loose = Constraints(maxWidth = width)
            val brand = measurables[0].measure(loose)
            // The block now carries the ripple area around the logo; its top is placed so the logo stays where it was.
            val logoInset = (RippleTo - 40.dp).roundToPx()
            val brandTop = maxOf(top + 16.dp.roundToPx() - logoInset,
                ((viewport - brand.height + 2 * logoInset) * SPLASH_BRAND_TOP_FRACTION).roundToInt() - logoInset)
            val height = maxOf(viewport, brandTop + brand.height + bottom + 16.dp.roundToPx())
            layout(width, height) {
                brand.place(0, brandTop)
            }
        }
    }
}

/** "Mori", each letter springing up after the one before; read as one heading. */
@Composable
private fun BrandName(clock: SplashClock, animates: Boolean) {
    val name = stringResource(R.string.brand_name)
    Row(Modifier.clearAndSetSemantics { contentDescription = name; heading() }) {
        name.forEachIndexed { index, letter ->
            Text(letter.toString(), Modifier.graphicsLayer {
                val (alpha, rise) = if (animates) letterPose(clock.millis, index) else 1f to 0f
                this.alpha = alpha
                translationY = rise * density
            }, color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
        }
    }
}

/** The memories that gather into the logo, and the ripples where it lands. Drawn in the draw phase only. */
@Composable
private fun MemoriesAndRipples(frame: () -> SplashFrame, modifier: Modifier) {
    Canvas(modifier.semantics { }) {
        val f = frame()
        val centre = Offset(size.width / 2f, size.height / 2f)
        f.ripples.forEachIndexed { i, p ->
            if (p <= 0f || p >= 1f) return@forEachIndexed
            val radius = RippleFrom.toPx() + (RippleTo.toPx() - RippleFrom.toPx()) * easeOutCubic(p)
            drawCircle(Brush.sweepGradient(listOf(SplashColours.gold, SplashColours.coral, SplashColours.rose, SplashColours.gold), centre),
                radius, centre, alpha = 0.55f * (1f - p) * (1f - i * 0.18f), style = Stroke(width = (2.5f - i * 0.5f).dp.toPx()))
        }
        val colours = listOf(SplashColours.gold, SplashColours.coral, SplashColours.rose)
        f.dots.forEachIndexed { i, dot ->
            if (dot.alpha <= 0f) return@forEachIndexed
            val reach = DotRing.toPx() * (0.85f + (i % 3) * 0.12f) * dot.distance
            val at = Offset(centre.x + cos(dot.angle) * reach, centre.y + sin(dot.angle) * reach)
            val r = (4f + (i % 3) * 1.5f).dp.toPx() * dot.scale
            drawCircle(colours[i % 3].copy(alpha = 0.35f * dot.alpha), r * 2.6f, at)
            drawCircle(colours[i % 3].copy(alpha = dot.alpha), r, at)
            drawCircle(Color.White.copy(alpha = 0.8f * dot.alpha), r * 0.4f, at)
        }
    }
}

/** Three warm lights behind everything, fading in and drifting slowly while the splash is shown. */
@Composable
private fun Aurora(clock: SplashClock, animates: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val millis = clock.millis
        val strength = SplashColours.auroraStrength * (if (animates) splashFrame(millis).aurora else 1f)
        val drift = auroraDrift(if (animates) millis / 1000f else 0f)
        val lights = listOf(Triple(0.15f, 0.22f, SplashColours.gold), Triple(0.88f, 0.38f, SplashColours.rose),
            Triple(0.42f, 0.78f, SplashColours.coral))
        lights.forEachIndexed { i, (x, y, colour) ->
            val at = Offset(size.width * (x + drift[i].first), size.height * (y + drift[i].second))
            val radius = size.minDimension * 0.75f
            drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = strength), Color.Transparent), at, radius), radius, at)
        }
    }
}

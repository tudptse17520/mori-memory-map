package com.mori.memorymap.designsystem

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

// Shared app-module foundation; validation limits are recorded in docs/MORI_REPORT.md.

private fun corePlacement(coordinates: LayoutCoordinates): CorePlacement {
    val width = coordinates.size.width.toFloat()
    val height = coordinates.size.height.toFloat()
    return CorePlacement(
        coordinates.localToRoot(Offset.Zero),
        coordinates.localToRoot(Offset(width, 0f)),
        coordinates.localToRoot(Offset(0f, height)),
        Size(width, height),
    )
}

/**
 * Where a glass surface rests: its own size, placed around the root position of its centre. The material is drawn
 * inside the surface's own layers, so a press (scale), an entrance (rise, scale, tilt) or any layer transform above it
 * moves the material with the control; sampling the backdrop at the rest rectangle keeps the glass, its label and its
 * click alive through those motions. Audit 2026-11-18: with the transformed corners the decision said "unverified root
 * transform" during every entrance and press, so the control swapped to its flat fallback (no surface, taps disabled)
 * and back to glass at the end, a recomposition and a new shader on every frame of the motion.
 */
internal fun coreRestPlacement(size: Size, centreInRoot: Offset): CorePlacement {
    val origin = Offset(centreInRoot.x - size.width / 2f, centreInRoot.y - size.height / 2f)
    return CorePlacement(origin, Offset(origin.x + size.width, origin.y), Offset(origin.x, origin.y + size.height), size)
}

private fun coreSurfacePlacement(coordinates: LayoutCoordinates): CorePlacement {
    val size = Size(coordinates.size.width.toFloat(), coordinates.size.height.toFloat())
    return coreRestPlacement(size, coordinates.localToRoot(Offset(size.width / 2f, size.height / 2f)))
}

/** Composition-scoped owner of the single designated backdrop layer. Never contains glass/labels. */
@Stable
internal class CoreBackdropHandle(val layer: GraphicsLayer) {
    private val identity = identities.incrementAndGet()
    private companion object { val identities = AtomicLong() }
    private val tracker = CoreGenerationTracker()
    var placement by mutableStateOf<CorePlacement?>(null)
        private set
    private var recording by mutableStateOf<CoreRecording?>(null)
    /** True while a [coreBackdropSource] subtree is attached to this handle. */
    private var attached by mutableStateOf(false)

    /** Attached source that has not recorded yet (mount/restore): transient, not a lost source. */
    val pending: Boolean get() = attached && recording == null

    /** The source has recorded at least once (a frozen source keeps showing that recording to the glass). */
    val hasRecording: Boolean get() = recording != null

    val snapshot: CoreSourceSnapshot?
        get() {
            val currentPlacement = placement ?: return null
            val currentRecording = recording ?: return null
            return CoreSourceSnapshot(currentPlacement, currentRecording, identity)
        }

    fun attach() {
        attached = true
    }

    fun detach() {
        attached = false
        invalidate()
    }

    fun placed(value: CorePlacement) {
        placement = value
    }

    fun recorded(key: CoreRecordKey) {
        // Equal recordings are no-op state writes, so redraws do not churn readers.
        recording = tracker.record(key)
    }

    /** Source loss withholds material; it never keeps the last frame as successful output. */
    fun invalidate() {
        tracker.invalidate()
        recording = null
        placement = null
    }
}

@Composable
internal fun rememberCoreBackdrop(): CoreBackdropHandle {
    val layer = rememberGraphicsLayer()
    val handle = remember(layer) { CoreBackdropHandle(layer) }
    DisposableEffect(handle) { onDispose { handle.invalidate() } }
    return handle
}

/**
 * Records only this explicitly designated subtree. Its own graphics layer isolates source
 * draw passes from sibling glass invalidation. Content is re-recorded on every source draw
 * pass; region layers reference this layer, so changed pixels are never frozen.
 */
/**
 * [frozen]: while it says true (read when drawing), the source is drawn straight to the screen and not recorded again,
 * so the glass keeps sampling its last recording instead of running its refraction on every frame (audit B5,
 * 2026-11-18, owner's choice: on a moving map the glass rests; at rest it refracts as before).
 */
internal fun Modifier.coreBackdropSource(handle: CoreBackdropHandle, revision: Int, frozen: () -> Boolean = { false }): Modifier = composed {
    // The handle can outlive its source subtree. Detaching that subtree must withhold its last frame.
    DisposableEffect(handle) {
        handle.attach()
        onDispose { handle.detach() }
    }
    Modifier
    .onGloballyPositioned { handle.placed(corePlacement(it)) }
    .graphicsLayer {}
    .drawWithContent {
        if (frozen() && handle.hasRecording) {
            drawContent()
            return@drawWithContent
        }
        handle.layer.record { this@drawWithContent.drawContent() }
        handle.recorded(CoreRecordKey(revision, handle.layer.size, density))
        drawLayer(handle.layer)
    }
}

/** API33-only optical stage: frost, then shape-dependent edge refraction and rim light. */
private object CoreRuntimeShaderBackend {
    // Experimental shader. Single content sample per pixel: dispersion 0, no channel split.
    private const val AGSL = """
        uniform shader content;
        uniform float2 surfaceOrigin;
        uniform float2 surfaceSize;
        uniform float cornerRadius;
        uniform float displacement;
        uniform float falloff;
        uniform float2 lightDirection;
        uniform float lightIntensity;
        uniform float rimBandStart;
        uniform float rimBandEnd;
        uniform float rimFacing;
        uniform float rimOpposite;
        uniform float directionBlur;
        uniform float shaderCoverage;

        float roundedBox(float2 p, float2 halfSize, float radius) {
            float2 q = abs(p) - halfSize + radius;
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
        }

        // Rounded-box mask blurred by a Gaussian (exact erf integral across x, 8 Gaussian-weighted rows in y).
        float2 erf2(float2 x) {
            float2 s = sign(x);
            float2 a = abs(x);
            float2 t = 1.0 + (0.278393 + (0.230389 + 0.078108 * (a * a)) * a) * a;
            t *= t;
            return s - s / (t * t);
        }

        float blurredRow(float x, float y, float sigma, float corner, float2 halfSize) {
            float delta = min(halfSize.y - corner - abs(y), 0.0);
            float curved = halfSize.x - corner + sqrt(max(0.0, corner * corner - delta * delta));
            float2 integral = 0.5 + 0.5 * erf2((x + float2(-curved, curved)) * (0.70710678 / sigma));
            return integral.y - integral.x;
        }

        float blurredBox(float2 p, float2 halfSize, float corner, float sigma) {
            float low = p.y - halfSize.y;
            float high = p.y + halfSize.y;
            float start = clamp(-3.0 * sigma, low, high);
            float end = clamp(3.0 * sigma, low, high);
            float stepY = (end - start) / 8.0;
            float y = start + stepY * 0.5;
            float value = 0.0;
            for (int i = 0; i < 8; i++) {
                value += blurredRow(p.x, p.y - y, sigma, corner, halfSize) * exp(-(y * y) / (2.0 * sigma * sigma)) * stepY;
                y += stepY;
            }
            return value;
        }

        half4 main(float2 coord) {
            float2 halfSize = surfaceSize * 0.5;
            float2 p = coord - surfaceOrigin - halfSize;
            float d = roundedBox(p, halfSize, cornerRadius);
            float coverage = clamp(0.5 - d, 0.0, 1.0);
            if (coverage <= 0.0) {
                return half4(0.0);
            }
            float2 dx = float2(0.5, 0.0);
            float2 dy = float2(0.0, 0.5);
            float2 gradient = float2(
                roundedBox(p + dx, halfSize, cornerRadius) - roundedBox(p - dx, halfSize, cornerRadius),
                roundedBox(p + dy, halfSize, cornerRadius) - roundedBox(p - dy, halfSize, cornerRadius));
            float gradientLength = length(gradient);
            float2 normal = gradientLength > 0.0001 ? gradient / gradientLength : float2(0.0);
            // Refraction direction: the SDF normal, except at tight corners (radius < falloff), where it follows
            // the blurred mask's gradient. Edge light keeps the SDF normal (report 1R/1Z).
            float2 refractDir = normal;
            if (directionBlur > 0.0) {
                float2 blurred = -float2(
                    blurredBox(p + dx, halfSize, cornerRadius, directionBlur) -
                        blurredBox(p - dx, halfSize, cornerRadius, directionBlur),
                    blurredBox(p + dy, halfSize, cornerRadius, directionBlur) -
                        blurredBox(p - dy, halfSize, cornerRadius, directionBlur));
                float blurredLength = length(blurred);
                refractDir = blurredLength > 0.0000001 ? blurred / blurredLength : normal;
            }
            float edge = clamp(1.0 + d / falloff, 0.0, 1.0);
            float bend = edge * edge;
            half4 color = content.eval(coord - refractDir * (displacement * bend));
            float facing = dot(normal, lightDirection);
            float lobe = rimFacing * smoothstep(0.25, 1.0, facing) +
                rimOpposite * smoothstep(0.25, 1.0, -facing);
            float band = 1.0 - smoothstep(rimBandStart, rimBandEnd, -d);
            float rim = clamp(band * lobe * lightIntensity, 0.0, 1.0);
            color.rgb = mix(color.rgb, half3(color.a), half(rim));
            return color * half(mix(1.0, coverage, shaderCoverage));
        }
    """

    /**
     * Returns null below API33; callers must withhold material, never fall back. [cache] keeps one compiled
     * RuntimeShader per surface: moving a surface only rewrites uniforms (each RenderEffect copies them when created).
     */
    fun effect(key: CoreRegionKey, shaderCoverage: Boolean, cache: CoreRegionCache): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val optics = key.optics
        val origin = key.shaderRegion.origin
        val size = key.shaderRegion.size
        val shader = (cache.shader as? RuntimeShader) ?: RuntimeShader(AGSL).also { cache.shader = it }
        shader.setFloatUniform("surfaceOrigin", origin.x, origin.y)
        shader.setFloatUniform("surfaceSize", size.width, size.height)
        shader.setFloatUniform("cornerRadius", key.cornerRadius)
        shader.setFloatUniform("displacement", optics.displacement)
        shader.setFloatUniform("falloff", optics.refractionFalloff)
        shader.setFloatUniform("lightDirection", optics.lightDirection.x, optics.lightDirection.y)
        shader.setFloatUniform("lightIntensity", optics.lightIntensity)
        shader.setFloatUniform("rimBandStart", optics.rimBandStart)
        shader.setFloatUniform("rimBandEnd", optics.rimBandEnd)
        shader.setFloatUniform("rimFacing", CoreExperimentalOptics.RIM_FACING)
        shader.setFloatUniform("rimOpposite", CoreExperimentalOptics.RIM_OPPOSITE)
        shader.setFloatUniform("shaderCoverage", if (shaderCoverage) 1f else 0f)
        shader.setFloatUniform("directionBlur",
            CoreExperimentalOptics.cornerDirectionBlur(optics.refractionFalloff, key.cornerRadius))
        val frost = (cache.frost as? android.graphics.RenderEffect)?.takeIf { cache.frostRadius == optics.blurEffectRadius }
            ?: android.graphics.RenderEffect.createBlurEffect(
                optics.blurEffectRadius, optics.blurEffectRadius, Shader.TileMode.DECAL).also {
                cache.frost = it; cache.frostRadius = optics.blurEffectRadius
            }
        val optical = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
        // Outer optical stage consumes the frosted backdrop copy.
        return android.graphics.RenderEffect.createChainEffect(optical, frost).asComposeRenderEffect()
    }
}

/**
 * How the surface stack meets its anti-aliased outline. [Layer] is the shipped path (report 1Z): optics, fills,
 * highlight and inner shadows are composited unclipped in one layer and the outline coverage is applied once; per-op
 * clipping ([Clip], 1Y) let the backdrop show through between coincident edge layers at partially covered pixels.
 * The others are kept only as controlled diagnostics.
 */
internal enum class CoreEdgeComposite { Layer, Clip, Shape, LayerWithShaderCoverage }

private class CoreRegionCache {
    var key: CoreRegionKey? = null
    var shaderCoverage = true
    /** The surface's compiled RuntimeShader (typed Any so this class loads below API33). */
    var shader: Any? = null
    // The blur kernel is translation-invariant. Moving a card still rebuilds the optical uniforms and sample region,
    // but can share this identical kernel, including its original radius and DECAL edge handling.
    var frost: Any? = null
    var frostRadius: Float = Float.NaN
    /** Whether the latest draw pass drew the material; read by gated content later in the same pass. */
    var drawn = false
}

private fun CoreGradientPaint.brush(size: Size): Brush {
    val coordinates = MoriBrushes.coordinates(transform, size)
    val colorStops = stops.map { it.position to MoriBrushes.colorFor(it) }.toTypedArray()
    return Brush.linearGradient(*colorStops, start = coordinates.start, end = coordinates.end)
}

/**
 * Decoration/layout wrapper only: no click, selection, semantics or navigation. Optics,
 * fills and inner shadows are composited in one layer masked once by the rounded outline; the drop-shadow halo
 * stays outside with knockout. Content is drawn sharply above and is never sampled.
 */
@Composable
internal fun MoriCoreGlassSurface(
    paint: CorePaint,
    material: CoreGlassMaterial,
    cornerRadius: Dp,
    backdrop: CoreBackdropHandle,
    onPlaced: (CorePlacement) -> Unit,
    modifier: Modifier = Modifier,
    effects: Boolean = true,
    edges: CoreEdgeComposite = CoreEdgeComposite.Layer,
    // False when the caller already shows its unavailable presentation: the material is withheld in the same frame.
    drawGlass: Boolean = true,
    // True: content is drawn only in frames whose draw pass also draws the material (never label over raw backdrop).
    gateContent: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val region = rememberGraphicsLayer()
    val cache = remember(region) { CoreRegionCache() }
    var drawPlacement by remember { mutableStateOf<CorePlacement?>(null) }
    // While the screen's entrance plays, the glass keeps the place it first had relative to its backdrop: a page that
    // slides in moves both together, and the control rising into place does not make the glass sample a new region on
    // every frame (the material and its label still move with the control). The real place applies when it ends.
    val entrance = LocalEntrance.current
    val held = remember { arrayOfNulls<Offset>(1) }
    val lastRest = remember { arrayOfNulls<CorePlacement>(1) }
    val placedNow by rememberUpdatedState(onPlaced)
    if (entrance != null) LaunchedEffect(entrance) {
        snapshotFlow { entrance.millis >= MoriEntrance.END_MILLIS }.first { it }
        held[0] = null
        lastRest[0]?.let { drawPlacement = it; placedNow(it) }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Spacer(Modifier.matchParentSize()
            .onGloballyPositioned {
                // The rest rectangle (see [coreRestPlacement]); a press scales about the centre, so it reports nothing new.
                val rest = coreSurfacePlacement(it)
                lastRest[0] = rest
                val source = backdrop.placement
                val placed = if (entrance != null && entrance.millis < MoriEntrance.END_MILLIS && source != null) {
                    val offset = held[0] ?: (rest.origin - source.origin).also { o -> held[0] = o }
                    coreRestPlacement(rest.size, source.origin + offset + Offset(rest.size.width / 2f, rest.size.height / 2f))
                } else {
                    held[0] = null
                    rest
                }
                drawPlacement = placed
                onPlaced(placed)
            }
            .drawWithCache {
                // Resizing across displays can leave a spacer with no drawable area for one layout pass.
                if (CoreGlassGeometry.cornerRadius(size, 0f) == null) {
                    cache.key = null
                    cache.drawn = false
                    return@drawWithCache onDrawBehind { }
                }
                // Size/density-dependent pieces only: they are rebuilt on resize, not when the surface moves.
                val radius = CoreGlassGeometry.cornerRadius(size, cornerRadius.toPx()) ?: 0f
                val shape = RoundedCornerShape(radius)
                val shadowContext = obtainShadowContext()
                val drop = material.drop
                val dropPainter = shadowContext.createDropShadowPainter(shape,
                    Shadow(CoreExperimentalOptics.shadowRadius(drop.radius, this), drop.color,
                        spread = drop.spread, offset = drop.offset, alpha = drop.opacity))
                // Generic path outline on purpose: for a rounded-rect outline the inner-shadow mask is
                // placed on whole pixels (white inner offset 3.45 px rendered at 3.0 px, report 1S);
                // the path variant keeps the fractional offset.
                val innerShape = GenericShape { s, _ ->
                    addRoundRect(RoundRect(0f, 0f, s.width, s.height, radius, radius))
                }
                val innerPainters = listOf(material.whiteInner, material.warmInner).map {
                    shadowContext.createInnerShadowPainter(innerShape,
                        Shadow(CoreExperimentalOptics.shadowRadius(it.radius, this), it.color,
                            spread = it.spread, offset = it.offset, alpha = it.opacity))
                }
                val outline = Path().apply {
                    addRoundRect(RoundRect(0f, 0f, size.width, size.height, radius, radius))
                }
                val base = paint.base
                val baseBrush = (base as? CoreBaseFill.Gradient)?.paint?.brush(size)
                val highlightBrush = paint.highlight.brush(size)
                // In the shipped layer path the outline coverage is applied once to the whole stack, not in the shader.
                val shaderCoverage = edges != CoreEdgeComposite.Layer
                onDrawBehind {
                    // Layout can move/resize after composition. Re-resolve here, in the draw pass, from the latest
                    // coordinates and source snapshot (a compositional decision lags one displayed frame). Reading
                    // them here invalidates only this draw, not the size-dependent cache above.
                    val supported = if (!drawGlass) null else CoreGlassGeometry.decide(MoriGlassQuality.sdkForGlass,
                        material.optics, backdrop.snapshot, drawPlacement, cornerRadius, this)
                        as? CoreAvailability.Supported
                    if (supported == null || supported.sample.surface.size != size || supported.cornerRadius != radius) {
                        cache.key = null
                        cache.drawn = false
                        return@onDrawBehind
                    }
                    val key = supported.regionKey
                    if (cache.key != key || cache.shaderCoverage != shaderCoverage) {
                        val effect = CoreRuntimeShaderBackend.effect(key, shaderCoverage, cache)
                        if (effect == null) {
                            cache.key = null
                            cache.drawn = false
                            return@onDrawBehind
                        }
                        region.renderEffect = effect
                        region.record(this, layoutDirection, supported.sample.bufferSize) {
                            translate(-supported.sample.padded.left, -supported.sample.padded.top) {
                                drawLayer(backdrop.layer)
                            }
                        }
                        cache.key = key
                        cache.shaderCoverage = shaderCoverage
                    }
                    cache.drawn = true
                    val bufferInSurface = supported.sample.bufferInSurface
                    // Knockout against the unshifted outline; this cannot clear the backdrop.
                    check(drop.showShadowBehindNode == false)
                    if (effects) clipPath(outline, ClipOp.Difference) { with(dropPainter) { draw(size) } }
                    if (edges == CoreEdgeComposite.Layer || edges == CoreEdgeComposite.LayerWithShaderCoverage) {
                        drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), androidx.compose.ui.graphics.Paint()) }
                        if (effects) translate(bufferInSurface.x, bufferInSurface.y) { drawLayer(region) }
                        when (base) {
                            is CoreBaseFill.Solid -> drawRect(base.color, alpha = base.opacity)
                            is CoreBaseFill.Gradient -> drawRect(baseBrush!!, alpha = base.paint.opacity)
                        }
                        drawRect(highlightBrush, alpha = paint.highlight.opacity)
                        // Relative stacking of the two inner shadows is unverified.
                        if (effects) innerPainters.forEach { with(it) { draw(size) } }
                        // Porter-Duff ops only act under their own geometry: clear everything outside the outline,
                        // whose anti-aliased edge multiplies the whole stack by the coverage exactly once.
                        clipPath(outline, ClipOp.Difference) { drawRect(Color.Black, blendMode = BlendMode.Clear) }
                        drawIntoCanvas { it.restore() }
                    } else if (edges == CoreEdgeComposite.Clip) {
                        clipPath(outline) {
                            // Opaque CTA hides this underlay; its GLASS binding is still retained.
                            if (effects) translate(bufferInSurface.x, bufferInSurface.y) { drawLayer(region) }
                            when (base) {
                                is CoreBaseFill.Solid -> drawRect(base.color, alpha = base.opacity)
                                is CoreBaseFill.Gradient -> drawRect(baseBrush!!, alpha = base.paint.opacity)
                            }
                            drawRect(highlightBrush, alpha = paint.highlight.opacity)
                            // Relative stacking of the two inner shadows is unverified.
                            if (effects) innerPainters.forEach { with(it) { draw(size) } }
                        }
                    } else {
                        if (effects) translate(bufferInSurface.x, bufferInSurface.y) { drawLayer(region) }
                        when (base) {
                            is CoreBaseFill.Solid -> drawPath(outline, base.color, alpha = base.opacity)
                            is CoreBaseFill.Gradient -> drawPath(outline, baseBrush!!, alpha = base.paint.opacity)
                        }
                        drawPath(outline, highlightBrush, alpha = paint.highlight.opacity)
                        if (effects) innerPainters.forEach { with(it) { draw(size) } }
                    }
                }
            })
        if (gateContent) {
            // Reads the same state as the material's draw cache, so both re-record in the same frame; the
            // material is drawn first, which sets cache.drawn for this pass.
            Box(Modifier.drawWithContent {
                backdrop.snapshot
                drawPlacement
                if (cache.drawn) drawContent()
            }, contentAlignment = Alignment.Center) { content() }
        } else content()
    }
}

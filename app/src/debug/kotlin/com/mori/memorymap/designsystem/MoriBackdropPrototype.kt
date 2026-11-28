package com.mori.memorymap.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

/** Debug-only binding to instance335:502; material values are never copied here. */
internal object B1Target {
    val material get() = MoriMaterialSpecs.darkCamera
    val surface = 44.dp
    val wrapper get() = MoriSpacing.space48
    val inset get() = (wrapper - surface) / 2
    val strokeWidth = 1.dp
    val strokeColor get() = MoriColorPrimitives.white
    const val strokeOpacity = 0.44f
    const val strokeAlignment = "INSIDE"
    val blur get() = material.effects.filterIsInstance<MoriMaterialEffect.BackgroundBlur>().single()
    val inner get() = material.effects.filterIsInstance<MoriMaterialEffect.Shadow>()
        .single { it.kind == MoriMaterialEffect.Shadow.Kind.Inner }
    val drop get() = material.effects.filterIsInstance<MoriMaterialEffect.Shadow>()
        .single { it.kind == MoriMaterialEffect.Shadow.Kind.Drop }
}

internal data class B1Sample(val surface: Rect, val padded: Rect) {
    val bufferSize get() = IntSize(padded.width.toInt(), padded.height.toInt())
    val bufferInSurface get() = padded.topLeft - surface.topLeft
}

/** Translation-only mapping in one Compose root; all arguments here are physical pixels. */
internal object B1Geometry {
    fun sample(
        sourceOrigin: Offset,
        sourceSize: Size,
        surfaceOrigin: Offset,
        surfaceSize: Size,
        padding: Float,
    ): B1Sample? {
        require(listOf(sourceOrigin.x, sourceOrigin.y, surfaceOrigin.x, surfaceOrigin.y,
            sourceSize.width, sourceSize.height, surfaceSize.width, surfaceSize.height,
            padding).all { it.isFinite() })
        require(sourceSize.width > 0 && sourceSize.height > 0)
        require(surfaceSize.width > 0 && surfaceSize.height > 0 && padding >= 0)
        val origin = surfaceOrigin - sourceOrigin
        val surface = Rect(origin, surfaceSize)
        val padded = Rect(floor(surface.left - padding), floor(surface.top - padding),
            ceil(surface.right + padding), ceil(surface.bottom + padding))
        require(padded.width.isFinite() && padded.height.isFinite())
        require(padded.width < Int.MAX_VALUE.toFloat() && padded.height < Int.MAX_VALUE.toFloat())
        // Incomplete neighborhoods are unavailable, never clamped or reported as valid.
        return if (padded.left < 0 || padded.top < 0 ||
            padded.right > sourceSize.width || padded.bottom > sourceSize.height) null
        else B1Sample(surface, padded)
    }

    fun circleRadius(size: Size, sourceRadius: Float): Float {
        require(size.width.isFinite() && size.height.isFinite() && sourceRadius.isFinite())
        require(size.width > 0 && size.width == size.height && sourceRadius > 0)
        return minOf(size.width / 2, sourceRadius)
    }

    fun shadowBounds(size: Size, radius: Float, offset: Offset): Rect {
        require(listOf(size.width, size.height, radius, offset.x, offset.y).all { it.isFinite() })
        require(size.width > 0 && size.height > 0 && radius >= 0)
        return Rect(-radius + offset.x, -radius + offset.y,
            size.width + radius + offset.x, size.height + radius + offset.y)
    }

    fun intersection(a: Rect, b: Rect): Rect? {
        val left = maxOf(a.left, b.left)
        val top = maxOf(a.top, b.top)
        val right = minOf(a.right, b.right)
        val bottom = minOf(a.bottom, b.bottom)
        return if (right > left && bottom > top) Rect(left, top, right, bottom) else null
    }
}

/** One composition owns all layers. No layer contains labels, controls or material output. */
private class B1Backdrop(
    val source: GraphicsLayer,
    val fullReference: GraphicsLayer,
    val region: GraphicsLayer,
) {
    var origin by mutableStateOf<Offset?>(null)
    var recordedSize by mutableStateOf(IntSize.Zero)
    var generation by mutableIntStateOf(0)
    var sampleStatus by mutableStateOf("Awaiting source/layout")
    val ready get() = origin != null && recordedSize != IntSize.Zero && generation > 0
    private var serial = 0
    private var recordKey: Triple<Int, IntSize, Float>? = null

    fun needsRecording(phase: Int, size: IntSize, density: Float) =
        recordKey != Triple(phase, size, density)

    fun recorded(phase: Int, size: IntSize, density: Float) {
        recordKey = Triple(phase, size, density)
        recordedSize = size
        serial++
        generation = serial
    }

    fun invalidate() {
        recordKey = null
        sampleStatus = "Source unavailable"
        origin = null
        recordedSize = IntSize.Zero
        generation = 0
    }
}

@Composable
internal fun MoriBackdropPrototype(recreate: () -> Unit) {
    val source = rememberGraphicsLayer()
    val reference = rememberGraphicsLayer()
    val region = rememberGraphicsLayer()
    val owner = remember(source, reference, region) { B1Backdrop(source, reference, region) }
    var moved by remember { mutableStateOf(false) }
    var narrow by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf(true) }
    var fullReference by remember { mutableStateOf(false) }
    var effects by remember { mutableStateOf(true) }
    var phase by remember { mutableIntStateOf(0) }
    val width = if (narrow) 360.dp else 393.dp
    DisposableEffect(owner) { onDispose { owner.invalidate() } }

    Column(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding()
        .verticalScroll(rememberScrollState())) {
        Text("B1 / API31+ / experimental — fidelity NOT VERIFIED", Modifier.padding(8.dp))
        Row {
            TextButton(onClick = { moved = !moved }) { Text("Move") }
            TextButton(onClick = { narrow = !narrow }) { Text("Resize") }
            TextButton(onClick = { available = !available }) { Text("Source") }
            TextButton(onClick = { phase++ }) { Text("Refresh") }
        }
        Row {
            TextButton(onClick = { fullReference = !fullReference }) {
                Text(if (fullReference) "Full source" else "ROI / 4r padding")
            }
            TextButton(onClick = { effects = !effects }) {
                Text(if (effects) "Effects ON" else "Baseline")
            }
            TextButton(onClick = recreate) { Text("Recreate") }
        }
        Text(
            if (!available || !owner.ready) "SOURCE UNAVAILABLE — material withheld"
            else "Revision ${owner.generation} / ${owner.sampleStatus} / ${width.value.toInt()}×852 dp",
            Modifier.padding(8.dp),
        )
        // Actual measured hierarchy: viewport -> clipped topbar -> 48dp wrapper -> 44dp canvas.
        Box(Modifier.requiredSize(width, 852.dp).clipToBounds()) {
            if (available) BackdropSource(owner, phase)
            else Box(Modifier.fillMaxSize().background(Color.LightGray))
            Box(Modifier.offset(20.dp, 70.dp).requiredSize(width - 40.dp, 48.dp).clipToBounds()) {
                Box(Modifier.offset(if (moved) 80.dp else 0.dp, 0.dp).size(B1Target.wrapper)) {
                    MaterialSample(owner, fullReference, effects)
                }
            }
            Text("Nền kiểm tra • Chữ rõ / Ấ ắ ễ ỵ", Modifier.offset(20.dp, 140.dp),
                color = Color.Black)
        }
    }
}

@Composable
private fun BackdropSource(owner: B1Backdrop, phase: Int) {
    val density = LocalDensity.current
    // A deterministic pattern exists beyond viewport edges. This is explicit overscan data,
    // not an edge-clamp substitute. 6r overscan contains the experimental 4r ROI neighborhood.
    val guard = with(density) { (B1Target.blur.radius * 6).roundToPx() }
    DisposableEffect(owner) { onDispose { owner.invalidate() } }
    Box(Modifier.fillMaxSize()
        .onGloballyPositioned {
            owner.origin = it.positionInRoot() - Offset(guard.toFloat(), guard.toFloat())
        }
        .drawWithCache {
            val revision = phase
            val recorded = IntSize(ceil(size.width).toInt() + guard * 2,
                ceil(size.height).toInt() + guard * 2)
            if (owner.needsRecording(revision, recorded, density.density)) {
                owner.source.record(this, layoutDirection, recorded) {
                    translate(guard.toFloat(), guard.toFloat()) {
                        drawDeterministicBackdrop(revision, guard.toFloat())
                    }
                }
                val blurPx = B1Target.blur.radius.toPx()
                owner.fullReference.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Decal)
                owner.fullReference.record(this, layoutDirection, recorded) { drawLayer(owner.source) }
                owner.recorded(revision, recorded, density.density)
            }
            onDrawBehind {
                translate(-guard.toFloat(), -guard.toFloat()) { drawLayer(owner.source) }
            }
        })
}

private fun DrawScope.drawDeterministicBackdrop(phase: Int, guard: Float) {
    val cell = 16.dp.toPx()
    val palette = listOf(Color(0xFFF9E7AA), Color(0xFF278FAD), Color(0xFFD94F67), Color(0xFF254747))
    val start = floor(-guard / cell).toInt()
    val endX = ceil((size.width + guard) / cell).toInt()
    val endY = ceil((size.height + guard) / cell).toInt()
    for (row in start..endY) for (column in start..endX) {
        val index = Math.floorMod(column + row + phase, palette.size)
        drawRect(palette[index], Offset(column * cell, row * cell), Size(cell, cell))
    }
    val thin = 1.dp.toPx()
    drawLine(Color.White, Offset(-guard, 86.dp.toPx()), Offset(size.width, 86.dp.toPx()), thin)
    drawLine(Color.Black, Offset(42.dp.toPx(), -guard), Offset(42.dp.toPx(), size.height), thin)
}

@Composable
private fun MaterialSample(owner: B1Backdrop, useFullReference: Boolean, effects: Boolean) {
    var position by remember { mutableStateOf<Offset?>(null) }
    val drop = B1Target.drop
    val inner = B1Target.inner
    Canvas(Modifier.offset(B1Target.inset, B1Target.inset).size(B1Target.surface)
        .onGloballyPositioned { position = it.positionInRoot() }
        .drawWithCache {
            // Compose owns this shared cache; do not clear it from this draw node.
            // Its renderer keys include shape, size, density, layout direction and shadow.
            val shadowContext = obtainShadowContext()
            val dropPainter = shadowContext.createDropShadowPainter(
                CircleShape, Shadow(drop.radius, drop.color,
                    spread = drop.spread, offset = drop.offset, alpha = drop.opacity),
            )
            val innerPainter = shadowContext.createInnerShadowPainter(
                CircleShape, Shadow(inner.radius, inner.color,
                    spread = inner.spread, offset = inner.offset, alpha = inner.opacity),
            )
            val origin = owner.origin
            val surfaceOrigin = position
            val generation = owner.generation
            val sourceSize = owner.recordedSize
            val sampling = if (origin != null && surfaceOrigin != null && generation > 0) {
                B1Geometry.sample(origin, Size(sourceSize.width.toFloat(), sourceSize.height.toFloat()),
                    surfaceOrigin, size, B1Target.blur.radius.toPx() * 4)
            } else null
            owner.sampleStatus = if (sampling == null) "SAMPLE UNAVAILABLE — no complete neighborhood"
                else "Complete sample / ${sampling.bufferSize.width}×${sampling.bufferSize.height} px"
            val radius = B1Geometry.circleRadius(size, MoriShapes.radius999.toPx())
            val outline = Path().apply { addOval(Rect(Offset.Zero, size)) }
            val highlight = MoriBrushes.highlight(size)
            val base = B1Target.material.baseFill as MoriMaterialFill.Solid
            val stroke = B1Target.strokeWidth.toPx()
            if (sampling != null && effects && !useFullReference) {
                val blurPx = B1Target.blur.radius.toPx()
                owner.region.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Decal)
                owner.region.record(this, layoutDirection, sampling.bufferSize) {
                    translate(-sampling.padded.left, -sampling.padded.top) {
                        drawLayer(owner.source)
                    }
                }
            }
            onDrawBehind {
                if (sampling != null && effects) {
                    // Knockout is against the unshifted surface outline, not the shifted shadow.
                    // Canvas clip difference affects only this painter; it cannot clear the backdrop.
                    check(drop.showShadowBehindNode == false)
                    clipPath(outline, ClipOp.Difference) { with(dropPainter) { draw(size) } }
                    clipPath(outline) {
                        if (useFullReference) {
                            translate(-sampling.surface.left, -sampling.surface.top) {
                                drawLayer(owner.fullReference)
                            }
                        } else {
                            translate(sampling.bufferInSurface.x, sampling.bufferInSurface.y) {
                                drawLayer(owner.region)
                            }
                        }
                        drawCircle(base.color, radius, alpha = base.opacity)
                        drawRect(highlight)
                        with(innerPainter) { draw(size) }
                        drawCircle(B1Target.strokeColor, radius - stroke / 2,
                            alpha = B1Target.strokeOpacity, style = Stroke(stroke))
                    }
                    // Locally generated probe glyph; not the production Figma asset.
                    val a = size.width * 0.36f
                    val b = size.width * 0.64f
                    drawLine(MoriColorPrimitives.white, Offset(a, a), Offset(b, b), stroke)
                    drawLine(MoriColorPrimitives.white, Offset(a, b), Offset(b, a), stroke)
                }
            }
        }) {}
}

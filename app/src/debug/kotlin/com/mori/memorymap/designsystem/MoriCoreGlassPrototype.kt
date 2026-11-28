package com.mori.memorymap.designsystem

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import kotlin.math.ceil
import kotlin.math.floor

// Diagnostic harness. All glass rendering is implemented in src/main.

internal enum class CoreLabelRole { Button, Chip }

/** Debug fixture binding of a confirmed Default/Selected master; no action or selection logic. */
@Immutable
internal data class CoreSurfaceBinding(
    val figmaNode: String,
    val paint: CorePaint,
    val material: CoreGlassMaterial,
    val width: Dp,
    val height: Dp,
    val cornerRadius: Dp,
    val contentColor: Color,
    val role: CoreLabelRole,
    val label: String,
    /** False only for diagnostic copies: GLASS, drop and inner shadows off; paint unchanged. */
    val effects: Boolean = true,
)

internal object CoreSpecimens {
    val primary = CoreSurfaceBinding("10:3", CorePaints.cta, CoreMaterials.interactive,
        353.dp, 52.dp, MoriShapes.radius16, MoriColorPrimitives.white, CoreLabelRole.Button, "Tiếp tục")
    val secondary = CoreSurfaceBinding("10:12", CorePaints.soft, CoreMaterials.soft,
        353.dp, 52.dp, MoriShapes.radius16, MoriColorPrimitives.warm, CoreLabelRole.Button, "Tiếp tục")
    // Chip labels mirror the master text read in Figma during V1 so typography can be compared.
    val chipDefault = CoreSurfaceBinding("10:57", CorePaints.soft, CoreMaterials.soft,
        104.dp, 44.dp, MoriShapes.radius999, MoriColorPrimitives.globalSecondaryText,
        CoreLabelRole.Chip, "Chuyến đi")
    val chipSelected = CoreSurfaceBinding("10:59", CorePaints.interactive, CoreMaterials.interactive,
        104.dp, 44.dp, MoriShapes.radius999, MoriColorPrimitives.deepWarm,
        CoreLabelRole.Chip, "Tất cả")
}

/**
 * DIAGNOSTIC ONLY, mirrored by the "DIAG" copies on the Figma page "Mori — GLASS Validation".
 * Masters 10:12 (Soft) and 10:59 (Interactive) differ from their masters only in size (353×160 dp)
 * and in having no label, so the frost interior lies deeper than `depth` and shadows are unobstructed.
 * Paint, material and corner radius are the masters'. Never evidence for the full specimen.
 */
internal object CoreDiagnosticSpecimens {
    val soft = CoreSurfaceBinding("DIAG 10:12", CorePaints.soft, CoreMaterials.soft,
        353.dp, 160.dp, MoriShapes.radius16, MoriColorPrimitives.warm, CoreLabelRole.Button, "")
    val interactive = CoreSurfaceBinding("DIAG 10:59", CorePaints.interactive, CoreMaterials.interactive,
        353.dp, 160.dp, MoriShapes.radius999, MoriColorPrimitives.deepWarm, CoreLabelRole.Chip, "")

    // CTA diagnostic (mirrors "DIAG CTA / White"): 10:3 paint with effects off at master size and at
    // 353×160 dp, plus the 353×160 copy with effects on. Isolates the CTA highlight from inner shadows.
    val ctaPaintOnly = CoreSurfaceBinding("DIAG 10:3 paint", CorePaints.cta, CoreMaterials.interactive,
        353.dp, 52.dp, MoriShapes.radius16, MoriColorPrimitives.white, CoreLabelRole.Button, "", effects = false)
    val ctaPaintOnlyTall = CoreSurfaceBinding("DIAG 10:3 paint 160", CorePaints.cta, CoreMaterials.interactive,
        353.dp, 160.dp, MoriShapes.radius16, MoriColorPrimitives.white, CoreLabelRole.Button, "", effects = false)
    val ctaTall = CoreSurfaceBinding("DIAG 10:3 160", CorePaints.cta, CoreMaterials.interactive,
        353.dp, 160.dp, MoriShapes.radius16, MoriColorPrimitives.white, CoreLabelRole.Button, "")
}

/**
 * DIAGNOSTIC ONLY (1V): how the specimen labels are laid out. Compose is the shared MoriTypography path and stays
 * the default. The Figma variants draw the same font/size/weight/colour with android.graphics.Paint at Figma's
 * text geometry (auto-width box = advance rounded up to whole dp, centred; line box centred; baseline = half-leading
 * + ascent) with the baseline either exact (FigmaExact) or snapped to whole dp (FigmaDp). Never used by shared styles.
 */
internal enum class CoreLabelLayout(val title: String) {
    Compose("Text compose"), FigmaExact("Text figma exact"), FigmaDp("Text figma dp"), Hidden("Text hidden"),
    ComposeHalf("Text half px"), Product("Text product")
}

internal enum class CoreFixtureSet(val title: String) {
    Core("Core set"), Diagnostic("Diagnostic set"), CtaDiagnostic("CTA diag set"), TextDiagnostic("Text diag set"),
    Controls("Controls set"), Curvature("Curvature set"), Identity("Identity frames"),
    ControlFrames("Control frames")
}

private fun CoreLabelRole.style(): TextStyle = when (this) {
    CoreLabelRole.Button -> MoriTypography.button
    CoreLabelRole.Chip -> MoriTypography.secondary
}.copy(letterSpacing = 0.sp)

// Black is a diagnostic backdrop (mirrors "DIAG / Black"): every pixel's transmission is measurable.
// CheckerHalf mirrors "DIAG / Checkerboard half-cell (+6,+6)": the revision-odd board translated by half a cell,
// so cell edges fall where the plain board has cell centres (refraction fit, 1W). Independent of revision.
internal enum class CoreBackdropPattern { White, Checkerboard, ColorEdge, Black, CheckerHalf, CheckerProbe }

private val CoreGuard = 32.dp
private val CoreReferenceWidth = 393.dp
// Reference Resize step (393 to 360 dp); also applied when the screen caps the wide viewport.
private val CoreResizeDelta = 33.dp
private val CoreViewportHeight = 600.dp
private val CoreTop = 24.dp
private val CoreMoveShift = DpOffset(16.dp, 24.dp)

@Composable
internal fun MoriCoreGlassPrototype(recreate: () -> Unit) {
    val nativeDensity = LocalDensity.current
    var densityProbe by remember { mutableStateOf(false) }
    // Only this debug composition changes density. Window/device settings remain untouched.
    CompositionLocalProvider(LocalDensity provides Density(
        if (densityProbe) 2.625f else nativeDensity.density, nativeDensity.fontScale)) {
        CoreGlassFixture(recreate, densityProbe) { densityProbe = !densityProbe }
    }
}

@Composable
private fun CoreGlassFixture(recreate: () -> Unit, densityProbe: Boolean, toggleDensity: () -> Unit) {
    val backdrop = rememberCoreBackdrop()
    var pattern by remember { mutableStateOf(CoreBackdropPattern.Checkerboard) }
    var revision by remember { mutableIntStateOf(1) }
    var moved by remember { mutableStateOf(false) }
    var narrow by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf(true) }
    // Capture aids: hidden status keeps its layout slot, so specimen positions match the references.
    var statusVisible by remember { mutableStateOf(true) }
    var fixtureSet by remember { mutableStateOf(CoreFixtureSet.Core) }
    var edges by remember { mutableStateOf(CoreEdgeComposite.Layer) }
    var labelLayout by remember { mutableStateOf(CoreLabelLayout.Compose) }
    var largeControlText by remember { mutableStateOf(false) }
    val sdkInt = Build.VERSION.SDK_INT
    val specimens = when (fixtureSet) {
        CoreFixtureSet.Core, CoreFixtureSet.Controls -> listOf(CoreSpecimens.primary, CoreSpecimens.secondary,
            CoreSpecimens.chipDefault, CoreSpecimens.chipSelected)
        CoreFixtureSet.Diagnostic -> listOf(CoreDiagnosticSpecimens.soft, CoreDiagnosticSpecimens.interactive)
        CoreFixtureSet.CtaDiagnostic -> listOf(CoreDiagnosticSpecimens.ctaPaintOnly,
            CoreDiagnosticSpecimens.ctaPaintOnlyTall, CoreDiagnosticSpecimens.ctaTall)
        CoreFixtureSet.TextDiagnostic, CoreFixtureSet.Curvature, CoreFixtureSet.Identity,
        CoreFixtureSet.ControlFrames -> emptyList()
    }
    val widest = specimens.maxOfOrNull { it.width } ?: CoreSpecimens.primary.width
    // Largest neighborhood the existing optics resolution asks for at this density (read only).
    val neighborhood = with(LocalDensity.current) {
        listOf(CoreMaterials.soft, CoreMaterials.interactive)
            .maxOf { CoreExperimentalOptics.resolve(it.optics, this).padding }.toDp()
    }

    Column(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding()
        .verticalScroll(rememberScrollState())) {
        Text("Core GLASS / API${CoreGlassGeometry.MIN_SDK}+ / experimental — optics " +
            "${CoreExperimentalOptics.STATUS}, not Figma fidelity", Modifier.padding(8.dp))
        Row {
            TextButton(onClick = {
                pattern = CoreBackdropPattern.entries[(pattern.ordinal + 1) % CoreBackdropPattern.entries.size]
                revision++
            }) { Text(pattern.name) }
            TextButton(onClick = { moved = !moved }) { Text("Move") }
            TextButton(onClick = { narrow = !narrow }) { Text("Resize") }
            TextButton(onClick = { available = !available }) { Text("Source") }
        }
        Row {
            TextButton(onClick = { revision++ }) { Text("Refresh") }
            TextButton(onClick = recreate) { Text("Recreate") }
            TextButton(onClick = toggleDensity) { Text(if (densityProbe) "Density 2.625" else "Density native") }
        }
        Row {
            TextButton(onClick = { statusVisible = !statusVisible }) {
                Text(if (statusVisible) "Status shown" else "Status hidden")
            }
            TextButton(onClick = {
                fixtureSet = CoreFixtureSet.entries[(fixtureSet.ordinal + 1) % CoreFixtureSet.entries.size]
            }) { Text(fixtureSet.title) }
            TextButton(onClick = { edges = CoreEdgeComposite.entries[(edges.ordinal + 1) % CoreEdgeComposite.entries.size] }) {
                Text("Edge ${edges.name.lowercase()}")
            }
        }
        if (fixtureSet == CoreFixtureSet.Identity) {
            CoreIdentityFrameProbe()
            return@Column
        }
        if (fixtureSet == CoreFixtureSet.ControlFrames) {
            CoreControlFrameProbe()
            return@Column
        }
        Row {
            TextButton(onClick = {
                labelLayout = CoreLabelLayout.entries[(labelLayout.ordinal + 1) % CoreLabelLayout.entries.size]
            }) { Text(labelLayout.title) }
            if (fixtureSet == CoreFixtureSet.Controls) {
                TextButton(onClick = { largeControlText = !largeControlText }) {
                    Text(if (largeControlText) "Font 200%" else "Font 100%")
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The viewport never exceeds the width the screen actually provides.
            val wide = minOf(if (densityProbe) 360.dp else CoreReferenceWidth, maxWidth)
            val width = if (narrow) wide - CoreResizeDelta else wide
            // At the 393 dp reference this is the 20 dp design margin. Narrower viewports centre the
            // design-size specimens; any excess is clipped by the viewport, never scaled.
            val margin = maxOf(0.dp, (width - widest) / 2)
            // Overscan holds every specimen plus the renderer's own sampling neighborhood in both
            // Move states, so a withheld surface reflects a renderer decision, not fixture overflow.
            val guard = maxOf(CoreGuard, margin + CoreMoveShift.x + widest + neighborhood - width + 1.dp)
            Column {
                CoreSourceStatus(backdrop, available, width, wide < CoreReferenceWidth, guard)
                Box(Modifier.requiredSize(width, CoreViewportHeight).clipToBounds()) {
                    if (available) {
                        CoreBackdropSource(backdrop, revision, pattern, guard,
                            Modifier.requiredSize(width + guard * 2, CoreViewportHeight + guard * 2))
                    } else {
                        Box(Modifier.fillMaxSize().background(Color.LightGray))
                    }
                    val shift = if (moved) CoreMoveShift else DpOffset.Zero
                    // Stacked vertically, so a wide status label cannot push a neighbour sideways.
                    Column(Modifier.offset(margin + shift.x, CoreTop + shift.y),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        specimens.forEach {
                            if (fixtureSet == CoreFixtureSet.Controls) {
                                val currentDensity = LocalDensity.current
                                CompositionLocalProvider(LocalDensity provides Density(currentDensity.density,
                                    if (largeControlText) 2f else currentDensity.fontScale)) {
                                    CoreControlView(it, backdrop, width - margin - shift.x)
                                }
                            }
                            else CoreSpecimenView(it, backdrop, sdkInt,
                                statusMaxWidth = width - margin * 2 - CoreMoveShift.x, statusVisible, edges,
                                labelLayout)
                        }
                        if (fixtureSet == CoreFixtureSet.TextDiagnostic) CoreTextProbe()
                    }
                    if (fixtureSet == CoreFixtureSet.Curvature) {
                        val cases = listOf(
                            CoreSpecimens.chipSelected.copy(figmaNode = "1Y wide", width = 353.dp,
                                height = 44.dp, cornerRadius = 22.dp, label = ""),
                            CoreSpecimens.chipSelected.copy(figmaNode = "1Y tall", width = 104.dp,
                                height = 88.dp, cornerRadius = 22.dp, label = ""),
                            CoreSpecimens.chipSelected.copy(figmaNode = "1Y r8", width = 104.dp,
                                height = 44.dp, cornerRadius = 8.dp, label = ""),
                            CoreSpecimens.chipSelected.copy(figmaNode = "1Y held-out", width = 104.dp,
                                height = 36.dp, cornerRadius = 18.dp, label = ""),
                            // 1Z held-out tight corners (Figma 1352:89/91 …): not used to choose the corner rule.
                            CoreSpecimens.chipSelected.copy(figmaNode = "1Z r12", width = 104.dp,
                                height = 44.dp, cornerRadius = 12.dp, label = ""),
                            CoreSpecimens.chipDefault.copy(figmaNode = "1Z r4", width = 160.dp,
                                height = 52.dp, cornerRadius = 4.dp, label = ""),
                        )
                        cases.zip(listOf(24.dp, 144.dp, 304.dp, 400.dp, 468.dp, 528.dp)).forEach { (binding, top) ->
                            Box(Modifier.offset(margin + shift.x, top + shift.y)) {
                                CoreSpecimenView(binding, backdrop, sdkInt, width, false, edges, CoreLabelLayout.Hidden)
                            }
                        }
                    }
                    // Separate foreground text; never part of the recorded backdrop.
                    if (statusVisible) {
                        Text("Nền kiểm tra • Chữ rõ / Ấ ắ ễ ỵ",
                            Modifier.offset(margin, CoreViewportHeight - 48.dp), color = Color.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun CoreSourceStatus(
    backdrop: CoreBackdropHandle,
    available: Boolean,
    width: Dp,
    screenLimited: Boolean,
    guard: Dp,
) {
    val snapshot = backdrop.snapshot
    Text(
        if (!available || snapshot == null) "SOURCE UNAVAILABLE — material withheld"
        else "Source generation ${snapshot.recording.generation} / " +
            "${snapshot.recording.size.width}×${snapshot.recording.size.height} px / " +
            "${width.value.toInt()}×${CoreViewportHeight.value.toInt()} dp viewport" +
            (if (screenLimited) " (screen narrower than ${CoreReferenceWidth.value.toInt()} dp)" else "") +
            " / guard ${ceil(guard.value).toInt()} dp",
        Modifier.padding(8.dp),
    )
}

@Composable
private fun CoreBackdropSource(
    backdrop: CoreBackdropHandle,
    revision: Int,
    pattern: CoreBackdropPattern,
    guard: Dp,
    modifier: Modifier,
) {
    DisposableEffect(backdrop) { onDispose { backdrop.invalidate() } }
    // Explicit overscan content beyond the viewport, not an edge-clamp substitute.
    Box(modifier.coreBackdropSource(backdrop, revision)) {
        Canvas(Modifier.fillMaxSize()) { drawCoreBackdrop(pattern, revision, guard) }
    }
}

private fun DrawScope.drawCoreBackdrop(pattern: CoreBackdropPattern, revision: Int, guard: Dp) {
    when (pattern) {
        CoreBackdropPattern.White -> drawRect(Color.White)
        CoreBackdropPattern.Black -> drawRect(Color.Black)
        CoreBackdropPattern.Checkerboard -> drawCoreCheckerboard(revision, 0f)
        CoreBackdropPattern.CheckerHalf -> drawCoreCheckerboard(1, 6.dp.toPx())
        CoreBackdropPattern.CheckerProbe -> drawCoreCheckerboard(1, 3.dp.toPx(), 9.dp.toPx())
        CoreBackdropPattern.ColorEdge -> {
            val guardPx = guard.toPx()
            val edgeX = guardPx + 150.dp.toPx()
            drawRect(Color(0xFF278FAD), Offset.Zero, Size(edgeX, size.height))
            drawRect(Color(0xFFF9E7AA), Offset(edgeX, 0f), Size(size.width - edgeX, size.height))
            drawRect(Color(0xFFD94F67), Offset(0f, guardPx + 100.dp.toPx()), Size(size.width, 40.dp.toPx()))
        }
    }
}

/** 12 dp checkerboard whose cell grid starts at (phase, phase) px; extra row/column covers the phase strip. */
internal fun DrawScope.drawCoreCheckerboard(revision: Int, phase: Float, phaseY: Float = phase) {
    val cell = 12.dp.toPx()
    val columns = ceil(size.width / cell).toInt()
    val rows = ceil(size.height / cell).toInt()
    for (row in -1..rows) for (column in -1..columns) {
        val dark = Math.floorMod(column + row + revision, 2) == 0
        drawRect(if (dark) Color(0xFF1B1821) else Color.White,
            Offset(phase + column * cell, phaseY + row * cell), Size(cell, cell))
    }
}

@Composable
private fun CoreControlView(binding: CoreSurfaceBinding, backdrop: CoreBackdropHandle, maxWidth: Dp) {
    var clicks by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(binding.figmaNode == "10:59") }
    var enabled by remember { mutableStateOf(true) }
    val unavailable: @Composable BoxScope.(CoreAvailability) -> Unit = {
        Text("UNAVAILABLE", color = Color.Black, fontSize = 10.sp)
    }
    Column {
        if (binding.role == CoreLabelRole.Button) {
            MoriCoreButton(binding.label, { clicks++ }, backdrop, unavailable,
                Modifier.widthIn(max = maxWidth),
                if (binding.figmaNode == "10:3") MoriCoreButtonVariant.Primary else MoriCoreButtonVariant.Secondary,
                enabled)
        } else {
            MoriCoreChip(binding.label, selected, { selected = !selected; clicks++ }, backdrop,
                unavailable, Modifier.widthIn(max = maxWidth), enabled)
        }
        Row {
            Text("${binding.figmaNode} clicks=$clicks", fontSize = 10.sp)
            TextButton(onClick = { enabled = !enabled }) { Text(if (enabled) "Disable ${binding.figmaNode}" else "Enable ${binding.figmaNode}") }
        }
    }
}

@Composable
private fun CoreSpecimenView(
    binding: CoreSurfaceBinding,
    backdrop: CoreBackdropHandle,
    sdkInt: Int,
    statusMaxWidth: Dp,
    statusVisible: Boolean,
    edges: CoreEdgeComposite,
    labelLayout: CoreLabelLayout = CoreLabelLayout.Compose,
) {
    var placement by remember { mutableStateOf<CorePlacement?>(null) }
    val density = LocalDensity.current
    val availability = CoreGlassGeometry.decide(sdkInt, binding.material.optics,
        backdrop.snapshot, placement, binding.cornerRadius, density)
    Column {
        MoriCoreGlassSurface(binding.paint, binding.material, binding.cornerRadius, backdrop,
            onPlaced = { placement = it },
            modifier = Modifier.requiredSize(binding.width, binding.height)
                .semantics { contentDescription = "Surface ${binding.figmaNode}" }, effects = binding.effects,
            edges = edges) {
            if (labelLayout == CoreLabelLayout.Compose || labelLayout == CoreLabelLayout.ComposeHalf) {
                Text(binding.label, color = binding.contentColor, style = binding.role.style(),
                    modifier = Modifier.graphicsLayer { translationX = if (labelLayout == CoreLabelLayout.ComposeHalf) 0.5f else 0f })
            } else if (labelLayout == CoreLabelLayout.Product) {
                // The shared control label (src/main CoreLabel), same rule as MoriCoreButton / MoriCoreChip.
                if (binding.label.isNotEmpty()) CoreLabel(binding.label, binding.contentColor, binding.role.style(),
                    binding.height, if (binding.role == CoreLabelRole.Button) 14.dp else 12.dp,
                    if (binding.role == CoreLabelRole.Button) MoriShapes.radius16 else MoriShapes.radius999)
            } else if (labelLayout != CoreLabelLayout.Hidden) {
                CoreFigmaLabel(binding, snapToDp = labelLayout == CoreLabelLayout.FigmaDp,
                    Modifier.matchParentSize())
            }
        }
        Text("${binding.figmaNode}: ${availability.label}",
            Modifier.widthIn(max = statusMaxWidth).alpha(if (statusVisible) 1f else 0f)
                .background(Color.White).padding(2.dp),
            color = Color.Black, fontSize = 10.sp)
    }
}

/**
 * DIAGNOSTIC ONLY (1U): "Chuyến đi" in the chip style, rows 60 dp apart from the specimen column origin.
 * Row 0 is Compose Text centred in a 104×44 dp box (as Chip 10:57, no surface). Rows 1–5 draw the same string with
 * android.graphics.Paint at explicit baselines inside each row: Figma's fractional baseline 27.093 dp with
 * hinting off / on, and the integer and half-pixel baselines around it. x matches the Figma label (18.5 dp).
 */
@Composable
private fun CoreTextProbe() {
    val context = LocalContext.current
    val density = LocalDensity.current
    val typeface = remember { context.resources.getFont(R.font.inter_regular) }
    Box(Modifier.requiredSize(104.dp, 44.dp), contentAlignment = Alignment.Center) {
        Text("Chuyến đi", color = MoriColorPrimitives.globalSecondaryText, style = CoreLabelRole.Chip.style())
    }
    Canvas(Modifier.requiredSize(360.dp, 300.dp)) {
        val rowPx = with(density) { 60.dp.toPx() }
        val figmaBaseline = with(density) { 27.093f.dp.toPx() }
        val x = with(density) { 18.5f.dp.toPx() }
        // name, baseline px within the row, hinting on
        val rows = listOf(figmaBaseline to false, figmaBaseline to true, ceil(figmaBaseline) to false,
            floor(figmaBaseline) to false, (floor(figmaBaseline) + 0.5f) to false)
        drawIntoCanvas { canvas ->
            rows.forEachIndexed { i, (baseline, hinting) ->
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    isSubpixelText = true
                    this.typeface = typeface
                    textSize = with(density) { 14.sp.toPx() }
                    color = android.graphics.Color.rgb(0x71, 0x6B, 0x78)
                    if (Build.VERSION.SDK_INT >= 29) {
                        this.hinting = if (hinting) android.graphics.Paint.HINTING_ON else android.graphics.Paint.HINTING_OFF
                    }
                }
                // Canvas starts 16 dp below row 0's box (Column spacing), rows are 60 dp apart from row 0's top.
                val rowTop = rowPx * (i + 1) - with(density) { (44.dp + 16.dp).toPx() }
                canvas.nativeCanvas.drawText("Chuyến đi", x, rowTop + baseline, paint)
            }
        }
    }
}

/** DIAGNOSTIC ONLY (1V): see [CoreLabelLayout]. Same font resource, size, weight and colour as the Compose label. */
@Composable
private fun CoreFigmaLabel(binding: CoreSurfaceBinding, snapToDp: Boolean, modifier: Modifier) {
    if (binding.label.isEmpty()) return
    val context = LocalContext.current
    val style = binding.role.style()
    val fontRes = if (binding.role == CoreLabelRole.Button) R.font.inter_semibold else R.font.inter_regular
    val typeface = remember(fontRes) { context.resources.getFont(fontRes) }
    Canvas(modifier) {
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            isSubpixelText = true
            this.typeface = typeface
            textSize = style.fontSize.toPx()
            color = android.graphics.Color.argb((binding.contentColor.alpha * 255).toInt(),
                (binding.contentColor.red * 255).toInt(), (binding.contentColor.green * 255).toInt(),
                (binding.contentColor.blue * 255).toInt())
        }
        val fm = paint.fontMetrics
        val widthDp = size.width.toDp().value
        val heightDp = size.height.toDp().value
        val advanceDp = paint.measureText(binding.label).toDp().value
        val boxWidthDp = ceil(advanceDp - 1e-3f)                       // Figma auto-width box, whole dp
        val xDp = (widthDp - boxWidthDp) / 2f
        val lineDp = style.lineHeight.toDp().value
        val ascentDp = (-fm.ascent).toDp().value
        val contentDp = (fm.descent - fm.ascent).toDp().value
        val baselineExact = (heightDp - lineDp) / 2f + (lineDp - contentDp) / 2f + ascentDp
        val baselineDp = if (snapToDp) Math.round(baselineExact).toFloat() else baselineExact
        drawIntoCanvas { it.nativeCanvas.drawText(binding.label, xDp.dp.toPx(), baselineDp.dp.toPx(), paint) }
    }
}

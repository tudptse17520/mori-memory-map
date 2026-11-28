package com.mori.memorymap.designsystem

import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** App-module Core controls. Callers own state/actions and the explicit unavailable presentation.
 * API26–32, missing/invalid backdrop and incomplete ROI never render a tint-only glass substitute.
 * Default geometry is 353×52 / 104×44 dp. Text is Compose Text with sp scaling and semantics, laid out by
 * [CoreLabel]'s single rule for every label; control height grows when its measured text needs space.
 * Focus styling and chip pressed/disabled styling are absent from the inspected Core masters;
 * these controls preserve the supplied default/selected paint in those states and add only the technical keyboard
 * focus ring [coreFocusRing] around the visual outline.
 */
internal enum class MoriCoreButtonVariant { Primary, Secondary }

/**
 * Whether a tap on a Core control acts. The glass is only how it looks: a control that is shown takes the tap. Shown
 * means the material is supported or only waiting (before layout, before its source's first recording: a page just
 * opened or still sliding in). UI21 (owner: "phải bấm nhiều lần"): taps in that waiting time were dropped silently, so
 * buttons on a freshly opened page needed a second or third press. A real failure shows the caller's unavailable
 * action, which takes the tap itself.
 */
internal fun coreCanActivate(enabled: Boolean, availability: CoreAvailability): Boolean =
    enabled && (availability is CoreAvailability.Supported || availability.transient)

/**
 * Figma auto-layout text placement (masters 10:3/10:12/10:57/10:59: centred auto layout, padding 0, hug text node;
 * report 1U/1V/1Z): the text box is the advance rounded up to whole dp, centred at its exact (possibly fractional) dp
 * position, and the glyph baseline sits on a whole dp at half-leading + ascent inside the line box. Labels render as
 * linear, unhinted, sub-pixel positioned text ([TextMotion.Animated]) like Figma, so the exact origin is kept.
 * A label that wraps (large font scale / narrow width) is centred as a block, lines centred by TextAlign.Center; the
 * whole-dp rules are claimed for a single line only. Pixels in, pixels out; returns the top-left of the measured Text.
 * [lineStart]/[advance]: horizontal position of the first glyph inside the Text and the line's advance width.
 */
internal fun coreLabelOrigin(
    containerWidth: Int,
    containerHeight: Int,
    textWidth: Int,
    textHeight: Int,
    lineCount: Int,
    lineStart: Float,
    advance: Float,
    firstBaseline: Float,
    lineHeight: Float,
    idealBaselineInLine: Float,
    density: Float,
): Offset {
    if (lineCount != 1) {
        return Offset(((containerWidth - textWidth) / 2f).roundToInt().toFloat(),
            ((containerHeight - textHeight) / 2f).roundToInt().toFloat())
    }
    // 1e-3 dp guards an advance that is a whole dp up to float error from rounding up one more dp.
    val boxDp = ceil(advance / density - 1e-3f)
    val boxLeft = (containerWidth / density - boxDp) / 2f * density
    val lineTopDp = (containerHeight - lineHeight) / 2f / density
    val baselineDp = (lineTopDp + idealBaselineInLine / density).roundToInt()
    return Offset(boxLeft - lineStart, baselineDp * density - firstBaseline)
}

/** Ideal (unrounded) baseline inside one line box: half-leading + ascent from the font's float metrics. */
internal fun coreIdealBaselineInLine(lineHeight: Float, ascent: Float, descent: Float): Float =
    (lineHeight - (descent - ascent)) / 2f - ascent

/**
 * Horizontal inset (px) that keeps the corners of a text block [verticalInset] px below the top edge inside a rounded
 * outline of corner [radius] px: the block corner (inset, verticalInset) must lie inside the corner arc.
 */
internal fun coreCornerClearance(radius: Float, verticalInset: Float): Float {
    if (verticalInset >= radius) return 0f
    val dy = radius - verticalInset
    return radius - kotlin.math.sqrt(radius * radius - dy * dy)
}

/**
 * Compose Text placed by [coreLabelOrigin], at least [minHeight] tall. [minWidth] null: the label fills the bounded
 * container width (button). Otherwise it hugs the text plus the horizontal inset, never narrower than [minWidth] and
 * never wider than the constraints (chip). When the text outgrows the master (large font scale / wrapping) the
 * control keeps the master's vertical inset around the text block ([verticalInset]: 14 dp button, 12 dp chip =
 * (52 − 24) / 2, (44 − 20) / 2) and the same inset horizontally, widened when needed so the block's corners stay
 * inside the [cornerRadius] outline; the text wraps within the remaining width, centred. At 100 % the master labels
 * fit inside these insets, so master geometry is unchanged. Figma has no large-font design; this is a technical
 * accessibility rule, not an approved Figma variant.
 */
@Composable
internal fun CoreLabel(label: String, color: Color, style: TextStyle, minHeight: Dp, verticalInset: Dp,
                       cornerRadius: Dp, minWidth: Dp? = null) {
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val typeface = remember(resolver, style) {
        resolver.resolve(style.fontFamily, style.fontWeight ?: FontWeight.Normal, style.fontStyle ?: FontStyle.Normal,
            style.fontSynthesis ?: FontSynthesis.All)
    }.value as? android.graphics.Typeface
    val textSize = with(density) { style.fontSize.toPx() }
    val lineHeight = with(density) { style.lineHeight.toPx() }
    val metrics = remember(typeface, textSize) {
        android.graphics.Paint().apply { this.typeface = typeface; this.textSize = textSize }.fontMetrics
    }
    val idealBaseline = coreIdealBaselineInLine(lineHeight, metrics.ascent, metrics.descent)
    val holder = remember { arrayOfNulls<TextLayoutResult>(1) }
    Layout({
        Text(label, color = color, style = style.copy(textAlign = TextAlign.Center, textMotion = TextMotion.Animated),
            onTextLayout = { holder[0] = it })
    }) { measurables, constraints ->
        val measurable = measurables.single()
        val vInset = verticalInset.roundToPx()
        val minHeightPx = maxOf(constraints.minHeight, minHeight.roundToPx())
        val radius = cornerRadius.toPx()
        // Corner clearance depends on the height, which depends on the wrap width: settle it with intrinsics
        // (the text is measured once). Monotone, so a few rounds converge; at master size it stays at vInset.
        var inset = vInset
        if (constraints.hasBoundedWidth) {
            repeat(3) {
                val textHeight = measurable.maxIntrinsicHeight(maxOf(0, constraints.maxWidth - 2 * inset))
                val height = maxOf(minHeightPx, textHeight + 2 * vInset)
                inset = maxOf(inset, ceil(coreCornerClearance(minOf(radius, height / 2f), vInset.toFloat())).toInt())
            }
        }
        val textMax = if (constraints.hasBoundedWidth) maxOf(0, constraints.maxWidth - 2 * inset)
            else Constraints.Infinity
        val text = measurable.measure(Constraints(maxWidth = textMax, maxHeight = constraints.maxHeight))
        val width = if (minWidth == null && constraints.hasBoundedWidth) constraints.maxWidth
            else maxOf(minWidth?.roundToPx() ?: 0, text.width + 2 * inset)
                .coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = maxOf(minHeightPx, text.height + 2 * vInset)
        val result = holder[0]
        val origin = if (result == null || result.lineCount == 0) {
            Offset(((width - text.width) / 2).toFloat(), ((height - text.height) / 2).toFloat())
        } else {
            // Cursor positions give the real (unrounded) advance; line left/right report the rounded Text box.
            val start = result.getHorizontalPosition(result.getLineStart(0), true)
            val end = result.getHorizontalPosition(result.getLineEnd(0, visibleEnd = true), true)
            coreLabelOrigin(width, height, text.width, text.height, result.lineCount, minOf(start, end),
                kotlin.math.abs(end - start), result.firstBaseline, lineHeight, idealBaseline, density.density)
        }
        val x = floor(origin.x); val y = floor(origin.y)
        layout(width, height) {
            if (origin.x == x && origin.y == y) text.place(x.toInt(), y.toInt())
            // Whole pixels by placement, the remaining fraction by layer translation (sub-pixel text).
            else text.placeWithLayer(x.toInt(), y.toInt()) {
                translationX = origin.x - x
                translationY = origin.y - y
            }
        }
    }
}

/**
 * Keyboard focus indicator: a 2 dp warm (#CF4E39) ring, 2 dp outside the control's visual outline, drawn only while
 * the control has focus. The Core and Ghost masters have no focus variant; this is technical behaviour, and the
 * default / pressed / selected paints are untouched.
 */
@Composable
internal fun Modifier.coreFocusRing(interactionSource: MutableInteractionSource, cornerRadius: Dp): Modifier {
    val focused by interactionSource.collectIsFocusedAsState()
    return drawWithContent {
        drawContent()
        if (!focused) return@drawWithContent
        val stroke = CORE_FOCUS_STROKE.toPx()
        val outset = CORE_FOCUS_GAP.toPx() + stroke / 2f
        val radius = minOf(cornerRadius.toPx(), size.minDimension / 2f) + outset
        drawRoundRect(MoriColorPrimitives.warm, Offset(-outset, -outset),
            Size(size.width + 2 * outset, size.height + 2 * outset), CornerRadius(radius), style = Stroke(stroke))
    }
}

private val CORE_FOCUS_STROKE = 2.dp
private val CORE_FOCUS_GAP = 2.dp

/** Decision from the latest source/layout state; evaluated in composition and again when an action fires. */
private fun coreDecide(material: CoreGlassMaterial, backdrop: CoreBackdropHandle, placement: CorePlacement?,
                       radius: Dp, density: Density): CoreAvailability =
    CoreGlassGeometry.decide(MoriGlassQuality.sdkForGlass, material.optics, backdrop.snapshot, placement, radius, density,
        backdrop.pending)

@Composable
internal fun MoriCoreButton(
    label: String,
    onClick: () -> Unit,
    backdrop: CoreBackdropHandle,
    unavailable: @Composable BoxScope.(CoreAvailability) -> Unit,
    modifier: Modifier = Modifier,
    variant: MoriCoreButtonVariant = MoriCoreButtonVariant.Primary,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val pressed by interactionSource.collectIsPressedAsState()
    val primary = variant == MoriCoreButtonVariant.Primary
    val material = if (primary) CoreMaterials.interactive else CoreMaterials.soft
    val paint = if (primary) {
        if (pressed && enabled) CorePaints.ctaPressed else CorePaints.cta
    } else CorePaints.soft // 10:14 has the same paint/effects as 10:12.
    // The ink of the brand gradient: white on sapphire, dark on Mori+ gold (2026-11-13).
    val color = if (!enabled) MoriColorPrimitives.globalSecondaryText
        else if (primary) MoriColorPrimitives.onBrandGradient else MoriColorPrimitives.warm
    var placement by remember { mutableStateOf<CorePlacement?>(null) }
    val density = LocalDensity.current
    val availability = coreDecide(material, backdrop, placement, MoriShapes.radius16, density)
    val active = coreCanActivate(enabled, availability)
    val haptic = rememberPressHaptic()
    // UI17 I: shrinks a little while pressed (layer only) and gives the system key haptic on activation.
    // Mori+ (owner 2026-11-13: its motion differs too): a gold light passes over a main action when it appears.
    val shine = if (primary && enabled && MoriPalette.plus) Modifier.moriGlint(MoriShapes.radius16) else Modifier
    val action = modifier.width(353.dp).heightIn(min = 52.dp).guideAnchor(label)
        .then(shine)
        .moriPress(interactionSource, active)
        .coreFocusRing(interactionSource, MoriShapes.radius16)
        .clickable(interactionSource, indication = null, enabled = active, role = Role.Button, onClick = {
            if (coreCanActivate(enabled, coreDecide(material, backdrop, placement, MoriShapes.radius16, density))) {
                haptic()
                onClick()
            }
        })
    if (!enabled) {
        // Approved Disabled masters 10:7 / 10:16 are opaque, effect-free, independent of backdrop.
        Box(action.background(CoreColors.disabledSurface, RoundedCornerShape(MoriShapes.radius16)),
            contentAlignment = Alignment.Center) {
            CoreLabel(label, color, MoriTypography.button.copy(letterSpacing = 0.sp), 52.dp, 14.dp,
                MoriShapes.radius16)
        }
    } else {
        MoriCoreControlSurface(paint, material, backdrop, availability, { placement = it },
            action, unavailable, MoriShapes.radius16) {
            CoreLabel(label, color, MoriTypography.button.copy(letterSpacing = 0.sp), 52.dp, 14.dp,
                MoriShapes.radius16)
        }
    }
}

@Composable
internal fun MoriCoreChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    backdrop: CoreBackdropHandle,
    unavailable: @Composable BoxScope.(CoreAvailability) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val material = if (selected) CoreMaterials.interactive else CoreMaterials.soft
    val paint = if (selected) CorePaints.interactive else CorePaints.soft
    val color = if (selected) MoriColorPrimitives.deepWarm else MoriColorPrimitives.globalSecondaryText
    var placement by remember { mutableStateOf<CorePlacement?>(null) }
    val density = LocalDensity.current
    val availability = coreDecide(material, backdrop, placement, MoriShapes.radius999, density)
    val active = coreCanActivate(enabled, availability)
    // Reserve a 48dp interaction slot; keep the default visual capsule at exactly 104×44dp. Large text widens it
    // (CoreLabel hug rule) up to the available width, then wraps.
    Box(modifier.widthIn(min = 104.dp).heightIn(min = 48.dp).guideAnchor(label, GuideKind.Choice)
        .selectable(selected, interactionSource, indication = null, enabled = active, role = Role.Button, onClick = {
            if (coreCanActivate(enabled, coreDecide(material, backdrop, placement, MoriShapes.radius999, density))) {
                onClick()
            }
        }), contentAlignment = Alignment.Center) {
        MoriCoreControlSurface(paint, material, backdrop, availability, { placement = it },
            Modifier.widthIn(min = 104.dp).heightIn(min = 44.dp).coreFocusRing(interactionSource, MoriShapes.radius999),
            unavailable, MoriShapes.radius999) {
            CoreLabel(label, color, MoriTypography.secondary.copy(letterSpacing = 0.sp), 44.dp, 12.dp,
                MoriShapes.radius999, minWidth = 104.dp)
        }
    }
}

/**
 * Button/Ghost master 10:21 (set 10:29): text only, no surface, 353 × 52 dp, Button SemiBold 16/24 in Violet #CF4E39.
 * No backdrop and no glass, so it is available on every API level. Shares [CoreLabel] (large-font rule) and the
 * technical focus ring with the Core controls.
 */
@Composable
internal fun MoriGhostButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    // Pressed 10:23 equals Default 10:21; Disabled 10:25 adds the flat #F3F0F5 surface and Secondary text.
    val color = if (enabled) MoriColorPrimitives.warm else MoriColorPrimitives.globalSecondaryText
    val surface = if (enabled) Modifier else Modifier.background(CoreColors.disabledSurface,
        RoundedCornerShape(MoriShapes.radius16))
    Box(modifier.width(353.dp).heightIn(min = 52.dp).guideAnchor(label).then(surface)
        .moriPress(interactionSource, enabled) // UI17 I
        .coreFocusRing(interactionSource, MoriShapes.radius16)
        .clickable(interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        CoreLabel(label, color, MoriTypography.button.copy(letterSpacing = 0.sp), 52.dp, 14.dp, MoriShapes.radius16)
    }
}

/**
 * Non-interactive capsule in Mori Glass / Soft (material S:12ca71…, paint S:037bfa…), e.g. the onboarding memory
 * badge. Hugs its content. Failures compose [unavailable] instead of a tint-only substitute.
 */
@Composable
internal fun MoriCoreSoftCapsule(
    backdrop: CoreBackdropHandle,
    unavailable: @Composable BoxScope.(CoreAvailability) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    var placement by remember { mutableStateOf<CorePlacement?>(null) }
    val availability = coreDecide(CoreMaterials.soft, backdrop, placement, MoriShapes.radius999, LocalDensity.current)
    MoriCoreControlSurface(CorePaints.soft, CoreMaterials.soft, backdrop, availability, { placement = it },
        modifier, unavailable, MoriShapes.radius999, content)
}

/**
 * Glass styles of the Core masters reused by screen chrome (paint + material pairs from the Figma styles). Resolved on
 * each read, not stored in the entries: an enum entry is built once, so it would keep the palette of the first use.
 */
internal enum class CoreSurface(private val paintOf: (CorePaintSet) -> CorePaint,
    private val materialOf: (CoreMaterialSet) -> CoreGlassMaterial) {
    /** Mori Glass / Soft: round actions, year summary. */
    Soft({ it.soft }, { it.soft }),

    /** Mori Glass / Interactive with the selected paint: NavItem/Map. */
    Selected({ it.interactive }, { it.interactive }),

    /** Mori Glass / Interactive with the CTA gradient: NavItem/Camera. */
    Cta({ it.cta }, { it.interactive }),

    /** Mori Glass / Floating: map header, bottom navigation. */
    Floating({ it.floating }, { it.floating }),

    /** Mori Glass / Elevated: B.5 Create Memory rows. */
    Elevated({ it.elevated }, { it.elevated }),
    ;

    val paint: CorePaint get() = paintOf(CorePaints)
    val material: CoreGlassMaterial get() = materialOf(CoreMaterials)
}

/**
 * A Core glass surface of [surface] style and [cornerRadius] on [backdrop], hugging [content]. The same draw/compose
 * rule as the controls: material and content in the frames the draw pass draws the material, [unavailable] otherwise
 * (API 26–32, missing backdrop). Interaction (click, semantics) belongs to [modifier].
 */
@Composable
internal fun MoriCoreGlassPanel(
    surface: CoreSurface,
    backdrop: CoreBackdropHandle,
    cornerRadius: Dp,
    unavailable: @Composable BoxScope.(CoreAvailability) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    var placement by remember { mutableStateOf<CorePlacement?>(null) }
    val material = surface.material
    val density = LocalDensity.current
    // Scrolling changes only the pixels sampled by the draw pass. Recompose content only when the actual
    // supported/fallback presentation changes, rather than for every new position of an otherwise healthy card.
    val availability by remember(material, backdrop, cornerRadius, density) {
        derivedStateOf(CorePresentationPolicy) { coreDecide(material, backdrop, placement, cornerRadius, density) }
    }
    MoriCoreControlSurface(surface.paint, surface.material, backdrop, availability, { placement = it }, modifier,
        unavailable, cornerRadius, content)
}

internal object CorePresentationPolicy : SnapshotMutationPolicy<CoreAvailability> {
    override fun equivalent(a: CoreAvailability, b: CoreAvailability): Boolean =
        a is CoreAvailability.Supported && b is CoreAvailability.Supported || a == b
}

/**
 * Non-interactive round badge in Mori Glass / Interactive (material S:caa042…) with the Success 42:1306 paint: 24 %
 * solid in the glass layer, then the node's radial rim, drawn under [content] (Figma: 2nd fill, below the inner
 * shadows; here above them, the closest the existing renderer allows without a new paint type). Hugs its content.
 */
@Composable
internal fun MoriCoreInteractiveBadge(
    backdrop: CoreBackdropHandle,
    unavailable: @Composable BoxScope.(CoreAvailability) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    var placement by remember { mutableStateOf<CorePlacement?>(null) }
    val availability =
        coreDecide(CoreMaterials.interactive, backdrop, placement, MoriShapes.radius999, LocalDensity.current)
    MoriCoreControlSurface(CorePaints.successBadge, CoreMaterials.interactive, backdrop, availability,
        { placement = it }, modifier, unavailable, MoriShapes.radius999) {
        Box(Modifier.drawBehind { drawCircle(SuccessRim) }) { content() }
    }
}

/** Success 42:1306 radial fill: centre → rim, radius = half the badge (gradientTransform 3.6 × r 10 on 72). */
private val SuccessRim get() = if (MoriPalette.dark) SuccessRimDark else SuccessRimLight

private val SuccessRimLight = Brush.radialGradient(
    0f to Color(0xFFFFF0E5).copy(alpha = 0.18f),
    0.76f to Color(0xFFFFD9C7).copy(alpha = 0.12f),
    0.94f to Color.White.copy(alpha = 0.20f),
    1f to Color.White.copy(alpha = 0.90f),
)

/** UI20 4a: the same rim on dark glass, a quieter white so the badge does not glare. */
private val SuccessRimDark = Brush.radialGradient(
    0f to Color(0xFF4A3028).copy(alpha = 0.18f),
    0.76f to Color(0xFF5A3A2C).copy(alpha = 0.12f),
    0.94f to Color.White.copy(alpha = 0.10f),
    1f to Color.White.copy(alpha = 0.45f),
)

/** Input/Text Field 10:45 and Input/Password 10:49 border (`--mori-glass-border` rgba(255, 250, 243, 0.68)). */
internal val CoreFieldBorder get() = themed(Color(0xADFFFAF3), Color(0x33FFFFFF))

/**
 * Input surface of Input/Text Field 10:45 / Input/Password 10:49: Soft glass, radius 16, 1 dp glass border, at least
 * 56 dp tall. Unlike the controls, the content (a text field) is **always** composed: swapping it for the unavailable
 * slot would destroy the editor and drop focus / IME while the user types. Only the material follows availability;
 * when glass is unavailable (API 26–32, missing backdrop) the field shows its border and content without any material
 * — the explicit unavailable presentation, never a tint-only substitute. [isError] turns the border Violet; the
 * technical focus ring marks keyboard / text focus (Figma has no focus or error variant for inputs).
 */
@Composable
internal fun MoriCoreSoftField(
    backdrop: CoreBackdropHandle,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    var placement by remember { mutableStateOf<CorePlacement?>(null) }
    val availability = coreDecide(CoreMaterials.soft, backdrop, placement, MoriShapes.radius16, LocalDensity.current)
    val shape = RoundedCornerShape(MoriShapes.radius16)
    MoriCoreGlassSurface(CorePaints.soft, CoreMaterials.soft, MoriShapes.radius16, backdrop, { placement = it },
        modifier.heightIn(min = 56.dp).coreFocusRing(interactionSource, MoriShapes.radius16)
            .border(1.dp, if (isError) MoriColorPrimitives.warm else CoreFieldBorder, shape),
        drawGlass = availability is CoreAvailability.Supported || availability.transient, content = content)
}

/**
 * Engineering fallback, not an approved design: when a Core button's glass is permanently unavailable (API 26–32,
 * invalid backdrop) the button withholds its material and its action. Screens whose flow would otherwise be blocked put
 * this in the button's unavailable slot: a plain labelled target with the same action. Transient states never show it.
 */
@Composable
internal fun BoxScope.CoreUnavailableAction(label: String, color: Color, onClick: () -> Unit, enabled: Boolean = true) {
    Box(Modifier.matchParentSize().clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(label, color = color, style = MoriTypography.button)
    }
}

@Composable
private fun MoriCoreControlSurface(
    paint: CorePaint,
    material: CoreGlassMaterial,
    backdrop: CoreBackdropHandle,
    availability: CoreAvailability,
    onPlaced: (CorePlacement) -> Unit,
    modifier: Modifier,
    unavailable: @Composable BoxScope.(CoreAvailability) -> Unit,
    cornerRadius: Dp,
    content: @Composable BoxScope.() -> Unit,
) {
    // Healthy or transient (pre-layout / pre-first-recording): compose the content, drawn only in frames whose draw
    // pass draws the material. Failures: compose the unavailable slot and withhold the material in the same frame.
    val showContent = availability is CoreAvailability.Supported || availability.transient
    MoriCoreGlassSurface(paint, material, cornerRadius, backdrop, onPlaced, modifier,
        drawGlass = showContent, gateContent = showContent) {
        if (showContent) content() else unavailable(availability)
    }
}

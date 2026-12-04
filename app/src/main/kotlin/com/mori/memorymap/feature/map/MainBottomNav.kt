package com.mori.memorymap.feature.map

import com.mori.memorymap.designsystem.animatorScale
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.PI
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.getValue
import kotlin.math.abs
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.drawBehind
import android.view.HapticFeedbackConstants
import androidx.compose.ui.graphics.Color
import com.mori.memorymap.designsystem.MoriIcons
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInRoot
import com.mori.memorymap.feature.onboarding.TourTarget
import com.mori.memorymap.feature.onboarding.tourTarget
import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.designsystem.moriPress
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.*
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.*
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/** The middle slot opens Camera and indicates the current screen while it is open. */
enum class MainTab { Map, Timeline, Capture, Friends, Profile }

internal val NavTop = 12.dp
internal val NavBottom = 28.dp
private val NavIconRowHeight = 56.dp
private val NavContentPadding = 6.dp

/**
 * Gap between the indicator and its slot on each side, and the capsule's own side padding (UI17 B4): together they put
 * the indicator [NavContentPadding] from the capsule's ends, the same as above and below, so the indicator's end arcs
 * are concentric with the capsule's (before: 8 + 3 = 11 dp at the ends against 6 dp vertically).
 */
internal val NavIndicatorGap = 3.dp
internal val NavSideInset = NavContentPadding - NavIndicatorGap
internal val NavCapsuleHeight = NavIconRowHeight + NavContentPadding * 2
internal val NavIndicatorHeight = NavIconRowHeight
internal val NavEndInset = NavSideInset + NavIndicatorGap
private val NavCapsuleShape = RoundedCornerShape(percent = 50)

/** Animation continuity only; selected destination still comes exclusively from each screen's route. */
internal class BottomNavMotion {
    val slot = Animatable(0f)
    val emphasis = List(5) { Animatable(0f) }
    var initialized = false
    /** Mori+: the gold burst where the indicator lands (0…1, once per move). */
    val arrival = Animatable(1f)
}
private val LocalBottomNavMotion = staticCompositionLocalOf<BottomNavMotion?> { null }

/** Lives above AnimatedContent so incoming/outgoing bars share the same uninterrupted spring. */
@Composable
internal fun ProvideBottomNavMotion(content: @Composable () -> Unit) {
    val motion = remember { BottomNavMotion() }
    CompositionLocalProvider(LocalBottomNavMotion provides motion, content = content)
}

/** Same measured reservation used by the map summary and scroll content; includes system gesture/three-button inset. */
@Composable
internal fun fullMainBottomNavHeight(): Dp {
    val navInset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    return NavTop + (NavIconRowHeight + NavContentPadding * 2) + maxOf(NavBottom, navInset)
}

@Composable
internal fun mainBottomNavHeight(): Dp {
    return bottomNavHeightState().value
}

@Composable
internal fun bottomNavHeightState(): State<Dp> {
    val full = fullMainBottomNavHeight()
    val progress = LocalBottomNavProgress.current
    val tucked = tuckedNavHeight()
    return remember(full, tucked, progress) {
        derivedStateOf { tucked + (full - tucked) * (progress?.value ?: 1f) }
    }
}

/** Reserve the moving dock's space in layout, without rebuilding the screen on each animation frame. */
@Composable
internal fun Modifier.reserveBottomNavSpace(extra: Dp = 0.dp): Modifier {
    val height = bottomNavHeightState()
    return layout { measurable, constraints ->
        val bottom = (height.value + extra).roundToPx().coerceIn(0, constraints.maxHeight)
        val child = measurable.measure(constraints.offset(vertical = -bottom))
        layout(child.width, child.height + bottom) { child.placeRelative(0, 0) }
    }
}

@Composable
private fun tuckedNavHeight(): Dp {
    val inset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    return maxOf(inset, 8.dp) + 44.dp
}

/** Owner-authorized redesign: one moving capsule, equal stable hit regions, floating existing Mori glass. */
@Composable
internal fun MainBottomNav(selected: MainTab, onSelect: (MainTab) -> Unit) {
    val nav = LocalBottomNavVisibility.current
    val progress = LocalBottomNavProgress.current
    if (nav == null || progress == null) {
        BottomNavCapsule(selected, onSelect)
        return
    }
    val showBar by remember(progress) { derivedStateOf { progress.value > .08f } }
    val tucked = tuckedNavHeight()
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * 60.dp.toPx()
        }) { BottomNavCapsule(selected, onSelect, interactive = showBar) }

        val label = stringResource(R.string.nav_reveal)
        val reveal = if (showBar) Modifier.clearAndSetSemantics {} else Modifier
            .clickable(role = Role.Button, onClick = nav::reveal).semantics { contentDescription = label }
        Box(Modifier.padding(bottom = tucked - 44.dp).size(width = 76.dp, height = 44.dp)
            .graphicsLayer { alpha = (1f - progress.value * 4f).coerceAtLeast(0f) }
            .clip(RoundedCornerShape(22.dp)).then(reveal), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 38.dp, height = 12.dp).background(MoriColorPrimitives.cream, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 24.dp, height = 3.dp).background(MoriColorPrimitives.globalSecondaryText, RoundedCornerShape(2.dp)))
            }
        }
    }
}

@Composable
private fun BottomNavCapsule(selected: MainTab, onSelect: (MainTab) -> Unit,
    interactive: Boolean = true) {
    val badges = LocalNavBadges.current
    val navInset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val localMotion = remember { BottomNavMotion() }
    val motion = LocalBottomNavMotion.current ?: localMotion
    // UI17 G: the camera now shows the bar too; its indicator sits under the camera slot.
    val slot = selected.ordinal
    // A kept tab shown again moves the shared indicator to its own slot (its bar stayed composed while hidden).
    val shown = tabShown()
    val moving = animatorScale() != 0f
    LaunchedEffect(slot, shown) {
        if (!shown) return@LaunchedEffect
        if (!motion.initialized) {
            motion.slot.snapTo(slot.toFloat())
            motion.emphasis.forEachIndexed { index, value -> value.snapTo(if (index == slot) 1f else 0f) }
            motion.initialized = true
        } else coroutineScope {
            launch {
                if (motion.slot.value == slot.toFloat()) return@launch
                motion.slot.animateTo(slot.toFloat(), spring(dampingRatio = 0.86f, stiffness = 420f))
                // Mori+: a small gold burst where it lands (drawn only with Mori+, once).
                if (com.mori.memorymap.designsystem.MoriPalette.plus && moving) {
                    motion.arrival.snapTo(0f)
                    motion.arrival.animateTo(1f, tween(620))
                }
            }
            motion.emphasis.forEachIndexed { index, value ->
                // Owner request 2026-11-04 (motion): the chosen icon pops with a small bounce (exyte "droplet"
                // idea, native spring); the one left settles without bounce. Animator scale 0: instant.
                launch {
                    value.animateTo(if (index == slot) 1f else 0f,
                        if (index == slot) spring(dampingRatio = 0.45f, stiffness = 520f) else tween(160))
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 560.dp).padding(start = 12.dp, end = 12.dp, top = NavTop,
        bottom = maxOf(NavBottom, navInset))) {
        val content: @Composable BoxScope.() -> Unit = {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = NavSideInset)) {
                val itemHeight = NavIconRowHeight + NavContentPadding * 2
                val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
                val edges = remember(widthPx) { navSlotEdges(widthPx) }
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                val capsule: @Composable BoxScope.() -> Unit = {}
                val targetWidth = with(LocalDensity.current) { edges.zipWithNext { a, b -> b - a }.min().toDp() }
                val indicator = Modifier.align(AbsoluteAlignment.TopLeft).width(targetWidth - NavIndicatorGap * 2)
                    .height(NavIconRowHeight).absoluteOffset {
                        val value = motion.slot.value.coerceIn(0f, 4f)
                        val low = value.toInt(); val high = (low + 1).coerceAtMost(4)
                        fun center(index: Int) = (edges[index] + edges[index + 1]) / 2f
                        val logicalCenter = center(low) + (center(high) - center(low)) * (value - low)
                        val physicalCenter = if (rtl) widthPx - logicalCenter else logicalCenter
                        IntOffset((physicalCenter - (targetWidth - NavIndicatorGap * 2).toPx() / 2).roundToInt(), NavContentPadding.roundToPx())
                    }
                    // Owner request 2026-11-12 (a smoother bar): the indicator stretches with its speed like a drop of
                    // water and settles round when it arrives; read in the layer only.
                    .graphicsLayer {
                        val stretch = (abs(motion.slot.velocity) * STRETCH_PER_SLOT).coerceAtMost(MAX_STRETCH)
                        scaleX = 1f + stretch
                        scaleY = 1f - stretch * 0.35f
                    }
                    // Mori+ (owner 2026-11-13): a gold comet trail while it moves, and a burst of gold stars where it
                    // lands; nothing is drawn at rest or without Mori+ (draw phase only).
                    .drawBehind {
                        if (!com.mori.memorymap.designsystem.MoriPalette.plus) return@drawBehind
                        val v = motion.slot.velocity
                        val speed = (abs(v) / 8f).coerceIn(0f, 1f)
                        if (speed > 0.02f) {
                            val dir = if ((v > 0) != rtl) -1f else 1f
                            val trail = size.width * (0.6f + 1.4f * speed)
                            val start = if (dir < 0) -trail else size.width
                            drawRoundRect(Brush.horizontalGradient(
                                if (dir < 0) listOf(Color.Transparent, PlusTrail.copy(alpha = 0.55f * speed))
                                else listOf(PlusTrail.copy(alpha = 0.55f * speed), Color.Transparent),
                                startX = start, endX = start + trail),
                                Offset(start, size.height * 0.18f), Size(trail, size.height * 0.64f), CornerRadius(size.height))
                        }
                        val a = motion.arrival.value
                        if (a > 0f && a < 1f) {
                            val fade = 1f - a
                            drawCircle(PlusTrail.copy(alpha = 0.45f * fade), size.minDimension * (0.5f + 0.5f * a), center,
                                style = Stroke(2.dp.toPx() * fade + 0.5f))
                            for (k in 0 until 6) {
                                val ang = (k * 60f + 15f) * PI.toFloat() / 180f
                                val p = center + Offset(cos(ang), sin(ang)) * (size.width * 0.45f * (0.4f + 0.6f * a))
                                drawCircle(PlusSpark.copy(alpha = fade), 2.2f.dp.toPx() * (0.6f + 0.4f * fade), p)
                            }
                        }
                    }.navBounds("indicator", slot)
                if (selected != MainTab.Capture) NavGlass(true, indicator, capsule)
                EqualNavSlots(Modifier.fillMaxWidth().selectableGroup()) {
                    NavItem(MoriIcons.MapPin, MoriIcons.MapPinFill, R.string.nav_map, selected == MainTab.Map, itemHeight, 0,
                        { motion.emphasis[0].value }, badges.forTab(MainTab.Map), interactive) { onSelect(MainTab.Map) }
                    NavItem(MoriIcons.Clock, MoriIcons.ClockFill, R.string.nav_timeline, selected == MainTab.Timeline, itemHeight, 1,
                        { motion.emphasis[1].value }, badges.forTab(MainTab.Timeline), interactive) { onSelect(MainTab.Timeline) }
                    Column(Modifier.height(itemHeight).navBounds("slot", 2).padding(vertical = NavContentPadding)) {
                        Box(Modifier.fillMaxWidth().height(NavIconRowHeight), contentAlignment = Alignment.Center) {
                            if (selected == MainTab.Capture) {
                                CameraHome(interactive) { onSelect(MainTab.Map) }
                            } else {
                                val badge = badges.forTab(MainTab.Capture)
                                CameraItem(badge, interactive) { onSelect(MainTab.Capture) }
                                Box(Modifier.size(56.dp)) {
                                    NavBadgeView(badge, Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp))
                                }
                            }
                        }
                    }
                    NavItem(MoriIcons.Friends, MoriIcons.FriendsFill, R.string.nav_friends, selected == MainTab.Friends, itemHeight, 3,
                        { motion.emphasis[3].value }, badges.forTab(MainTab.Friends), interactive) { onSelect(MainTab.Friends) }
                    NavItem(MoriIcons.Profile, MoriIcons.ProfileFill, R.string.nav_profile, selected == MainTab.Profile, itemHeight, 4,
                        { motion.emphasis[4].value }, badges.forTab(MainTab.Profile), interactive) { onSelect(MainTab.Profile) }
                }
            }
        }
        NavGlass(false, Modifier.fillMaxWidth(), content)
    }
}

@Composable
private fun CameraHome(interactive: Boolean, onClick: () -> Unit) {
    val studio = com.mori.memorymap.feature.capture.studioStyle()
    val label = stringResource(R.string.camera_home)
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    val ink = studio?.let { Color(it.accent) } ?: MoriColorPrimitives.deepWarm
    val shape = RoundedCornerShape(19.dp)
    val pulse = remember { Animatable(0f) }
    val motion = animatorScale() != 0f
    LaunchedEffect(motion, interactive) {
        if (motion && interactive) {
            pulse.snapTo(1f)
            pulse.animateTo(0f, MoriMotion.soft())
        }
    }
    val input = if (!interactive) Modifier.clearAndSetSemantics {} else Modifier
        .clickable(interaction, indication = null, role = Role.Button) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        }.clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { onClick(); true } }
    Box(Modifier.size(48.dp).guideAnchor(R.string.camera_home, R.string.guide_camera_home).moriPress(interaction)
        .clip(shape).background(ink.copy(alpha = .10f)).border(1.dp, ink.copy(alpha = .26f), shape).then(input),
        contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.mori_nav_home), null, Modifier.size(29.dp).graphicsLayer {
            translationY = 3.dp.toPx() * pulse.value
            scaleX = 1f - .12f * pulse.value
            scaleY = scaleX
        }, colorFilter = ColorFilter.tint(ink))
    }
}

@Composable
private fun NavItem(icon: ImageVector, fill: ImageVector, @StringRes label: Int, selected: Boolean, height: Dp, index: Int,
    emphasis: () -> Float, badge: NavBadge?, interactive: Boolean, onClick: () -> Unit) {
    val description = listOfNotNull(stringResource(label), badge?.description).joinToString(", ")
    val view = LocalView.current
    // The icon answers the finger at once (it sinks with a quick spring) and a light tick confirms a new tab.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.84f else 1f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "navPress")
    val outline = rememberVectorPainter(icon)
    val solid = rememberVectorPainter(fill)
    val choose = {
        if (!selected) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        }
    }
    val tourTarget = when (index) {
        0 -> TourTarget.Map
        1 -> TourTarget.Timeline
        3 -> TourTarget.Friends
        else -> TourTarget.Profile
    }
    val input = if (!interactive) Modifier.clearAndSetSemantics {} else Modifier
        .selectable(selected, interactionSource = interaction, indication = null, role = Role.Tab, onClick = choose)
        .clearAndSetSemantics {
            contentDescription = description
            role = Role.Tab
            this.selected = selected
            onClick { choose(); true }
        }
    Box(Modifier.height(height).navBounds("slot", index).tourTarget(tourTarget).then(input)
        .padding(vertical = NavContentPadding), contentAlignment = Alignment.Center) {
        // Owner request 2026-11-11: modern line icons (MoriIcons). The selected tab fills its shape softly in the warm
        // colour behind the outline; both follow the indicator's emphasis, drawn in the layer only.
        // Colours are worked out while drawing (owner 2026-11-12, smoothness): a switch no longer recomposes the five
        // icons on every frame of the indicator's spring.
        Box(Modifier.size(26.dp).navBounds("icon", index).graphicsLayer {
            scaleX = (1f + .08f * emphasis()) * press; scaleY = scaleX
        }.drawBehind {
            val e = emphasis().coerceIn(0f, 1f)
            if (e > 0f) with(solid) { draw(size, alpha = .22f * e, colorFilter = ColorFilter.tint(MoriColorPrimitives.warm)) }
            with(outline) {
                draw(size, colorFilter = ColorFilter.tint(lerp(MoriColorPrimitives.globalSecondaryText, MoriColorPrimitives.deepWarm, e)))
            }
        })
        Box(Modifier.size(34.dp).align(Alignment.Center)) {
            NavBadgeView(badge, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-5).dp))
        }
    }
}

/** How much the moving indicator stretches per slot per second of speed, and at most. */
private const val STRETCH_PER_SLOT = 0.05f
private const val MAX_STRETCH = 0.28f

/** The camera glyph on the warm button: the near-white of the Figma export (#F4EEEC). */
private val CameraGlyph = Color(0xFFF6F0EC)

@Composable
private fun CameraItem(badge: NavBadge?, interactive: Boolean, onClick: () -> Unit) {
    val studio = com.mori.memorymap.feature.capture.studioStyle()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) .88f else 1f,
        spring(dampingRatio = .62f, stiffness = 740f), label = "cameraPress")
    val glint = remember { Animatable(0f) }
    val motion = animatorScale() != 0f
    val visible = interactive && tabShown()
    LaunchedEffect(pressed, motion, visible) {
        glint.snapTo(0f)
        if (!pressed && motion && visible) {
            delay(1_900)
            glint.animateTo(1f, tween(780, easing = MoriMotion.EmphasizedDecelerate))
        }
    }
    val lensFx = Modifier.drawWithContent {
        drawContent()
        val time = glint.value
        if (time > 0f && time < 1f) {
            val glow = sin(time * PI).toFloat().coerceIn(0f, 1f)
            val point = Offset(size.width * (.25f + time * .54f), size.height * (.46f - time * .22f))
            drawCircle(Color.White.copy(alpha = glow * .22f), 4.dp.toPx() * glow, point)
            drawCircle(Color.White.copy(alpha = glow * .89f), 1.7.dp.toPx() * glow, point)
        }
    }
    val description = listOfNotNull(stringResource(R.string.nav_capture), badge?.description).joinToString(", ")
    val shape = RoundedCornerShape(20.dp)
    val input = if (!interactive) Modifier.clearAndSetSemantics {} else Modifier
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            }
    val button = Modifier.size(56.dp).navBounds("camera", 2).tourTarget(TourTarget.Camera).then(input)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .shadow(4.dp, shape, ambientColor = MoriColorPrimitives.shadow.copy(alpha = .12f),
                spotColor = MoriColorPrimitives.shadow.copy(alpha = .12f))
    if (studio == null) {
        val high = MoriColorPrimitives.warm
        val low = lerp(MoriColorPrimitives.deepWarm, Color.Black, .25f)
        Box(button.clip(shape).background(Brush.linearGradient(listOf(high, low)))
            .border(1.dp, Color.White.copy(alpha = .38f), shape), contentAlignment = Alignment.Center) {
            Image(rememberVectorPainter(MoriIcons.Camera), null, Modifier.size(28.dp).then(lensFx), colorFilter = ColorFilter.tint(CameraGlyph))
        }
    } else {
        Box(button.clip(shape).background(Brush.linearGradient(listOf(
            lerp(Color.Black, Color(studio.top), .69f), lerp(Color.Black, Color(studio.bottom), .58f))))
            .border(1.dp, Color(studio.accent).copy(alpha = .76f), shape), contentAlignment = Alignment.Center) {
            com.mori.memorymap.feature.capture.StudioIconArt(studio, Modifier.size(30.dp).then(lensFx))
        }
    }
}


/** All pixel remainders come from shared boundaries, not Row weight rounding plus a separate float formula. */
@Composable
private fun EqualNavSlots(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { children, constraints ->
        check(children.size == 5)
        val edges = navSlotEdges(constraints.maxWidth)
        val items = children.mapIndexed { index, child ->
            val width = edges[index + 1] - edges[index]
            child.measure(constraints.copy(minWidth = width, maxWidth = width, minHeight = 0))
        }
        layout(constraints.maxWidth, items.maxOf { it.height }) {
            items.forEachIndexed { index, item -> item.placeRelative(edges[index], 0) }
        }
    }
}

@Composable
private fun Modifier.navBounds(kind: String, index: Int): Modifier {
    val observer = LocalNavBoundsObserver.current ?: return this
    return onGloballyPositioned { observer(NavMeasuredBounds(kind, index, it.boundsInRoot())) }
}

/** Match the dock's frosted paint from first to last frame, including when the map is still rendering new tiles. */
@Composable
private fun NavGlass(selected: Boolean, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val fill = if (selected) MoriColorPrimitives.softWarm.copy(alpha = .57f)
        else MoriColorPrimitives.cream.copy(alpha = .83f)
    val sheen = MoriColorPrimitives.white
    Box(modifier
        .then(if (!selected) Modifier.shadow(4.dp, NavCapsuleShape, clip = false,
            ambientColor = MoriColorPrimitives.shadow.copy(alpha = .10f),
            spotColor = MoriColorPrimitives.shadow.copy(alpha = .10f)) else Modifier)
        .clip(NavCapsuleShape)
        .background(fill)
        .background(Brush.verticalGradient(listOf(sheen.copy(alpha = if (MoriPalette.dark) .07f else .32f), Color.Transparent)))
        .border(1.dp, Brush.verticalGradient(listOf(sheen.copy(alpha = .60f), sheen.copy(alpha = .12f))), NavCapsuleShape),
        content = content)
}

/** Mori+ motion on the bar (2026-11-13): a warm gold trail and pale gold sparks. */
private val PlusTrail = Color(0xFFE8B04A)
private val PlusSpark = Color(0xFFFFF1C9)

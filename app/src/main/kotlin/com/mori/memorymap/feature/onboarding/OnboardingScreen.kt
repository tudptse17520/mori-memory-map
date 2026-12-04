package com.mori.memorymap.feature.onboarding

import com.mori.memorymap.designsystem.MoriShapes
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriGlint
import com.mori.memorymap.designsystem.moriFloat
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.designsystem.MoriEntranceHost
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreSoftCapsule
import com.mori.memorymap.designsystem.MoriGhostButton
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import kotlin.math.roundToInt
import com.mori.memorymap.designsystem.themed

/** Per-page content of A.2 32:48 / A.3 32:85 / A.4 32:122; layout and assets are otherwise shared. */
internal data class OnboardingPageContent(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    @param:StringRes val badge: Int,
    @param:StringRes val primary: Int,
    @param:StringRes val secondary: Int,
    @param:DrawableRes val photoA: Int,
    @param:DrawableRes val photoB: Int,
)

internal val OnboardingPages = listOf(
    OnboardingPageContent(R.string.onboarding_title_1, R.string.onboarding_body_1, R.string.onboarding_badge_1,
        R.string.onboarding_continue, R.string.onboarding_skip, R.drawable.onboarding_photo_friends,
        R.drawable.onboarding_photo_concert),
    OnboardingPageContent(R.string.onboarding_title_2, R.string.onboarding_body_2, R.string.onboarding_badge_2,
        R.string.onboarding_continue, R.string.onboarding_skip, R.drawable.onboarding_photo_beach,
        R.drawable.onboarding_photo_food),
    OnboardingPageContent(R.string.onboarding_title_3, R.string.onboarding_body_3, R.string.onboarding_badge_3,
        R.string.onboarding_start, R.string.login_to_register, R.drawable.onboarding_photo_cafe,
        R.drawable.onboarding_photo_university),
)

/**
 * Memory illustration 32:53 geometry in its 393 × 360 frame (Figma values; photos as rotated-box centres).
 * Rotation is Figma's −7° / +8°, i.e. 7° clockwise / 8° counter-clockwise on screen.
 */
private object Illustration {
    const val WIDTH = 393f
    const val HEIGHT = 360f
    const val MAP_HEIGHT = 600f

    class Photo(val cx: Float, val cy: Float, val width: Float, val height: Float, val rotation: Float)

    // Photo/friends: rotated box (8.19, 44) 210.432 × 240.906; Photo/concert: (213, 123.4) 171.054 × 194.885.
    val photoA = Photo(8.19f + 210.432f / 2f, 44f + 240.906f / 2f, 185f, 220f, 7f)
    val photoB = Photo(213f + 171.054f / 2f, 123.4f + 194.885f / 2f, 148f, 176f, -8f)
    const val PHOTO_STROKE = 6f
    const val PHOTO_RADIUS = 20f
    const val BADGE_X = 90f
    const val BADGE_Y = 294f

    /** Map/Canvas 11:9 labels: (x, y) inside the 393 × 600 instance. */
    val labels = listOf(
        Triple(R.string.map_label_park, 35f, 216.9f),
        Triple(R.string.map_label_thu_duc, 127f, 253.52f),
        Triple(R.string.map_label_river, 246f, 323.94f),
        Triple(R.string.map_label_thao_dien, 48f, 397.89f),
        Triple(R.string.map_label_city, 116f, 497.18f),
    )
}

/** Figma frame: illustration 360 below the status bar, content padding 20, actions 40 above the frame bottom. */
private val ContentPadding = 20.dp
private val ActionsBottom = 40.dp
private val MinGap = 16.dp
private val MinIllustration = 200.dp

/**
 * A.2–A.4 onboarding pages. One backdrop source (frame background + illustration art) feeds both glass elements: the
 * memory badge (Soft) and the CTA (Interactive). Layout: the illustration takes 360 dp (scaled to the width) when the
 * screen has room and shrinks to [MinIllustration] on short screens; the actions stay pinned to the bottom; when
 * content still does not fit (large font scale) the whole page scrolls, so no CTA is hidden. Page changes follow the
 * shared SMART_ANIMATE rule: unchanged layers stay, changed images and texts cross-fade, the progress dot morphs.
 */
@Composable
internal fun OnboardingScreen(page: Int, onEvent: (OnboardingEvent) -> Unit, modifier: Modifier = Modifier,
    firstAccount: Boolean = false) {
    val backdrop = rememberCoreBackdrop()
    val statusBars = WindowInsets.statusBars
    val navigationBars = WindowInsets.navigationBars
    val content = OnboardingPages[page].let { if (firstAccount) it.copy(secondary = R.string.onboarding_skip) else it }
    MoriEntranceHost {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewport = constraints.maxHeight
        SubcomposeLayout(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { constraints ->
            val width = constraints.maxWidth
            val top = statusBars.getTop(this)
            val bottomGap = maxOf(ActionsBottom.roundToPx(), navigationBars.getBottom(this) + 8.dp.roundToPx())
            val loose = Constraints(maxWidth = width)
            val text = subcompose(Slot.Content) { PageText(page) }.single().measure(loose)
            val actions = subcompose(Slot.Actions) {
                PageActions(page, content, backdrop, onEvent)
            }.single().measure(Constraints(maxWidth = maxOf(0, width - 2 * ContentPadding.roundToPx())))
            // Reserve the tallest page text so the illustration keeps one height across pages (no jump on short
            // screens); these copies are measured only, never placed, and carry no semantics.
            val tallestText = OnboardingPages.indices.maxOf { index ->
                subcompose(index) { Box(Modifier.clearAndSetSemantics {}) { PageText(index) } }
                    .single().measure(loose).height
            }
            val fullIllustration = (Illustration.HEIGHT * width / Illustration.WIDTH).roundToInt()
            val room = viewport - top - tallestText - MinGap.roundToPx() - actions.height - bottomGap
            val illustration = room.coerceIn(minOf(MinIllustration.roundToPx(), fullIllustration), fullIllustration)
            val textTop = top + illustration
            val actionsTop = maxOf(textTop + text.height + MinGap.roundToPx(), viewport - bottomGap - actions.height)
            val height = maxOf(viewport, actionsTop + actions.height + bottomGap)
            val scale = minOf(width / Illustration.WIDTH, illustration / Illustration.HEIGHT) / density
            val artLeft = (width - Illustration.WIDTH * scale * density) / 2f
            val art = subcompose(Slot.Art) {
                Box(Modifier.fillMaxSize().coreBackdropSource(backdrop, page).auroraBackground(animate = false)) {
                    Box(Modifier.offset { IntOffset(0, top) }.fillMaxWidth().height(illustration.toDp()).clipToBounds()) {
                        IllustrationArt(page, scale, artLeft)
                    }
                }
            }.single().measure(Constraints.fixed(width, height))
            val badge = subcompose(Slot.Badge) {
                MemoryBadge(content.badge, backdrop)
            }.single().measure(Constraints(maxWidth = maxOf(0, width - 2 * ContentPadding.roundToPx())))
            val badgeX = (artLeft + Illustration.BADGE_X * scale * density).roundToInt()
                .coerceIn(ContentPadding.roundToPx(), maxOf(ContentPadding.roundToPx(),
                    width - ContentPadding.roundToPx() - badge.width))
            // A badge grown by large text moves up so it stays inside the illustration frame (never over the dots).
            val badgeY = minOf(top + (Illustration.BADGE_Y * scale * density).roundToInt(),
                top + illustration - badge.height - 4.dp.roundToPx())
            layout(width, height) {
                art.place(0, 0)
                badge.place(badgeX, badgeY)
                text.place(0, textTop)
                actions.place(ContentPadding.roundToPx(), actionsTop)
            }
        }
    }
    }
}

private enum class Slot { Art, Badge, Content, Actions }

/** Map, then the two photos, in design units × [scale] dp, horizontally centred by [left] px. Decorative. */
@Composable
private fun IllustrationArt(page: Int, scale: Float, left: Float) {
    val content = OnboardingPages[page]
    val density = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        // The map always covers the full width, even when the photos are scaled down to fit a short frame.
        val mapScale = maxOf(constraints.maxWidth / density / Illustration.WIDTH, scale)
        val mapLeft = (constraints.maxWidth - Illustration.WIDTH * mapScale * density) / 2f
        val parallax by animateFloatAsState(page * -MAP_PARALLAX_DP, MoriMotion.soft(), label = "mapParallax")
        AbsoluteBox {
            MapCanvas(mapScale, Modifier.offset { IntOffset(mapLeft.roundToInt(), 0) }.graphicsLayer { translationX = parallax * density })
            TossedPhoto(page, content.photoA, Modifier.photo(Illustration.photoA, scale, left, density)
                .moriEntrance(EntranceStyle.Drop).moriFloat(0f), scale, fromEnd = true)
            TossedPhoto(page, content.photoB, Modifier.photo(Illustration.photoB, scale, left, density)
                .moriEntrance(EntranceStyle.Drop).moriFloat(2.4f), scale, fromEnd = false)
        }
    }
}

/** How far (dp) the map behind the photos slides with each page: a little depth while the photos change. */
private const val MAP_PARALLAX_DP = 18f
private const val TOSS_DEGREES = 14f

/**
 * One photo of the illustration. On a page change the old print is flicked away and the new one is tossed onto the
 * table: it lands from the side the pages move from, a little larger and turned, and settles with a spring.
 */
@Composable
private fun TossedPhoto(page: Int, @DrawableRes image: Int, modifier: Modifier, scale: Float, fromEnd: Boolean) {
    AnimatedContent(page to image, modifier, transitionSpec = {
        val forward = targetState.first >= initialState.first
        val side = if (forward == fromEnd) 1 else -1
        (fadeIn(MoriMotion.smartAnimate()) + scaleIn(MoriMotion.soft(), initialScale = 1.18f) +
            slideInHorizontally(MoriMotion.soft()) { side * it / 3 })
            .togetherWith(fadeOut(MoriMotion.smartAnimate()) + scaleOut(MoriMotion.smartAnimate(), targetScale = 0.86f) +
                slideOutHorizontally(MoriMotion.smartAnimate()) { -side * it / 4 })
    }, label = "photo") { (_, shown) ->
        val turn by transition.animateFloat({ MoriMotion.soft() }, label = "photoTurn") { state ->
            when (state) {
                EnterExitState.PreEnter -> if (fromEnd) TOSS_DEGREES else -TOSS_DEGREES
                EnterExitState.Visible -> 0f
                EnterExitState.PostExit -> if (fromEnd) -TOSS_DEGREES else TOSS_DEGREES
            }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn }) { PhotoFrame(shown, scale) }
    }
}

/** Children measured unconstrained and placed at the origin; each positions itself with an offset. */
@Composable
private fun AbsoluteBox(content: @Composable () -> Unit) {
    Layout(content) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, constraints.maxHeight) { placeables.forEach { it.place(0, 0) } }
    }
}

private fun Modifier.photo(photo: Illustration.Photo, scale: Float, left: Float, density: Float): Modifier =
    offset {
        IntOffset((left + (photo.cx - photo.width / 2f) * scale * density).roundToInt(),
            ((photo.cy - photo.height / 2f) * scale * density).roundToInt())
    }.requiredSize((photo.width * scale).dp, (photo.height * scale).dp).graphicsLayer { rotationZ = photo.rotation }

/** Photo frame: image fill (cover) clipped to radius 20, white 6 inside stroke on top. */
@Composable
private fun PhotoFrame(@DrawableRes image: Int, scale: Float) {
    val shape = RoundedCornerShape((Illustration.PHOTO_RADIUS * scale).dp)
    Box(Modifier.fillMaxSize().clip(shape)) {
        Image(painterResource(image), contentDescription = null, Modifier.matchParentSize(),
            contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().border((Illustration.PHOTO_STROKE * scale).dp, MoriColorPrimitives.white, shape))
    }
}

/** Map/Canvas 11:9 instance at 393 × 600, 50 % opacity: artwork (fill + roads), place labels (10/16 Inter Medium). */
@Composable
private fun MapCanvas(scale: Float, modifier: Modifier) {
    Box(modifier.requiredSize((Illustration.WIDTH * scale).dp, (Illustration.MAP_HEIGHT * scale).dp).alpha(0.5f)) {
        Image(painterResource(R.drawable.onboarding_map_roads), contentDescription = null, Modifier.matchParentSize(),
            contentScale = ContentScale.FillBounds)
        Illustration.labels.forEach { (label, x, y) ->
            Text(stringResource(label), Modifier.offset((x * scale).dp, (y * scale).dp), softWrap = false,
                color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.caption.copy(fontSize = 10.sp, lineHeight = 16.sp))
        }
    }
}

/**
 * Memory badge 32:57: Soft glass capsule 200 × 44 (fixed width, content start-aligned: padding 12, gap 8), Icon/pin
 * 20 + Body/Secondary 14/20 in Violet. Longer or larger text widens and then wraps it (technical rule).
 */
@Composable
private fun MemoryBadge(@StringRes text: Int, backdrop: CoreBackdropHandle) {
    val badgeContent: @Composable BoxScope.() -> Unit = {
        Row(Modifier.widthIn(min = 200.dp).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val pinMoves = animatorScale() != 0f
            val drop = remember { Animatable(0f) }
            LaunchedEffect(text) { if (pinMoves) { drop.snapTo(1f); drop.animateTo(0f, MoriMotion.soft()) } }
            Image(painterResource(R.drawable.onboarding_pin), contentDescription = null, Modifier.size(20.dp)
                .graphicsLayer { translationY = -drop.value * 14.dp.toPx(); scaleX = 1f + drop.value * 0.2f; scaleY = 1f - drop.value * 0.1f })
            Crossfade(text, animationSpec = MoriMotion.smartAnimate(), label = "badge") {
                Text(stringResource(it), color = MoriColorPrimitives.warm, style = MoriTypography.secondary)
            }
        }
    }
    // Unavailable glass (API 26–32, missing backdrop): the same content without any material.
    Box(Modifier.moriEntrance(EntranceStyle.Pop)) { MoriCoreSoftCapsule(backdrop, unavailable = { badgeContent() }, content = badgeContent) }
}

/** Progress dots, title and body (content frame at y 414: padding 20, gap 16). */
@Composable
private fun PageText(page: Int) {
    val content = OnboardingPages[page]
    Column(Modifier.fillMaxWidth().padding(ContentPadding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.moriEntrance()) { ProgressDots(page) }
        CrossfadeText(page, content.title, Modifier.moriEntrance().semantics { heading() }) {
            Text(it, color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
        }
        CrossfadeText(page, content.body, Modifier.moriEntrance(), delayMillis = TEXT_STAGGER_MILLIS) {
            Text(it, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.body)
        }
    }
}

private const val TEXT_STAGGER_MILLIS = 70

/**
 * Text change between pages: the new words slide in from the side the pages move from while the old ones slide out
 * ([delayMillis] lets the body follow the title). Only the incoming text is in the semantics tree while both show.
 */
@Composable
private fun CrossfadeText(page: Int, @StringRes text: Int, modifier: Modifier = Modifier, delayMillis: Int = 0,
    content: @Composable (String) -> Unit) {
    AnimatedContent(page to text, modifier, transitionSpec = {
        val forward = targetState.first >= initialState.first
        val sign = if (forward) 1 else -1
        (fadeIn(tween(MoriMotion.PAGE_MILLIS, delayMillis, MoriMotion.EmphasizedDecelerate)) +
            slideInHorizontally(tween(MoriMotion.PAGE_MILLIS, delayMillis, MoriMotion.EmphasizedDecelerate)) { sign * it / 5 })
            .togetherWith(fadeOut(tween(MoriMotion.QUICK_MILLIS)) + slideOutHorizontally(tween(MoriMotion.PAGE_MILLIS)) { -sign * it / 8 })
            .using(SizeTransform(clip = false))
    }, label = "text") { (_, shown) ->
        val incoming = transition.targetState == EnterExitState.Visible
        Box(if (incoming) Modifier else Modifier.clearAndSetSemantics {}) { content(stringResource(shown)) }
    }
}

/** Active 24 × 8 Violet, inactive 8 × 8 #E9E4EC, gap 8; the active dot morphs between pages. */
@Composable
private fun ProgressDots(page: Int) {
    val description = stringResource(R.string.onboarding_progress, page + 1, OnboardingStage.PAGE_COUNT)
    Row(Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(OnboardingStage.PAGE_COUNT) { index ->
            val active = index == page
            val width by animateDpAsState(if (active) 24.dp else 8.dp, MoriMotion.smartAnimate(), label = "dot")
            val color by animateColorAsState(if (active) MoriColorPrimitives.warm else InactiveDot,
                MoriMotion.smartAnimate(), label = "dotColor")
            Box(Modifier.size(width, 8.dp).background(color, CircleShape))
        }
    }
}

private val InactiveDot get() = themed(Color(0xFFE9E4EC), Color(0xFF4D4650))

/** Actions frame (353 × 112 at 393 wide, gap 8): CTA instance of 10:3 and Ghost instance of 10:21. */
@Composable
private fun PageActions(page: Int, content: OnboardingPageContent, backdrop: CoreBackdropHandle,
                        onEvent: (OnboardingEvent) -> Unit) {
    val primary = stringResource(content.primary)
    val onPrimary = { onEvent(OnboardingEvent.Continue(page)) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MoriCoreButton(primary, onPrimary, backdrop, unavailable = {
            CoreUnavailableAction(primary, MoriColorPrimitives.warm, onPrimary)
        }, modifier = Modifier.moriEntrance().fillMaxWidth()
            .moriGlint(MoriShapes.radius16, enabled = page == OnboardingStage.PAGE_COUNT - 1))
        MoriGhostButton(stringResource(content.secondary), { onEvent(OnboardingEvent.Secondary(page)) },
            Modifier.moriEntrance().fillMaxWidth())
    }
}

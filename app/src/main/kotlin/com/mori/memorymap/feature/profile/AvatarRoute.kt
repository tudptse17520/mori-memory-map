package com.mori.memorymap.feature.profile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriActionSheet
import com.mori.memorymap.designsystem.MoriSheetAction
import com.mori.memorymap.feature.common.MoriInfoCard
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageAction
import com.mori.memorymap.feature.common.MoriPageCaption
import com.mori.memorymap.feature.common.MoriPageChip
import com.mori.memorymap.feature.common.MoriPageHeading
import java.io.File
import java.io.IOException
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ZOOM_STEP = 0.5f

private fun tempFile(context: Context) = File(context.cacheDir, "shared/avatar-source.jpg").also { it.parentFile?.mkdirs() }

/** Avatar flow, Figma 486:147…486:478. Photos come from the system picker (no photo permission) or the system camera. */
@Composable
internal fun AvatarRoute(vm: AvatarViewModel, onBack: () -> Unit, onPermissions: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val step by vm.step.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) vm.cancel() else scope.launch {
            val copied = withContext(Dispatchers.IO) {
                try {
                    val target = tempFile(context)
                    context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use(input::copyTo) }
                    target
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            vm.picked(copied)
        }
    }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { done ->
        if (done) vm.picked(tempFile(context)) else vm.cancel()
    }
    val openCamera = {
        take.launch(FileProvider.getUriForFile(context, context.packageName + ".share", tempFile(context)))
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera() else vm.cameraDenied()
    }
    val camera = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
        else askCamera.launch(Manifest.permission.CAMERA)
    }
    val library = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    BackHandler(step !is AvatarStep.Source, onBack)
    val title = stringResource(R.string.avatar_title)
    val cancel = MoriPageAction(stringResource(R.string.avatar_cancel), vm::cancel)
    when (val current = step) {
        AvatarStep.Source -> {
            MoriInfoPage(title, onBack) { backdrop -> MoriPageHeading(stringResource(R.string.avatar_choose_heading)); MoriInfoCard(R.string.avatar_choose_note, R.string.avatar_choose_note_body, backdrop) }
            MoriActionSheet(title, buildList {
                add(MoriSheetAction(stringResource(R.string.avatar_take)) { vm.opening(); camera() })
                add(MoriSheetAction(stringResource(R.string.avatar_library)) { vm.opening(); library() })
                if (vm.hasAvatar) add(MoriSheetAction(stringResource(R.string.avatar_remove), destructive = true) { vm.askRemove() })
            }, onDismiss = {
                // The sheet reports its dismissal before the chosen action runs (owner 2026-11-11: choosing a photo
                // closed this screen before the picker returned, so nothing was saved). Leave only when, once the
                // tap is handled, nothing was chosen.
                scope.launch { if (vm.step.value is AvatarStep.Source) onBack() }
            })
        }
        AvatarStep.Opening -> MoriInfoPage(title, onBack) { MoriPageHeading(stringResource(R.string.avatar_opening)) }
        is AvatarStep.Preview -> MoriInfoPage(stringResource(R.string.avatar_choose_heading), onBack,
            primary = MoriPageAction(stringResource(R.string.avatar_continue)) { vm.toCrop(current.image) }, secondary = cancel) { backdrop ->
            MoriPageHeading(stringResource(R.string.avatar_choose_body))
            Image(current.image.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Crop)
            MoriInfoCard(stringResource(R.string.avatar_chosen), stringResource(R.string.avatar_chosen_body), backdrop)
        }
        is AvatarStep.Crop -> AvatarCropPage(current.image, vm, cancel)
        is AvatarStep.Saving -> MoriInfoPage(title, onBack, secondary = MoriPageAction(stringResource(R.string.avatar_cancel_upload), vm::cancelSaving)) { backdrop ->
            MoriPageHeading(stringResource(R.string.avatar_saving_heading))
            MoriInfoCard(R.string.avatar_saving_1, R.string.avatar_saving_1_body, backdrop)
        }
        AvatarStep.Success -> MoriInfoPage(title, onBack,
            primary = MoriPageAction(stringResource(R.string.avatar_to_profile), onBack),
            secondary = MoriPageAction(stringResource(R.string.avatar_adjust), vm::backToSource)) { backdrop ->
            MoriPageHeading(stringResource(R.string.avatar_success_heading))
            MoriInfoCard(R.string.avatar_success_1, R.string.avatar_success_1_body, backdrop)
        }
        is AvatarStep.Failure -> MoriInfoPage(title, onBack,
            primary = MoriPageAction(stringResource(R.string.avatar_retry)) { vm.use(current.image, current.crop) }, secondary = cancel) { backdrop ->
            MoriPageHeading(stringResource(R.string.avatar_failure_heading))
            MoriInfoCard(R.string.avatar_failure_1, R.string.avatar_failure_1_body, backdrop)
        }
        AvatarStep.Invalid -> MoriInfoPage(title, onBack,
            primary = MoriPageAction(stringResource(R.string.avatar_pick_other), library), secondary = cancel) { backdrop ->
            MoriPageHeading(stringResource(R.string.avatar_invalid_heading))
            MoriInfoCard(R.string.avatar_invalid_1, R.string.avatar_invalid_1_body, backdrop)
        }
        AvatarStep.CameraDenied -> MoriInfoPage(title, onBack,
            primary = MoriPageAction(stringResource(R.string.avatar_permissions), onPermissions),
            secondary = MoriPageAction(stringResource(R.string.avatar_library), library)) { backdrop ->
            MoriPageHeading(stringResource(R.string.avatar_camera_heading))
            MoriInfoCard(R.string.avatar_camera_1, R.string.avatar_camera_1_body, backdrop)
        }
        AvatarStep.ConfirmRemove -> MoriInfoPage(title, onBack,
            primary = MoriPageAction(stringResource(R.string.avatar_remove)) { vm.remove(); onBack() },
            secondary = MoriPageAction(stringResource(R.string.avatar_keep), onBack)) { backdrop ->
            MoriPageHeading(stringResource(R.string.avatar_remove_heading))
            MoriInfoCard(R.string.avatar_remove_1, R.string.avatar_remove_1_body, backdrop)
        }
        AvatarStep.Cancelled -> MoriInfoPage(title, onBack,
            primary = MoriPageAction(stringResource(R.string.avatar_to_profile), onBack),
            secondary = MoriPageAction(stringResource(R.string.avatar_pick_other), vm::backToSource)) { backdrop ->
            MoriPageHeading(stringResource(R.string.avatar_cancelled_heading))
            MoriInfoCard(R.string.avatar_cancelled_1, R.string.avatar_cancelled_1_body, backdrop)
        }
    }
}

/** Crop 486:246/278/308: drag to place, pinch or the two buttons to zoom. The image always covers the circle. */
@Composable
private fun AvatarCropPage(image: Bitmap, vm: AvatarViewModel, cancel: MoriPageAction) {
    var zoom by remember { mutableFloatStateOf(AVATAR_MIN_ZOOM) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var viewport by remember { mutableFloatStateOf(1f) }
    fun settle() {
        panX = panX.coerceIn(-maxAvatarPan(image.width, image.height, viewport, zoom), maxAvatarPan(image.width, image.height, viewport, zoom))
        panY = panY.coerceIn(-maxAvatarPan(image.height, image.width, viewport, zoom), maxAvatarPan(image.height, image.width, viewport, zoom))
    }
    fun zoomTo(value: Float) {
        zoom = value.coerceIn(AVATAR_MIN_ZOOM, AVATAR_MAX_ZOOM)
        settle()
    }
    MoriInfoPage(stringResource(R.string.avatar_crop_title), cancel.onClick,
        primary = MoriPageAction(stringResource(R.string.avatar_use)) { vm.use(image, avatarCrop(image.width, image.height, viewport, zoom, panX, panY)) },
        secondary = cancel) { _ ->
        MoriPageCaption(stringResource(R.string.avatar_crop_hint))
        BoxWithConstraints(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f)) {
            val side = with(LocalDensity.current) { maxWidth.toPx() }
            LaunchedEffect(side) { viewport = side; settle() }
            val fit = side / min(image.width, image.height)
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).pointerInput(image) {
                detectTransformGestures { _, pan, gesture, _ ->
                    zoom = (zoom * gesture).coerceIn(AVATAR_MIN_ZOOM, AVATAR_MAX_ZOOM)
                    panX += pan.x
                    panY += pan.y
                    settle()
                }
            }) {
                Image(image.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer {
                    // The image is drawn at "fits inside" by ContentScale.Fit; scale from that to the covering size.
                    val inside = side / maxOf(image.width, image.height)
                    val total = fit * zoom / inside
                    scaleX = total; scaleY = total; translationX = panX; translationY = panY
                }, contentScale = ContentScale.Fit)
                CircleMask()
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoriPageChip(stringResource(R.string.avatar_zoom_out), { zoomTo(zoom - ZOOM_STEP) })
            MoriPageChip(stringResource(R.string.avatar_zoom_in), { zoomTo(zoom + ZOOM_STEP) })
        }
    }
}

/** Dims everything outside the circle the avatar will show. */
@Composable
private fun CircleMask() {
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawRect(Color.Black.copy(alpha = 0.5f))
        drawCircle(Color.Black, size.minDimension / 2f, Offset(size.width / 2f, size.height / 2f), blendMode = BlendMode.Clear)
    }
}

/** The avatar where it is shown: the saved photo, else the initials supplied by [initials]. */
@Composable
internal fun AvatarImage(file: File, version: Long, modifier: Modifier, initials: @Composable () -> Unit) {
    val context = LocalContext.current
    val photo by produceState<Bitmap?>(null, version, context) {
        value = if (version == 0L) null else withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path) }
    }
    val image = photo
    if (image != null) Image(image.asImageBitmap(), null, modifier.clip(CircleShape), contentScale = ContentScale.Crop) else initials()
}

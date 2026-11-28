package com.mori.memorymap.feature.friends

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.mori.memorymap.R
import java.io.File
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun inviteFromQr(value: String, project: String): String? {
    InviteCodes.fromAppLink(value)?.let { return it }
    val uri = try { URI(value) } catch (_: java.net.URISyntaxException) { return null }
    if (uri.scheme != "https" || uri.rawAuthority != "$project.web.app" || uri.path != "/invite.html") return null
    val fragment = uri.rawFragment?.removeSuffix("/plus") ?: return null
    return fragment.takeIf { InviteCodes.normalize(it) == it }
}

internal const val InviteQrCardWidth = 900
internal const val InviteQrCardHeight = 1040
private const val QrSize = 704

internal fun inviteQrBadgeRadius(size: Int): Float = size * .108f

internal fun inviteQrMatrix(link: String, size: Int = QrSize) =
    QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, size, size, mapOf(
        EncodeHintType.MARGIN to 4, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.Q))

/** Soften the visible modules while preserving the timing and the bottom-right registration pattern. */
internal fun styledInviteQrMatrix(link: String, size: Int = QrSize): BitMatrix {
    val modules = inviteQrMatrix(link, 0)
    val step = size / modules.width
    if (step < 3) return inviteQrMatrix(link, size)
    val offset = (size - modules.width * step) / 2
    val start = 4
    val far = modules.width - 11
    val eyes = listOf(start to start, far to start, start to far)
    val result = BitMatrix(size)
    val radius = step * .49f
    for (row in start until modules.width - start) {
        for (col in start until modules.width - start) {
            if (!modules[col, row] || eyes.any { (x, y) -> col in x until x + 7 && row in y until y + 7 }) continue
            val left = offset + col * step
            val top = offset + row * step
            if (col == start + 6 || row == start + 6 || (col in far - 2..far + 2 && row in far - 2..far + 2)) {
                result.setRegion(left, top, step, step)
            } else {
                for (y in 0 until step) for (x in 0 until step) {
                    val dx = x + .5f - step / 2f
                    val dy = y + .5f - step / 2f
                    if (dx * dx + dy * dy <= radius * radius) result.set(left + x, top + y)
                }
            }
        }
    }
    for ((col, row) in eyes) {
        val left = offset + col * step
        val top = offset + row * step
        for (y in 0 until 7 * step) for (x in 0 until 7 * step) {
            val sx = (x + .5f) / step
            val sy = (y + .5f) / step
            if (roundedQrSquare(sx, sy, 7f, 1.35f) &&
                (!roundedQrSquare(sx - 1f, sy - 1f, 5f, .63f) || roundedQrSquare(sx - 2f, sy - 2f, 3f, .66f))) {
                result.set(left + x, top + y)
            }
        }
    }
    return result
}

private fun roundedQrSquare(x: Float, y: Float, width: Float, radius: Float): Boolean {
    if (x < 0f || x >= width || y < 0f || y >= width) return false
    val dx = maxOf(radius - x, x - (width - radius), 0f)
    val dy = maxOf(radius - y, y - (width - radius), 0f)
    return dx * dx + dy * dy <= radius * radius
}

internal suspend fun inviteQrCard(link: String, name: String, avatarFile: File?, subtitle: String): Bitmap =
    withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(InviteQrCardWidth, InviteQrCardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        brush.shader = LinearGradient(0f, 0f, 810f, 1100f,
            intArrayOf(0xFF192763.toInt(), 0xFF314DBA.toInt(), 0xFF273278.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, InviteQrCardWidth.toFloat(), InviteQrCardHeight.toFloat(), brush)
        brush.shader = null

        // Thin arcs echo the contour lines of Mori's memory map.
        brush.color = 0x32C4D0FF
        brush.strokeWidth = 2.5f
        brush.style = Paint.Style.STROKE
        repeat(8) { index ->
            val shift = index * 38f
            canvas.drawOval(RectF(462f + shift, -422f - shift, 1125f + shift, 365f + shift), brush)
            canvas.drawOval(RectF(-445f - shift, 836f - shift, 184f + shift, 1300f + shift), brush)
        }
        brush.style = Paint.Style.FILL
        brush.color = 0xFFEEF2FF.toInt()
        canvas.drawRoundRect(RectF(69f, 69f, 831f, 831f), 66f, 66f, brush)
        brush.color = Color.WHITE
        canvas.drawRoundRect(RectF(81f, 81f, 819f, 819f), 57f, 57f, brush)
        val qr = styledInviteQrMatrix(link)
        val on = 0xFF141E42.toInt()
        val pixels = IntArray(QrSize * QrSize) { i -> if (qr[i % QrSize, i / QrSize]) on else Color.WHITE }
        bitmap.setPixels(pixels, 0, QrSize, 98, 98, QrSize, QrSize)

        val badgeRadius = inviteQrBadgeRadius(QrSize)
        val photoRadius = badgeRadius - 11f
        canvas.drawCircle(450f, 450f, badgeRadius, brush)
        brush.color = 0xFF6C82EC.toInt()
        canvas.drawCircle(450f, 450f, photoRadius + 3f, brush)
        val avatar = avatarFile?.let { com.mori.memorymap.feature.capture.decodeSampled(it, 160) }
        if (avatar != null) {
            val scale = (photoRadius * 2f) / minOf(avatar.width, avatar.height)
            val image = BitmapShader(avatar, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            image.setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate(450f - avatar.width * scale / 2f, 450f - avatar.height * scale / 2f)
            })
            brush.shader = image
            canvas.drawCircle(450f, 450f, photoRadius, brush)
            brush.shader = null
            avatar.recycle()
        } else {
            brush.color = 0xFF314DBA.toInt()
            canvas.drawCircle(450f, 450f, photoRadius, brush)
            brush.color = Color.WHITE
            brush.typeface = Typeface.DEFAULT_BOLD
            brush.textSize = 57f
            brush.textAlign = Paint.Align.CENTER
            canvas.drawText(name.firstOrNull()?.uppercase().orEmpty(), 450f, 470f, brush)
        }
        brush.color = Color.WHITE
        brush.typeface = Typeface.DEFAULT_BOLD
        brush.textAlign = Paint.Align.CENTER
        brush.textSize = 49f
        canvas.drawText(subtitle, 450f, 921f, brush)
        brush.color = 0xFFDCE3FF.toInt()
        brush.typeface = Typeface.DEFAULT
        brush.textSize = 34f
        val title = android.text.TextUtils.ellipsize(name, android.text.TextPaint(brush), 700f,
            android.text.TextUtils.TruncateAt.END)
        canvas.drawText(title.toString(), 450f, 978f, brush)
        bitmap
    }

internal suspend fun readInviteQr(context: Context, uri: Uri, project: String): String? = withContext(Dispatchers.IO) {
    try {
        val resolver = context.contentResolver
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) return@withContext null
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / sample > 1800) sample *= 2
        val source = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) } ?: return@withContext null
        try {
            val pixels = IntArray(source.width * source.height)
            source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
            val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(source.width, source.height, pixels)))
            inviteFromQr(QRCodeReader().decode(image, mapOf(DecodeHintType.TRY_HARDER to true)).text, project)
        } finally { source.recycle() }
    } catch (_: IOException) { null } catch (_: SecurityException) { null } catch (_: ReaderException) { null }
}

internal suspend fun saveInviteQr(context: Context, card: Bitmap, document: Uri? = null): Boolean =
    withContext(Dispatchers.IO) {
        var pending: Uri? = null
        val resolver = context.contentResolver
        try {
            val target = document ?: if (Build.VERSION.SDK_INT >= 29) {
                resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "Mori-QR-${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Mori")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                })?.also { pending = it }
            } else null
            if (target == null || resolver.openOutputStream(target)?.use {
                    card.compress(Bitmap.CompressFormat.PNG, 100, it)
                } != true) throw IOException("QR image write failed")
            pending?.let {
                resolver.update(it, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            }
            true
        } catch (_: IOException) {
            pending?.let { runCatching { resolver.delete(it, null, null) } }
            false
        } catch (_: SecurityException) {
            pending?.let { runCatching { resolver.delete(it, null, null) } }
            false
        }
    }

internal suspend fun shareInviteQr(context: Context, card: Bitmap, link: String): Boolean {
    val file = withContext(Dispatchers.IO) {
        try {
            val folder = File(context.cacheDir, "invite-qr").apply { mkdirs() }
            folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000 }?.forEach { it.delete() }
            File.createTempFile("Mori-QR-", ".png", folder).also { target ->
                target.outputStream().use { if (!card.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException() }
            }
        } catch (_: IOException) { null }
    } ?: return false
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, link)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        context.startActivity(Intent.createChooser(send, context.getString(R.string.invite_qr_share)))
        true
    } catch (_: android.content.ActivityNotFoundException) { false }
}

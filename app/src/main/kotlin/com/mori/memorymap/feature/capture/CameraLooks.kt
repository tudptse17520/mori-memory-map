package com.mori.memorymap.feature.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Path
import com.mori.memorymap.R
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

enum class CameraLook(val label: Int, val plus: Boolean = false) {
    Original(R.string.look_original), Warm(R.string.look_warm), Cool(R.string.look_cool),
    Mono(R.string.look_mono), Film(R.string.look_film), Sepia(R.string.look_sepia),
    Candy(R.string.look_candy), Noir(R.string.look_noir), Mist(R.string.look_mist),
    Punch(R.string.look_punch), Rose(R.string.look_rose),
    // Owner 2026-12-03 ("fillter cho nó nhiều nhất có thể"): looks young people know from photobooths and film apps.
    Vintage(R.string.look_vintage), Golden(R.string.look_golden), Fuji(R.string.look_fuji), Lomo(R.string.look_lomo),
    Faded(R.string.look_faded), Bright(R.string.look_bright), Y2K(R.string.look_y2k), Cinema(R.string.look_cinema),
    Peach(R.string.look_peach), Ocean(R.string.look_ocean);

    fun matrix(amount: Float): FloatArray {
        val identity = floatArrayOf(1f,0f,0f,0f,0f, 0f,1f,0f,0f,0f, 0f,0f,1f,0f,0f, 0f,0f,0f,1f,0f)
        val styled = identity.copyOf()
        when (this) {
            Original -> Unit
            Warm -> { styled[0] = 1.06f; styled[4] = 8f; styled[12] = .90f }
            Cool -> { styled[0] = .93f; styled[12] = 1.07f; styled[14] = 6f }
            Mono -> for (row in 0..2) {
                styled[row * 5] = .213f
                styled[row * 5 + 1] = .715f
                styled[row * 5 + 2] = .072f
            }
            Film -> { styled[0] = .93f; styled[4] = 18f; styled[6] = .90f; styled[9] = 14f
                styled[12] = .79f; styled[14] = 22f }
            Sepia -> floatArrayOf(.393f, .769f, .189f, .349f, .686f, .168f, .272f, .534f, .131f)
                .forEachIndexed { i, value -> styled[i / 3 * 5 + i % 3] = value }
            Candy -> { styled[0] = 1.08f; styled[4] = 10f; styled[6] = .93f; styled[9] = 6f; styled[12] = 1.06f }
            Noir -> for (row in 0..2) {
                styled[row * 5] = .27f
                styled[row * 5 + 1] = .88f
                styled[row * 5 + 2] = .10f
                styled[row * 5 + 4] = -27f
            }
            Mist -> { styled[0] = .86f; styled[4] = 23f; styled[6] = .91f; styled[9] = 19f; styled[12] = .92f; styled[14] = 25f }
            Punch -> for (row in 0..2) {
                for (col in 0..2) styled[row * 5 + col] = if (row == col) 1.22f else -.08f
                styled[row * 5 + 4] = -7f
            }
            Rose -> { styled[0] = 1.03f; styled[4] = 18f; styled[6] = .94f; styled[9] = 4f; styled[12] = .99f; styled[14] = 9f }
            Vintage -> { styled[0] = .92f; styled[1] = .06f; styled[4] = 20f; styled[6] = .86f; styled[9] = 12f; styled[12] = .72f; styled[14] = 8f }
            Golden -> { styled[0] = 1.10f; styled[4] = 14f; styled[6] = 1.02f; styled[9] = 6f; styled[12] = .80f }
            Fuji -> { styled[0] = .96f; styled[4] = -4f; styled[6] = 1.06f; styled[9] = 4f; styled[12] = 1.02f; styled[14] = 8f }
            Lomo -> for (row in 0..2) {
                for (col in 0..2) styled[row * 5 + col] = if (row == col) (if (row == 0) 1.38f else 1.28f) else -.06f
                styled[row * 5 + 4] = -32f
            }
            Faded -> for (row in 0..2) { styled[row * 5 + row] = .80f; styled[row * 5 + 4] = 38f }
            Bright -> for (row in 0..2) { styled[row * 5 + row] = 1.12f; styled[row * 5 + 4] = 14f }
            Y2K -> { styled[0] = 1.05f; styled[2] = .10f; styled[4] = 6f; styled[10] = .08f; styled[12] = 1.15f; styled[14] = 18f }
            Cinema -> { styled[0] = 1.10f; styled[4] = 6f; styled[6] = .97f; styled[11] = .05f; styled[12] = 1.04f; styled[14] = 12f }
            Peach -> { styled[0] = 1.06f; styled[4] = 20f; styled[6] = .97f; styled[9] = 10f; styled[12] = .90f; styled[14] = 6f }
            Ocean -> { styled[0] = .85f; styled[6] = 1.0f; styled[9] = 6f; styled[12] = 1.12f; styled[14] = 16f }
        }
        val mix = amount.coerceIn(0f, 1f)
        return FloatArray(20) { i -> identity[i] + (styled[i] - identity[i]) * mix }
    }

    internal fun paint(amount: Float) = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        if (this@CameraLook != Original) colorFilter = ColorMatrixColorFilter(matrix(amount))
    }
}

enum class BoothMode(val count: Int, val columns: Int, val label: Int, val plus: Boolean = false) {
    Single(1, 1, R.string.booth_single), Strip(3, 1, R.string.booth_strip), Grid(4, 2, R.string.booth_grid),
    // Owner 2026-12-03: the classic four-cut strip of today's photobooths, a pair, and six.
    Cuts4(4, 1, R.string.booth_cuts4), Duo(2, 1, R.string.booth_duo), Six(6, 2, R.string.booth_six)
}

internal const val BoothCountdownSeconds = 2
internal data class BoothCountdown(val photo: Int, val total: Int, val seconds: Int)

/** Draw each completed exposure into one sheet. Only one decoded photo is retained at a time. */
internal suspend fun writePhotoBooth(file: File, mode: BoothMode, look: CameraLook, strength: Float, style: BoothStyle,
    onPose: suspend (BoothCountdown) -> Unit, onFrame: suspend (Bitmap) -> Unit, capture: suspend () -> CapturedImage) {
    require(mode != BoothMode.Single)
    val gap = if (style.trim == BoothTrim.None) 24 else 46
    val gutter = 18
    var result: Bitmap? = null
    var tileWidth = 0
    var tileHeight = 0
    val paint = look.paint(strength)
    try {
        for (index in 0 until mode.count) {
            for (seconds in BoothCountdownSeconds downTo 1) {
                onPose(BoothCountdown(index + 1, mode.count, seconds))
                delay(1_000)
            }
            onPose(BoothCountdown(index + 1, mode.count, 0))
            val raw = withTimeoutOrNull(8000) { capture() } ?: error("Camera timed out")
            val frame = captureBitmap(raw, 720)
            try {
                val sheet = result ?: run {
                    tileWidth = frame.width
                    tileHeight = frame.height
                    val rows = mode.count / mode.columns
                    // Owner 2026-12-03: a footer like a photobooth print — the mark, the date and time.
                    val footer = (tileWidth * mode.columns * .16f).toInt().coerceIn(90, 220)
                    Bitmap.createBitmap(mode.columns * tileWidth + (mode.columns - 1) * gutter + 2 * gap,
                        rows * tileHeight + (rows - 1) * gutter + 2 * gap + footer, Bitmap.Config.ARGB_8888).also {
                        result = it
                        val canvas = Canvas(it)
                        canvas.drawBoothPaper(style.paper, it.width, it.height)
                        canvas.drawBoothTrim(style.trim, style.paper.ink.toInt(), it.width.toFloat(), it.height.toFloat(), gap.toFloat())
                        canvas.drawBoothFooter(style.paper.ink.toInt(), it.width.toFloat(), it.height.toFloat(), footer.toFloat())
                    }
                }
                val left = gap + index % mode.columns * (tileWidth + gutter)
                val top = gap + index / mode.columns * (tileHeight + gutter)
                val tile = Rect(left, top, left + tileWidth, top + tileHeight)
                val canvas = Canvas(sheet)
                canvas.save()
                canvas.clipPath(Path().apply { addRoundRect(RectF(tile), 11f, 11f, Path.Direction.CW) })
                canvas.drawBitmap(frame, null, tile, paint)
                if (style.prop != BoothProp.None) {
                    canvas.translate(left.toFloat(), top.toFloat())
                    boothFaces(frame).forEach { canvas.drawBoothProp(style.prop, it, tileWidth.toFloat(), tileHeight.toFloat()) }
                }
                canvas.restore()
                val scale = 96f / maxOf(tileWidth, tileHeight)
                val thumb = Bitmap.createBitmap((tileWidth * scale).toInt().coerceAtLeast(1),
                    (tileHeight * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                Canvas(thumb).drawBitmap(sheet, tile, Rect(0, 0, thumb.width, thumb.height), Paint(Paint.FILTER_BITMAP_FLAG))
                onFrame(thumb)
            } finally { frame.recycle() }
        }
        delay(180)
        writeJpeg(checkNotNull(result), file)
    } finally { result?.recycle() }
}


/** The print's footer: "mori ✦" and the date and time, centred in the paper's ink. */
internal fun Canvas.drawBoothFooter(ink: Int, width: Float, height: Float, footer: Float) {
    val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; textAlign = Paint.Align.CENTER; textSize = footer * .34f
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD_ITALIC)
    }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; alpha = 190; textAlign = Paint.Align.CENTER; textSize = footer * .17f; letterSpacing = .18f
    }
    val now = java.time.LocalDateTime.now()
    val top = height - footer
    drawText("mori ✦", width / 2, top + footer * .48f, mark)
    drawText(now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy.MM.dd  HH:mm")), width / 2, top + footer * .78f, line)
}

package com.mori.memorymap.feature.map

import android.graphics.*

/** Small portrait and lettering with a white keyline so it also reads over light map tiles. */
internal fun authorStamp(canvas: Canvas, x: Float, y: Float, scale: Float, name: String, avatar: Bitmap?, color: Int) {
    canvas.save()
    canvas.translate(x, y)
    canvas.scale(scale, scale)
    val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    pen.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    pen.textSize = 10f
    val label = android.text.TextUtils.ellipsize(name, android.text.TextPaint(pen), 43f, android.text.TextUtils.TruncateAt.END).toString()
    val width = 24f + pen.measureText(label)
    pen.color = Color.WHITE
    canvas.drawRoundRect(-1f,-1f,width+1f,19f,10f,10f,pen)
    pen.color = color
    canvas.drawRoundRect(0f,0f,width,18f,9f,9f,pen)
    pen.color = Color.WHITE
    canvas.drawCircle(9f,9f,7.8f,pen)
    if (avatar != null) {
        val side = minOf(avatar.width, avatar.height)
        val shader = BitmapShader(avatar, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scaleToFit = 14f / side
        shader.setLocalMatrix(Matrix().apply { setScale(scaleToFit,scaleToFit)
            postTranslate(9f - avatar.width * scaleToFit / 2, 9f - avatar.height * scaleToFit / 2) })
        pen.shader = shader
        canvas.drawCircle(9f,9f,7f,pen)
        pen.shader = null
    } else {
        pen.color = color
        pen.textAlign = Paint.Align.CENTER
        canvas.drawText(name.take(1).uppercase(),9f,12.4f,pen)
    }
    pen.textAlign = Paint.Align.LEFT
    pen.color = Color.WHITE
    canvas.drawText(label, 19f,12.5f,pen)
    canvas.restore()
}


/** An emoji remains readable over bright photos and map tiles. */
internal fun reactionStamp(canvas: Canvas, x: Float, y: Float, d: Float, emoji: String) {
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(2 * d, 0f, d, 0x66000000)
    }
    canvas.drawCircle(x, y, 11 * d, ink)
    ink.clearShadowLayer()
    ink.color = 0xFF302749.toInt()
    ink.textSize = 13 * d
    ink.textAlign = Paint.Align.CENTER
    val fm = ink.fontMetrics
    canvas.drawText(emoji, x, y - (fm.ascent + fm.descent) / 2f, ink)
}

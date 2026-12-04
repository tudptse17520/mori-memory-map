package com.mori.memorymap.feature.capture

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal fun Canvas.drawBoothPattern(paper: BoothPaper, width: Float, height: Float) {
    val pattern = paper.pattern
    if (pattern == BoothPattern.Smooth) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = paper.ink.toInt()
        alpha = if (pattern == BoothPattern.Speckles) 28 else 48
    }
    val step = (minOf(width, height) / 15f).coerceAtLeast(2f)
    if (pattern == BoothPattern.Speckles || pattern == BoothPattern.Stars) {
        val random = Random(319)
        repeat((width * height / (step * step) * 1.2f).toInt().coerceIn(24, 1000)) { i ->
            val x = random.nextFloat() * width
            val y = random.nextFloat() * height
            val adorn = step * (.05f + random.nextFloat() * .10f)
            if (pattern == BoothPattern.Stars && i % 9 == 0) {
                save()
                translate(x, y)
                scale(adorn * 2.9f, adorn * 2.9f)
                drawPath(boothStar(), paint)
                restore()
            } else drawCircle(x, y, adorn, paint)
        }
        return
    }
    val w = (width / step).toInt() + 1
    val h = (height / step).toInt() + 1
    paint.strokeWidth = (step * .07f).coerceAtLeast(1f)
    for (row in 0 until h) {
        val y = step * row
        when (pattern) {
            BoothPattern.Gingham -> {
                if (row % 2 == 0) drawRect(0f, y, width, y + step, paint)
                if (row == 0) for (column in 0 until w step 2) {
                    val x = step * column
                    drawRect(x, 0f, x + step, height, paint)
                }
            }
            BoothPattern.Lines -> drawLine(0f, y, width, y, paint)
            BoothPattern.Checker -> for (column in 0 until w) {
                if ((row + column) % 2 == 0) drawRect(step * column, y, step * (column + 1), y + step, paint)
            }
            BoothPattern.Hearts -> for (column in 0 until w) {
                if ((row + column) % 2 != 0) continue
                save()
                translate(step * (column + .5f), y + step * .5f)
                scale(step * .22f, step * .22f)
                drawPath(boothHeart(), paint)
                restore()
            }
            BoothPattern.Waves, BoothPattern.Veins -> {
                paint.style = Paint.Style.STROKE
                val wave = if (pattern == BoothPattern.Veins) step * 1.4f else step * .38f
                drawPath(Path().apply {
                    moveTo(-step, y)
                    for (column in 0 until w) {
                        val x = step * (column - 1)
                        val bend = if (column % 2 == 0) wave else -wave
                        quadTo(x + step * .5f, y + bend, x + step, y)
                    }
                }, paint)
            }
            BoothPattern.Dots, BoothPattern.Petals -> for (column in 0 until w) {
                val x = step * (column + if (row % 2 == 0) .3f else .8f)
                if (pattern == BoothPattern.Dots) drawCircle(x, y, step * .10f, paint)
                else {
                    save()
                    translate(x, y)
                    scale(step * .24f, step * .24f)
                    drawBoothFlower(paint)
                    restore()
                }
            }
            else -> Unit
        }
    }
}

internal fun Canvas.drawBoothTrimMark(trim: BoothTrim, paint: Paint) {
    when (trim) {
        BoothTrim.None -> drawRoundRect(-.75f, -.10f, .75f, .10f, .10f, .10f, paint)
        BoothTrim.Stars -> drawPath(boothStar(), paint)
        BoothTrim.Hearts -> drawPath(boothHeart(), paint)
        BoothTrim.Flowers -> drawBoothFlower(paint)
        BoothTrim.Confetti -> {
            drawRoundRect(-.18f, -.85f, .18f, .85f, .18f, .18f, paint)
            drawCircle(.58f, .57f, .25f, paint)
        }
        BoothTrim.Film -> for (i in -1..1) {
            drawRoundRect(i * .65f - .20f, -.55f, i * .65f + .20f, .55f, .10f, .10f, paint)
        }
        BoothTrim.Pearls -> for (i in -1..1) drawCircle(i * .64f, 0f, if (i == 0) .40f else .23f, paint)
        BoothTrim.Lace -> {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = .14f
            for (i in -1..1) drawCircle(i * .52f, 0f, if (i == 0) .51f else .34f, paint)
            paint.style = Paint.Style.FILL
        }
        BoothTrim.Bow -> {
            drawBoothPolygon(paint, 0f, 0f, -.96f, -.54f, -.91f, .58f, 0f, .23f, .91f, .58f, .96f, -.54f, 0f, 0f)
            drawCircle(0f, .05f, .30f, paint)
        }
        BoothTrim.Leaves -> {
            save()
            rotate(34f)
            drawOval(-.31f, -.89f, .31f, .14f, paint)
            drawOval(-.38f, .18f, .13f, .87f, paint)
            restore()
        }
        BoothTrim.Tickets -> {
            drawRoundRect(-.93f, -.57f, .29f, .57f, .14f, .14f, paint)
            drawRoundRect(.45f, -.57f, .92f, .57f, .14f, .14f, paint)
        }
        BoothTrim.Tape -> {
            save()
            rotate(-23f)
            drawBoothPolygon(paint, -.96f, -.39f, -.76f, 0f, -.96f, .39f, .97f, .39f, .77f, 0f, .97f, -.39f)
            restore()
        }
        BoothTrim.Lightning -> drawBoothPolygon(paint, .24f, -1f, -.70f, .13f, -.16f, .13f, -.31f, 1f, .70f, -.16f, .16f, -.16f)
        BoothTrim.Snow -> {
            paint.strokeWidth = .14f
            repeat(6) {
                save()
                rotate(it * 60f)
                drawLine(0f, 0f, 0f, -.98f, paint)
                drawLine(0f, -.57f, .22f, -.75f, paint)
                drawLine(0f, -.57f, -.22f, -.75f, paint)
                restore()
            }
        }
        BoothTrim.Comic -> {
            val burst = Path()
            repeat(16) { index ->
                val angle = index * .392699f
                val radius = if (index % 2 == 0) 1f else .60f
                val x = cos(angle) * radius
                val y = sin(angle) * radius
                if (index == 0) burst.moveTo(x,y) else burst.lineTo(x,y)
            }
            burst.close()
            drawPath(burst, paint)
        }
        BoothTrim.Pixels -> {
            drawRect(-.80f, -.76f, -.10f, -.06f, paint)
            drawRect(.03f, -.14f, .83f, .66f, paint)
            drawRect(-.58f, .33f, -.18f, .73f, paint)
        }
        BoothTrim.Butterfly -> drawBoothButterfly(paint)
        BoothTrim.Notes -> {
            paint.strokeWidth = .15f
            drawLine(-.04f, .56f, -.04f, -.84f, paint)
            drawLine(-.04f, -.84f, .70f, -.55f, paint)
            drawOval(-.60f, .30f, .02f, .81f, paint)
        }
    }
}

internal fun Canvas.drawAdditionalBoothProp(prop: BoothProp, paint: Paint) {
    fun tint(color: Long) { paint.color = color.toInt() }
    when (prop) {
        BoothProp.Bucket -> {
            tint(0xFF81AD9C)
            drawBoothPolygon(paint, -.70f, -.92f, -.53f, -1.63f, .58f, -1.63f, .72f, -.92f)
            tint(0xFF4F8176)
            drawOval(-.96f, -1.04f, .96f, -.73f, paint)
            tint(0xFFFFF0CA)
            drawRoundRect(-.18f, -1.40f, .18f, -1.17f, .08f, .08f, paint)
        }
        BoothProp.Bunny -> for (sign in listOf(-1,1)) {
            save()
            translate(.48f * sign, -1.09f)
            rotate(13f * sign)
            tint(0xFFFFF1EE)
            drawOval(-.25f, -1.15f, .25f, .16f, paint)
            tint(0xFFF27FA9)
            drawOval(-.13f, -.94f, .13f, -.04f, paint)
            restore()
        }
        BoothProp.Bear -> for (sign in listOf(-1,1)) {
            tint(0xFF9F6947)
            drawCircle(.69f * sign, -1.10f, .37f, paint)
            tint(0xFFFFC2A0)
            drawCircle(.69f * sign, -1.13f, .22f, paint)
        }
        BoothProp.FlowerCrown -> {
            tint(0xFF5D916B)
            for (i in -3..3) drawOval(i * .26f - .30f, -1.27f, i * .26f + .30f, -1.01f, paint)
            for (i in -2..2) {
                save()
                translate(i * .34f, -1.18f + .04f * kotlin.math.abs(i))
                scale(.23f, .23f)
                tint(if (i % 2 == 0) 0xFFFFC17C else 0xFFF081A8)
                drawBoothFlower(paint)
                tint(0xFFFFF6DA)
                drawCircle(0f, 0f, .24f, paint)
                restore()
            }
        }
        BoothProp.Devil -> for (sign in listOf(-1,1)) {
            save()
            translate(sign * .51f, -.93f)
            scale(sign.toFloat(), 1f)
            tint(0xFFDE3B67)
            drawPath(Path().apply {
                moveTo(-.22f, .02f)
                cubicTo(-.35f, -.17f, -.27f, -.53f, .12f, -.75f)
                cubicTo(.05f, -.48f, .39f, -.13f, .27f, .03f)
                close()
            }, paint)
            restore()
        }
        BoothProp.Santa -> {
            tint(0xFFDA3457)
            drawBoothPolygon(paint, -.65f, -.94f, -.39f, -1.75f, .13f, -1.96f, .75f, -1.53f, .40f, -1.50f, .62f, -.93f)
            tint(0xFFFFF9E8)
            drawRoundRect(-.73f, -1.07f, .70f, -.80f, .14f, .14f, paint)
            drawCircle(.81f, -1.47f, .18f, paint)
        }
        BoothProp.Pirate -> {
            tint(0xFF322736)
            drawBoothPolygon(paint, -.97f, -1.50f, -.63f, -1.27f, -.36f, -1.59f, .39f, -1.59f,
                .65f, -1.27f, .98f, -1.50f, .86f, -.90f, -.86f, -.90f)
            tint(0xFFF5CC80)
            drawRoundRect(-.84f, -1.02f, .84f, -.90f, .08f, .08f, paint)
            drawRoundRect(-.15f, -1.41f, .15f, -1.13f, .12f, .12f, paint)
        }
        BoothProp.Wizard -> {
            tint(0xFF4C428B)
            drawBoothPolygon(paint, -.60f, -1.02f, -.22f, -1.89f, .25f, -2.05f, .18f, -1.66f, .58f, -1.02f)
            drawOval(-.94f, -1.19f, .94f, -.80f, paint)
            tint(0xFFF5CA7A)
            save()
            translate(-.03f, -1.43f)
            scale(.18f, .18f)
            drawPath(boothStar(), paint)
            restore()
        }
        BoothProp.Goggles, BoothProp.SleepMask -> {
            val ski = prop == BoothProp.Goggles
            tint(if (ski) 0xFF563E80 else 0xFF986B9F)
            drawRoundRect(-1.10f, -.32f, 1.10f, .35f, .28f, .28f, paint)
            tint(if (ski) 0xFFE6ADFA else 0xFFF5B1C9)
            drawRoundRect(-.96f, -.22f, .96f, .24f, .22f, .22f, paint)
            tint(if (ski) 0xFFF9F1FF else 0xFF824A72)
            paint.strokeWidth = .04f
            for (x in listOf(-.54f, .54f)) {
                if (ski) drawLine(x - .18f, .11f, x + .02f, -.12f, paint)
                else {
                    paint.style = Paint.Style.STROKE
                    drawArc(x - .19f, -.13f, x + .19f, .17f, 12f, 156f, false, paint)
                    paint.style = Paint.Style.FILL
                }
            }
        }
        BoothProp.Googly -> for (x in listOf(-.50f, .50f)) {
            tint(0xFF241D2B)
            drawCircle(x, 0f, .46f, paint)
            tint(0xFFFFFDF3)
            drawCircle(x, 0f, .40f, paint)
            tint(0xFF342432)
            drawCircle(x + .12f, if (x < 0) -.12f else .11f, .20f, paint)
        }
        BoothProp.Clown -> {
            tint(0xFFE3445E)
            drawCircle(0f, .51f, .24f, paint)
            tint(0xFFFF9EAC)
            drawCircle(-.07f, .43f, .09f, paint)
        }
        BoothProp.ButterflyClip -> {
            translate(.73f, -1.02f)
            rotate(25f)
            scale(.40f, .40f)
            tint(0xFFB861B5)
            drawBoothButterfly(paint)
            tint(0xFFFFC6EA)
            drawCircle(-.31f, -.43f, .17f, paint)
            drawCircle(.31f, -.43f, .17f, paint)
        }
        BoothProp.Cowpoke -> {
            tint(0xFFB56E46)
            drawBoothPolygon(paint, -.59f, -.97f, -.57f, -1.63f, -.34f, -1.71f, .02f, -1.48f, .40f, -1.70f, .58f, -1.61f, .62f, -.97f)
            tint(0xFF874F42)
            drawOval(-1.12f, -1.10f, 1.12f, -.79f, paint)
            tint(0xFFFFCF8F)
            drawRoundRect(-.59f, -1.21f, .59f, -1.05f, .05f, .05f, paint)
        }
        else -> Unit
    }
}

private fun Canvas.drawBoothFlower(paint: Paint) {
    repeat(5) { index ->
        val angle = index * 1.256637f
        drawCircle(cos(angle) * .60f, sin(angle) * .60f, .38f, paint)
    }
    drawCircle(0f, 0f, .34f, paint)
}

private fun Canvas.drawBoothButterfly(paint: Paint) {
    for (side in listOf(-1,1)) {
        save()
        scale(side.toFloat(), 1f)
        rotate(-22f)
        drawOval(0f, -.83f, .92f, .04f, paint)
        drawOval(.07f, .10f, .64f, .73f, paint)
        restore()
    }
    drawRoundRect(-.08f, -.58f, .08f, .61f, .08f, .08f, paint)
}

private fun Canvas.drawBoothPolygon(paint: Paint, vararg xy: Float) {
    drawPath(Path().apply {
        moveTo(xy[0], xy[1])
        for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1])
        close()
    }, paint)
}

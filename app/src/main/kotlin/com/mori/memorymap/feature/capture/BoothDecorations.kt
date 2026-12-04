package com.mori.memorymap.feature.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Shader
import android.media.FaceDetector
import com.mori.memorymap.R
import kotlin.math.roundToInt
import kotlin.math.hypot

enum class BoothPattern { Smooth, Gingham, Speckles, Lines, Dots, Stars, Waves, Petals, Veins, Checker, Hearts }

enum class BoothPaper(val label: Int, val top: Long, val bottom: Long, val ink: Long,
    val pattern: BoothPattern = BoothPattern.Smooth) {
    Cream(R.string.booth_paper_cream, 0xFFFFF8E9, 0xFFFFE3CA, 0xFF9A543B),
    Berry(R.string.booth_paper_berry, 0xFFFFE9F4, 0xFFEAB8DD, 0xFF92547E),
    Lagoon(R.string.booth_paper_lagoon, 0xFFDEFAEF, 0xFF8EDBD6, 0xFF136A66),
    Night(R.string.booth_paper_night, 0xFF292744, 0xFF141622, 0xFFFFD590),
    Lilac(R.string.booth_paper_lilac, 0xFFF1EBFF, 0xFFD1BDFC, 0xFF61449E),
    Citrus(R.string.booth_paper_citrus, 0xFFFFF1B0, 0xFFFFBE8C, 0xFF9E502C),
    Glacier(R.string.booth_paper_glacier, 0xFFF4FBFF, 0xFFADC9F6, 0xFF385C96, BoothPattern.Veins),
    Matcha(R.string.booth_paper_matcha, 0xFFEAF3CB, 0xFFB1C99B, 0xFF406343, BoothPattern.Petals),
    Mocha(R.string.booth_paper_mocha, 0xFFEEE1D2, 0xFFC2A28D, 0xFF684C40, BoothPattern.Speckles),
    Raspberry(R.string.booth_paper_raspberry, 0xFFB6385F, 0xFF672245, 0xFFFFDAEC, BoothPattern.Dots),
    Ocean(R.string.booth_paper_ocean, 0xFF285E7E, 0xFF123D58, 0xFFA4ECF2, BoothPattern.Waves),
    Peach(R.string.booth_paper_peach, 0xFFFFEDDE, 0xFFF4BBAB, 0xFF9A5047, BoothPattern.Speckles),
    MistBlue(R.string.booth_paper_mist, 0xFFE6F7FF, 0xFFCFE3E8, 0xFF466074, BoothPattern.Waves),
    Picnic(R.string.booth_paper_picnic, 0xFFFFF0F5, 0xFFFFDBE6, 0xFFBA4B6F, BoothPattern.Gingham),
    Newsprint(R.string.booth_paper_newsprint, 0xFFFAF6DE, 0xFFE3D6B9, 0xFF655B43, BoothPattern.Lines),
    Graphite(R.string.booth_paper_graphite, 0xFF31333B, 0xFF111319, 0xFFF1EBE2, BoothPattern.Speckles),
    Galaxy(R.string.booth_paper_galaxy, 0xFF332157, 0xFF111C3E, 0xFFFAD3FD, BoothPattern.Stars),
    Sunset(R.string.booth_paper_sunset, 0xFFFFD199, 0xFFE17B7F, 0xFF863855, BoothPattern.Lines),
    Marble(R.string.booth_paper_marble, 0xFFFDF8F4, 0xFFF0EBF0, 0xFF856C91, BoothPattern.Veins),
    Garden(R.string.booth_paper_garden, 0xFFFFF0E5, 0xFFEFE1EB, 0xFF957184, BoothPattern.Petals),
    // Owner 2026-12-03: more backgrounds from today's photobooths.
    PinkCheck(R.string.booth_paper_pink_check, 0xFFFFE6F0, 0xFFFFC9DE, 0xFFD45588, BoothPattern.Checker),
    LemonCheck(R.string.booth_paper_lemon_check, 0xFFFFFBD6, 0xFFFFEB99, 0xFFC99A1E, BoothPattern.Checker),
    Cherry(R.string.booth_paper_cherry, 0xFFC8203E, 0xFF8E1230, 0xFFFFD6DF, BoothPattern.Hearts),
    LoveLetter(R.string.booth_paper_love_letter, 0xFFFFF5EE, 0xFFFFDCD3, 0xFFE0566E, BoothPattern.Hearts),
    Chrome(R.string.booth_paper_chrome, 0xFFF2F4F8, 0xFFB7BEC9, 0xFF4A5160),
    Holo(R.string.booth_paper_holo, 0xFFE9D7FF, 0xFFB8F1F0, 0xFF6A4AA8, BoothPattern.Stars),
    Bubblegum(R.string.booth_paper_bubblegum, 0xFFFFD6EC, 0xFFFFB0D6, 0xFFB43A7E, BoothPattern.Dots),
    Mint(R.string.booth_paper_mint, 0xFFE6FFF5, 0xFFB5F0D9, 0xFF2E8A69, BoothPattern.Gingham),
    Midnight(R.string.booth_paper_midnight, 0xFF0F1530, 0xFF05070F, 0xFFBFD3FF, BoothPattern.Stars),
    Kraft(R.string.booth_paper_kraft, 0xFFD8B98F, 0xFFBE9765, 0xFF5E4127, BoothPattern.Speckles),
}

enum class BoothTrim(val label: Int) {
    None(R.string.booth_none), Flowers(R.string.booth_trim_flowers), Stars(R.string.booth_trim_stars),
    Confetti(R.string.booth_trim_confetti), Film(R.string.booth_trim_film), Hearts(R.string.booth_trim_hearts),
    Pearls(R.string.booth_trim_pearls), Lace(R.string.booth_trim_lace), Bow(R.string.booth_trim_bow),
    Leaves(R.string.booth_trim_leaves), Tickets(R.string.booth_trim_tickets), Tape(R.string.booth_trim_tape),
    Lightning(R.string.booth_trim_lightning), Snow(R.string.booth_trim_snow), Comic(R.string.booth_trim_comic),
    Pixels(R.string.booth_trim_pixels), Butterfly(R.string.booth_trim_butterfly), Notes(R.string.booth_trim_notes),
}

enum class BoothProp(val label: Int) {
    None(R.string.booth_none),
    Bow(R.string.booth_prop_bow),
    PartyHat(R.string.booth_prop_hat),
    PixelShades(R.string.booth_prop_pixel),
    HeartGlasses(R.string.booth_prop_glasses),
    Cat(R.string.booth_prop_cat),
    Crown(R.string.booth_prop_crown),
    Moustache(R.string.booth_prop_moustache),
    Blush(R.string.booth_prop_blush),
    Frog(R.string.booth_prop_frog),
    Halo(R.string.booth_prop_halo),
    Bucket(R.string.booth_prop_bucket), Bunny(R.string.booth_prop_bunny), Bear(R.string.booth_prop_bear),
    FlowerCrown(R.string.booth_prop_flower_crown), Devil(R.string.booth_prop_devil), Santa(R.string.booth_prop_santa),
    Pirate(R.string.booth_prop_pirate), Wizard(R.string.booth_prop_wizard), Goggles(R.string.booth_prop_goggles),
    SleepMask(R.string.booth_prop_sleep_mask), Googly(R.string.booth_prop_googly), Clown(R.string.booth_prop_clown),
    ButterflyClip(R.string.booth_prop_butterfly), Cowpoke(R.string.booth_prop_cowpoke),
}

data class BoothStyle(
    val paper: BoothPaper = BoothPaper.Cream,
    val trim: BoothTrim = BoothTrim.None,
    val prop: BoothProp = BoothProp.None,
)

internal data class BoothFace(val x: Float, val y: Float, val eyes: Float, val roll: Float)
internal data class TrackedBoothFace(val id: Int, val face: BoothFace)

/** Associate consecutive detections by proximity so an accessory stays on the right person as a group moves. */
internal class BoothFaceTracker {
    private var prior = emptyList<TrackedBoothFace>()
    private var nextId = 0

    fun track(faces: List<BoothFace>): List<TrackedBoothFace> {
        val available = prior.toMutableList()
        return faces.map { face ->
            fun distance(other: TrackedBoothFace) = hypot(face.x - other.face.x, face.y - other.face.y)
            val match = available.minByOrNull(::distance)?.takeIf { distance(it) <= maxOf(.08f, face.eyes * 1.2f) }
            if (match == null) TrackedBoothFace(nextId++, face) else {
                available.remove(match)
                match.copy(face = face)
            }
        }.also { prior = it }
    }
}

/** Frontal faces only. Coordinates are relative to the oriented image or preview, with eyes measured by width. */
internal fun boothFaces(image: Bitmap): List<BoothFace> {
    val maxFaces = 32
    val scale = (720f / maxOf(image.width, image.height)).coerceAtMost(1f)
    val width = ((image.width * scale).roundToInt() / 2 * 2).coerceAtLeast(2)
    val height = (image.height * scale).roundToInt().coerceAtLeast(2)
    // FaceDetector requires an even width and RGB_565.
    val sample = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
    return try {
        Canvas(sample).drawBitmap(image, null, android.graphics.Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        val detector = FaceDetector(width, height, maxFaces)
        val found = arrayOfNulls<FaceDetector.Face>(maxFaces)
        val count = detector.findFaces(sample, found)
        found.take(count).mapNotNull { face ->
            if (face == null || face.confidence() < FaceDetector.Face.CONFIDENCE_THRESHOLD) return@mapNotNull null
            val center = PointF()
            face.getMidPoint(center)
            BoothFace(center.x / width, center.y / height, face.eyesDistance() / width,
                face.pose(FaceDetector.Face.EULER_Z).coerceIn(-35f, 35f))
        }
    } catch (_: RuntimeException) {
        emptyList()
    } finally {
        sample.recycle()
    }
}

internal fun Canvas.drawBoothPaper(paper: BoothPaper, width: Int, height: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), paper.top.toInt(), paper.bottom.toInt(),
        Shader.TileMode.CLAMP)
    drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    drawBoothPattern(paper, width.toFloat(), height.toFloat())
}

internal fun Canvas.drawBoothTrim(trim: BoothTrim, color: Int, width: Float, height: Float, inset: Float) {
    if (trim == BoothTrim.None) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    val unit = inset * .20f
    if (trim == BoothTrim.Film) {
        for ((edge, sign) in listOf(0f to 1f, width to -1f)) {
            var y = inset * .65f
            val x = edge + sign * inset * .5f
            while (y < height - inset / 2) {
                drawRoundRect(x - unit, y - unit, x + unit, y + unit, unit / 3, unit / 3, paint)
                y += inset * 1.30f
            }
        }
        return
    }
    for ((edge, sign) in listOf(0f to 1f, width to -1f)) {
        var y = inset * .8f
        var i = 0
        while (y < height - inset * .50f) {
            val x = edge + sign * inset * (.48f + (i % 2) * .12f)
            save()
            translate(x, y)
            rotate((i % 3 - 1) * 16f)
            scale(unit, unit)
            drawBoothTrimMark(trim, paint)
            restore()
            i++
            y += inset * 1.75f
        }
    }
}

internal fun Canvas.drawBoothProp(prop: BoothProp, face: BoothFace, width: Float, height: Float) {
    if (prop == BoothProp.None || face.eyes <= 0f) return
    save()
    translate(face.x * width, face.y * height)
    rotate(face.roll)
    val span = face.eyes * width
    scale(span, span)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun color(argb: Long) { paint.color = argb.toInt() }
    fun polygon(vararg xy: Float) {
        drawPath(Path().apply {
            moveTo(xy[0], xy[1])
            for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1])
            close()
        }, paint)
    }
    fun sparkle(x: Float, y: Float, radius: Float) {
        save()
        translate(x, y)
        scale(radius, radius)
        drawPath(boothStar(), paint)
        restore()
    }
    when (prop) {
        BoothProp.None -> Unit
        BoothProp.Bow -> {
            translate(.48f, -1.03f)
            rotate(14f)
            color(0xFFD92875)
            polygon(0f, 0f, -.49f, -.29f, -.58f, .25f, -.43f, .36f, 0f, .13f)
            polygon(0f, 0f, .49f, -.29f, .58f, .25f, .43f, .36f, 0f, .13f)
            color(0xFFFFA6CA)
            polygon(-.12f, .07f, -.48f, -.17f, -.49f, .12f)
            polygon(.12f, .07f, .48f, -.17f, .49f, .12f)
            drawRoundRect(-.14f, -.10f, .14f, .22f, .11f, .11f, paint)
        }
        BoothProp.PartyHat -> {
            color(0xFF6950C8)
            polygon(-.60f, -.84f, .53f, -.84f, -.10f, -2.02f)
            color(0xFFF6B5EF)
            polygon(-.51f, -1.01f, .40f, -1.09f, .29f, -1.29f, -.42f, -1.20f)
            color(0xFFFFD986)
            drawCircle(-.10f, -2.01f, .16f, paint)
            sparkle(.70f, -1.54f, .20f)
            sparkle(-.75f, -1.31f, .12f)
        }
        BoothProp.PixelShades -> {
            color(0xFF181927)
            polygon(-1.12f, -.24f, 1.12f, -.24f, 1.12f, -.03f, .96f, -.03f, .96f, .26f,
                .19f, .26f, .19f, .01f, -.19f, .01f, -.19f, .26f, -.96f, .26f, -.96f, -.03f, -1.12f, -.03f)
            color(0xFFFEF9F6)
            for (x in listOf(-.81f, .38f)) {
                drawRect(x, -.13f, x + .10f, -.03f, paint)
                drawRect(x + .10f, -.03f, x + .20f, .07f, paint)
                drawRect(x + .20f, .07f, x + .30f, .17f, paint)
            }
        }
        BoothProp.HeartGlasses -> {
            color(0xFFD63274)
            drawRoundRect(-.34f, -.04f, .34f, .08f, .06f, .06f, paint)
            for (x in listOf(-.52f, .52f)) {
                save()
                translate(x, 0f)
                scale(.50f, .47f)
                drawPath(boothHeart(), paint)
                color(0xFFFFA4C8)
                drawCircle(-.32f, -.33f, .12f, paint)
                color(0xFFD63274)
                restore()
            }
        }
        BoothProp.Cat -> {
            for (sign in listOf(-1, 1)) {
                color(0xFF7A5379)
                polygon(.35f * sign, -.76f, .97f * sign, -.63f, .81f * sign, -1.58f)
                color(0xFFFFBAD5)
                polygon(.54f * sign, -.83f, .84f * sign, -.78f, .77f * sign, -1.32f)
                paint.strokeWidth = .035f
                paint.strokeCap = Paint.Cap.ROUND
                drawLine(sign * .57f, .62f, sign * 1.02f, .52f, paint)
                drawLine(sign * .57f, .72f, sign * 1.01f, .83f, paint)
            }
            color(0xFFEA78A0)
            polygon(-.12f, .46f, .12f, .46f, 0f, .61f)
        }
        BoothProp.Crown -> {
            color(0xFFFFB547)
            polygon(-.75f, -1.56f, -.35f, -1.24f, 0f, -1.82f, .35f, -1.24f, .75f, -1.56f, .56f, -.88f, -.56f, -.88f)
            color(0xFFFFE892)
            drawRoundRect(-.57f, -1.05f, .57f, -.89f, .07f, .07f, paint)
            sparkle(0f, -1.33f, .16f)
        }
        BoothProp.Moustache -> {
            color(0xFF51352D)
            drawPath(Path().apply {
                moveTo(0f, .70f)
                cubicTo(-.19f, .42f, -.54f, .93f, -.81f, .59f)
                cubicTo(-.90f, 1.09f, -.28f, 1.10f, 0f, .91f)
                cubicTo(.28f, 1.10f, .90f, 1.09f, .81f, .59f)
                cubicTo(.54f, .93f, .19f, .42f, 0f, .70f)
                close()
            }, paint)
        }
        BoothProp.Blush -> {
            color(0xCBFF7F9A)
            for (x in listOf(-.66f, .66f)) {
                drawOval(x - .24f, .41f, x + .24f, .64f, paint)
                val blush = paint.color
                color(0xFFFFD7E4)
                sparkle(x, .47f, .10f)
                paint.color = blush
            }
        }
        BoothProp.Frog -> {
            color(0xFF66C68C)
            drawOval(-.88f, -1.35f, .88f, -.69f, paint)
            for (x in listOf(-.52f, .52f)) {
                drawCircle(x, -1.36f, .30f, paint)
                color(0xFFFFF4D5)
                drawCircle(x, -1.38f, .20f, paint)
                color(0xFF243D35)
                drawCircle(x, -1.36f, .09f, paint)
                color(0xFF66C68C)
            }
            color(0xFFDDF1A2)
            drawRoundRect(-.69f, -.86f, .69f, -.68f, .09f, .09f, paint)
        }
        BoothProp.Halo -> {
            color(0xFFFFE797)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = .10f
            drawOval(-.67f, -1.61f, .67f, -1.32f, paint)
            paint.style = Paint.Style.FILL
            sparkle(.78f, -1.66f, .17f)
            sparkle(-.68f, -1.82f, .12f)
        }
        else -> drawAdditionalBoothProp(prop, paint)
    }
    restore()
}

internal fun boothHeart() = Path().apply {
    moveTo(0f, -.49f)
    cubicTo(-.70f, -1.31f, -1.39f, -.20f, -.72f, .32f)
    lineTo(0f, .97f)
    lineTo(.72f, .32f)
    cubicTo(1.39f, -.20f, .70f, -1.31f, 0f, -.49f)
    close()
}

internal fun boothStar() = Path().apply {
    moveTo(0f, -1f)
    quadTo(.18f, -.16f, 1f, 0f)
    quadTo(.18f, .16f, 0f, 1f)
    quadTo(-.18f, .16f, -1f, 0f)
    quadTo(-.18f, -.16f, 0f, -1f)
    close()
}

package com.mori.memorymap.feature.plus.world

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.Handler
import android.os.Looper
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** What the world tells the screen (always on the main thread). */
interface ThreadListener {
    /** The world is on the GPU and the first frame drawn. */
    fun onReady()
    /** The "now" moved by itself (the replay): its value, the card it reached, and whether it is still playing. */
    fun onNow(now: Float, card: Int, playing: Boolean)
    /** A card was tapped (−1: empty space). */
    fun onSelect(card: Int)
}

/**
 * Draws the space-time world with OpenGL ES 2.0 on a [GLSurfaceView] in "when dirty" mode: a frame is drawn only after
 * a change (a touch, the slider, a flight, the replay); when nothing moves, nothing is drawn. All state belongs to the
 * GL thread: the screen's calls arrive through [GLSurfaceView.queueEvent].
 */
class ThreadRenderer(
    private val view: GLSurfaceView,
    private val listener: ThreadListener,
    private val reduceMotion: Boolean,
) : GLSurfaceView.Renderer {

    private val main = Handler(Looper.getMainLooper())

    // State (GL thread only).
    private var world = ThreadWorld.Empty
    private var atlas: Bitmap? = null
    private var labels: ThreadAtlas.Labels? = null
    private var width = 1
    private var height = 1
    private var orbit = Orbit(0f, 2f, 0f, 0.65f, 0.32f, 14f)
    private var flight: Flight? = null
    private var yawVelocity = 0f
    private var now = 1f
    private var playing = false
    private var selected = -1
    private var lastFrame = 0L
    private var gpuReady = false
    private var told = false
    private var intro = false

    private class Flight(val from: Orbit, val to: Orbit, val seconds: Float) { var t = 0f }

    // ---------------------------------------------------------------------------------------------------------------
    // Calls from the screen (main thread): each becomes an event on the GL thread.

    fun load(world: ThreadWorld, atlas: Bitmap, labels: ThreadAtlas.Labels) = event {
        // A newer world (the memories changed) replaces the old texture.
        if (texture != 0) { GLES20.glDeleteTextures(1, intArrayOf(texture), 0); texture = 0 }
        this.world = world
        this.atlas = atlas
        this.labels = labels
        now = 1f
        selected = -1
        flight = null
        intro = true
        gpuReady = false
        told = false
    }

    /** One finger moved by ([dx], [dy]) of the screen's width and height. */
    fun drag(dx: Float, dy: Float) = event {
        flight = null
        yawVelocity = 0f
        orbit = orbit.copy(yaw = orbit.yaw - dx * 3.2f, pitch = orbit.pitch + dy * 1.6f).clamped(world)
    }

    /** Two fingers spread by [scale] (more than 1: closer). */
    fun pinch(scale: Float) = event {
        flight = null
        orbit = orbit.copy(distance = orbit.distance / scale.coerceIn(0.5f, 2f)).clamped(world)
    }

    /** The finger left moving sideways at [vx] screen widths a second. */
    fun fling(vx: Float) = event { if (!reduceMotion) yawVelocity = -vx * 3.2f }

    fun tap(x: Float, y: Float) = event {
        val hit = pickCard(world, viewProjection(orbit, width, height), width, height, x, y, selected)
        if (hit >= 0) flyTo(hit) else selected = -1
        main.post { listener.onSelect(hit) }
    }

    /** The slider: [value] 0…1 along time; stops the replay. */
    fun scrub(value: Float) = event {
        playing = false
        now = value.coerceIn(0f, 1f)
        selected = world.cardAt(now)
    }

    /** Chooses [card] and flies to it (−1: none). */
    fun select(card: Int) = event { if (card >= 0) flyTo(card) else selected = -1 }

    fun play() = event {
        if (world.cards.isEmpty()) return@event
        if (now >= 0.999f) now = 0f
        playing = true
        flight = null
        if (reduceMotion) { now = 1f; playing = false; selected = world.cards.lastIndex; post(); flyTo(selected) }
    }

    fun pause() = event { playing = false; post() }

    /** The whole world in view again. */
    fun overview() = event {
        selected = -1
        go(Orbit.overview(world, width / max(1f, height.toFloat())))
    }

    private fun flyTo(card: Int) {
        selected = card
        go(Orbit.at(world.cards[card], orbit))
    }

    private fun go(to: Orbit) {
        yawVelocity = 0f
        if (reduceMotion) { orbit = to; flight = null } else flight = Flight(orbit, to, 0.8f)
    }

    private fun post() {
        val n = now; val c = world.cardAt(now); val p = playing
        main.post { listener.onNow(n, c, p) }
    }

    private inline fun event(crossinline block: () -> Unit) {
        view.queueEvent { block(); view.requestRender() }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Motion: advanced once per drawn frame; while anything moves, the next frame is asked for.

    private fun advance(dt: Float): Boolean {
        var moving = false
        flight?.let { f ->
            f.t += dt / f.seconds
            orbit = f.from.lerp(f.to, ease(f.t))
            if (f.t >= 1f) flight = null else moving = true
        }
        if (abs(yawVelocity) > FLING_STOP) {
            orbit = orbit.copy(yaw = orbit.yaw + yawVelocity * dt)
            yawVelocity = flingDecay(yawVelocity, dt)
            moving = true
        } else yawVelocity = 0f
        if (playing) {
            now = min(1f, now + dt / replaySeconds(world.cards.size))
            val bead = world.threadAt(now)
            val k = 1f - exp(-dt * 2.2f)
            orbit = orbit.lerp(Orbit(bead[0], bead[1], bead[2], orbit.yaw + 0.10f * dt / max(k, 1e-3f), 0.3f, CARD * 5f), k)
            val card = world.cardAt(now)
            if (card != selected) selected = card
            if (now >= 1f) playing = false
            post()
            moving = moving || playing
        }
        return moving
    }

    // ---------------------------------------------------------------------------------------------------------------
    // GL

    private var sky = 0; private var flat = 0; private var glow = 0; private var line = 0; private var thread = 0; private var board = 0
    private var texture = 0
    private var groundBuf: FloatBuffer? = null
    private var padBuf: FloatBuffer? = null; private var padCount = 0
    private var lineBuf: FloatBuffer? = null; private var lineCount = 0; private var ringStart = 0; private var ringCount = 0
    private var nowRing: FloatBuffer? = null
    private var threadBuf: FloatBuffer? = null; private var threadCount = 0
    private var boardBuf: FloatBuffer? = null; private var labelQuads = 0
    private var yearBuf: FloatBuffer? = null
    private var quadIndex: ShortBuffer? = null
    private var cardIndex: ShortBuffer? = null
    private var starBuf: FloatBuffer? = null; private var starCount = 0
    private val beadBuf: FloatBuffer = floats(6 * 6)
    private val skyBuf = floats(6).apply { put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)).position(0) }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        locations.clear()
        starProg = 0
        sky = program(SKY_VS, SKY_FS)
        flat = program(GROUND_VS, GROUND_FS)
        glow = program(GLOW_VS, GLOW_FS)
        line = program(LINE_VS, LINE_FS)
        thread = program(THREAD_VS, THREAD_FS)
        board = program(BOARD_VS, BOARD_FS)
        texture = 0
        gpuReady = false
        buildStars()
        GLES20.glLineWidth(2f)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w); height = max(1, h)
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val t = System.nanoTime()
        val dt = if (lastFrame == 0L) 1f / 60f else ((t - lastFrame) / 1e9f).coerceIn(0f, 0.05f)
        if (intro && width > 1 && height > 1) {
            // The world swings into view from a little further round (straight in when motion is reduced).
            intro = false
            val home = Orbit.overview(world, width / height.toFloat())
            orbit = if (reduceMotion) home else home.copy(yaw = home.yaw - 1.1f, distance = home.distance * 1.35f, pitch = home.pitch + 0.25f)
            flight = if (reduceMotion) null else Flight(orbit, home, 1.8f)
        }
        val moving = advance(dt)
        if (!gpuReady && atlas != null) upload()

        GLES20.glClearColor(0.03f, 0.04f, 0.1f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val vp = viewProjection(orbit, width, height)
        val eye = orbit.eye()
        drawSky(eye)
        if (gpuReady) drawWorld(vp, eye)

        if (moving) { lastFrame = t; view.requestRender() } else lastFrame = 0L
        if (gpuReady && !told) { told = true; main.post { listener.onReady() } }
    }

    private fun upload() {
        val bitmap = atlas ?: return
        if (bitmap.isRecycled) return
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        texture = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        buildGeometry()
        gpuReady = true
    }

    private fun buildStars() {
        val r = Random(3)
        starCount = 260
        val b = floats(starCount * 4)
        repeat(starCount) {
            // Upper sky, a few just under the horizon.
            val y = r.nextFloat() * 1.05f - 0.05f
            val a = r.nextFloat() * 6.2832f
            val s = kotlin.math.sqrt(max(0f, 1f - y * y))
            b.put(cos(a) * s).put(y).put(sin(a) * s).put(1.5f + r.nextFloat() * r.nextFloat() * 4.5f)
        }
        b.position(0)
        starBuf = b
    }

    private fun buildGeometry() {
        val w = world
        val labels = labels ?: return
        // Ground: a fan of triangles.
        val gr = w.radius * 1.7f
        val seg = 72
        val g = floats((seg + 2) * 2)
        g.put(0f).put(0f)
        for (i in 0..seg) { val a = i * 6.2832f / seg; g.put(cos(a) * gr).put(sin(a) * gr) }
        g.position(0); groundBuf = g

        // Pads: one quad per place (x, y, z, u, v, t), two triangles each.
        val firstT = FloatArray(w.places.size) { 2f }
        w.cards.forEach { if (it.t < firstT[it.place]) firstT[it.place] = it.t }
        padCount = w.places.size * 6
        val p = floats(padCount * 6)
        w.places.forEachIndexed { i, pl ->
            val s = pl.radius + CARD * 0.5f
            for ((u, v) in QUAD) p.put(pl.x + u * s).put(0.02f).put(pl.z + v * s).put(u).put(v).put(firstT[i])
        }
        p.position(0); padBuf = p

        // Lines (x, y, z, t): a stem per place up to its highest card, then the year rings.
        val top = FloatArray(w.places.size)
        w.cards.forEach { top[it.place] = max(top[it.place], it.y) }
        val ringSeg = 96
        lineCount = w.places.size * 2 + w.years.size * ringSeg * 2
        val l = floats(lineCount * 4)
        w.places.forEachIndexed { i, pl -> l.put(pl.x).put(0f).put(pl.z).put(firstT[i]).put(pl.x).put(top[i]).put(pl.z).put(firstT[i]) }
        ringStart = w.places.size * 2
        ringCount = w.years.size * ringSeg * 2
        val rr = w.radius + 0.6f
        for (y in w.years) for (k in 0 until ringSeg) {
            val a0 = k * 6.2832f / ringSeg; val a1 = (k + 1) * 6.2832f / ringSeg
            l.put(cos(a0) * rr).put(y.y).put(sin(a0) * rr).put(y.t).put(cos(a1) * rr).put(y.y).put(sin(a1) * rr).put(y.t)
        }
        l.position(0); lineBuf = l
        val nr = floats(ringSeg * 2 * 4)
        for (k in 0 until ringSeg) {
            val a0 = k * 6.2832f / ringSeg; val a1 = (k + 1) * 6.2832f / ringSeg
            nr.put(cos(a0) * rr).put(0f).put(sin(a0) * rr).put(0f).put(cos(a1) * rr).put(0f).put(sin(a1) * rr).put(0f)
        }
        nr.position(0); nowRing = nr

        // The thread: a ribbon (x, y, z, dx, dy, dz, side, t), two vertices a point.
        val pts = w.thread
        threadCount = pts.size * 2
        val th = floats(threadCount * 8)
        pts.forEachIndexed { i, q ->
            val a = pts[max(0, i - 1)]; val b = pts[min(pts.lastIndex, i + 1)]
            for (side in floatArrayOf(-1f, 1f)) th.put(q[0]).put(q[1]).put(q[2]).put(b[0] - a[0]).put(b[1] - a[1]).put(b[2] - a[2]).put(side).put(q[3])
        }
        th.position(0); threadBuf = th

        // Boards (cx, cy, cz, cornerX, cornerY, w, h, u, v, t, kind): the cards, then the place labels.
        val placeLabels = w.places.indices.filter { labels.placeSlot[it] >= 0 }
        labelQuads = placeLabels.size
        val bb = floats((w.cards.size + labelQuads) * 4 * BOARD)
        w.cards.forEachIndexed { i, c ->
            val uv = ThreadAtlas.photoUv(i)
            putQuad(bb, c.x, c.y, c.z, CARD, CARD, uv, c.t, 0f)
        }
        for (i in placeLabels) {
            val pl = w.places[i]
            val wd = labels.placeWidth[i] * ThreadAtlas.LABEL_WORLD_H * 8f
            putQuad(bb, pl.x, ThreadAtlas.LABEL_WORLD_H * 0.8f, pl.z + pl.radius + CARD * 0.7f, wd, ThreadAtlas.LABEL_WORLD_H, ThreadAtlas.labelUv(labels.placeSlot[i], labels.placeWidth[i]), firstT[i], 1f)
        }
        bb.position(0); boardBuf = bb
        yearBuf = floats(max(1, w.years.size) * 4 * BOARD)

        val quads = w.cards.size + labelQuads + w.years.size
        val qi = ByteBuffer.allocateDirect(max(1, quads) * 6 * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (q in 0 until quads) for (k in QUAD_INDEX) qi.put((q * 4 + k).toShort())
        qi.position(0); quadIndex = qi
        cardIndex = ByteBuffer.allocateDirect(max(1, w.cards.size) * 6 * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
    }

    private fun putQuad(b: FloatBuffer, x: Float, y: Float, z: Float, w: Float, h: Float, uv: FloatArray, t: Float, kind: Float) {
        for ((cx, cy) in CORNERS) {
            b.put(x).put(y).put(z).put(cx).put(cy).put(w).put(h)
                .put(if (cx < 0) uv[0] else uv[2]).put(if (cy > 0) uv[1] else uv[3]).put(t).put(kind)
        }
    }

    private fun drawSky(eye: FloatArray) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_BLEND)
        use(sky)
        // Where the horizon sits on the screen (NDC y) for the camera's pitch.
        val horizon = (kotlin.math.tan(orbit.pitch) / kotlin.math.tan(FOV_Y / 2f)).coerceIn(-3f, 3f)
        GLES20.glUniform1f(loc(sky, "uHorizon"), horizon * 0.5f + 0.5f)
        attrib(sky, "aPos", skyBuf, 2, 2, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)

        // Stars: the rotation of the view only, so they stay at infinity.
        val stars = starBuf ?: return
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE)
        val rot = Mat4.multiply(Mat4.perspective(FOV_Y, width / height.toFloat(), 0.1f, 10f),
            Mat4.lookAt(floatArrayOf(0f, 0f, 0f), floatArrayOf(orbit.x - eye[0], orbit.y - eye[1], orbit.z - eye[2])))
        use(starProgram())
        GLES20.glUniformMatrix4fv(loc(starProg, "uVP"), 1, false, rot, 0)
        GLES20.glUniform1f(loc(starProg, "uScale"), (height / 900f).coerceIn(0.8f, 3f))
        attrib(starProg, "aPos", stars, 3, 4, 0)
        attrib(starProg, "aSize", stars, 1, 4, 3)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, starCount)
    }

    private var starProg = 0
    private fun starProgram(): Int { if (starProg == 0 || !GLES20.glIsProgram(starProg)) starProg = program(STAR_VS, STAR_FS); return starProg }

    private fun drawWorld(vp: FloatArray, eye: FloatArray) {
        val w = world
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDepthMask(false)

        // Ground (premultiplied).
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        use(flat)
        GLES20.glUniformMatrix4fv(loc(flat, "uVP"), 1, false, vp, 0)
        GLES20.glUniform1f(loc(flat, "uRadius"), w.radius)
        attrib(flat, "aXZ", groundBuf!!, 2, 2, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_FAN, 0, 74)

        // Pads, stems, rings (additive glow).
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE)
        use(glow)
        GLES20.glUniformMatrix4fv(loc(glow, "uVP"), 1, false, vp, 0)
        GLES20.glUniform1f(loc(glow, "uNow"), now)
        GLES20.glUniform1f(loc(glow, "uMode"), 0f)
        GLES20.glUniform3f(loc(glow, "uColor"), 1f, 0.72f, 0.38f)
        attrib(glow, "aPos", padBuf!!, 3, 6, 0); attrib(glow, "aUV", padBuf!!, 2, 6, 3); attrib(glow, "aT", padBuf!!, 1, 6, 5)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, padCount)

        use(line)
        GLES20.glUniformMatrix4fv(loc(line, "uVP"), 1, false, vp, 0)
        GLES20.glUniform1f(loc(line, "uNow"), now)
        GLES20.glUniform1f(loc(line, "uLift"), 0f)
        attrib(line, "aPos", lineBuf!!, 3, 4, 0); attrib(line, "aT", lineBuf!!, 1, 4, 3)
        GLES20.glUniform4f(loc(line, "uColor"), 1f, 0.75f, 0.45f, 0.30f)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, ringStart)
        GLES20.glUniform4f(loc(line, "uColor"), 0.55f, 0.65f, 1f, 0.22f)
        GLES20.glDrawArrays(GLES20.GL_LINES, ringStart, ringCount)
        // The "now" floor follows the bead.
        val bead = w.threadAt(now)
        if (now < 0.999f) {
            GLES20.glUniform1f(loc(line, "uLift"), bead[1])
            GLES20.glUniform1f(loc(line, "uNow"), 1f)
            GLES20.glUniform4f(loc(line, "uColor"), 1f, 0.85f, 0.55f, 0.35f)
            attrib(line, "aPos", nowRing!!, 3, 4, 0); attrib(line, "aT", nowRing!!, 1, 4, 3)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, 192)
        }

        // Cards: sorted far to near, blended, writing depth so the thread passes behind them.
        GLES20.glDepthMask(true)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        use(board)
        GLES20.glUniformMatrix4fv(loc(board, "uVP"), 1, false, vp, 0)
        GLES20.glUniform1f(loc(board, "uNow"), now)
        val rx = cos(orbit.yaw); val rz = -sin(orbit.yaw)
        GLES20.glUniform3f(loc(board, "uRight"), rx, 0f, rz)
        GLES20.glUniform1f(loc(board, "uSelT"), if (selected in w.cards.indices) w.cards[selected].t else -1f)
        GLES20.glUniform1f(loc(board, "uSelScale"), SELECTED_SCALE)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glUniform1i(loc(board, "uTex"), 0)
        boardAttribs(boardBuf!!)
        val order = w.cards.indices.sortedByDescending { i ->
            val c = w.cards[i]; (c.x - eye[0]) * (c.x - eye[0]) + (c.y - eye[1]) * (c.y - eye[1]) + (c.z - eye[2]) * (c.z - eye[2])
        }
        val ci = cardIndex!!
        ci.clear()
        for (q in order) for (k in QUAD_INDEX) ci.put((q * 4 + k).toShort())
        ci.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, w.cards.size * 6, GLES20.GL_UNSIGNED_SHORT, ci)

        // The thread (additive) passes in front of and behind the cards.
        GLES20.glDepthMask(false)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE)
        use(thread)
        GLES20.glUniformMatrix4fv(loc(thread, "uVP"), 1, false, vp, 0)
        GLES20.glUniform3f(loc(thread, "uEye"), eye[0], eye[1], eye[2])
        GLES20.glUniform1f(loc(thread, "uNow"), now)
        GLES20.glUniform1f(loc(thread, "uWidth"), CARD * 0.06f)
        val tb = threadBuf!!
        attrib(thread, "aPos", tb, 3, 8, 0); attrib(thread, "aDir", tb, 3, 8, 3); attrib(thread, "aSide", tb, 1, 8, 6); attrib(thread, "aT", tb, 1, 8, 7)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, threadCount)

        // The bead of "now": a soft light on the thread.
        use(glow)
        GLES20.glUniform1f(loc(glow, "uMode"), 1f)
        GLES20.glUniform1f(loc(glow, "uNow"), 1f)
        GLES20.glUniform3f(loc(glow, "uColor"), 1f, 0.86f, 0.6f)
        // The bead keeps about the same size on screen, near or far.
        val s = min(CARD * 0.3f, orbit.distance * 0.03f)
        beadBuf.clear()
        for ((u, v) in QUAD) beadBuf.put(bead[0] + rx * u * s).put(bead[1] + v * s).put(bead[2] + rz * u * s).put(u).put(v).put(0f)
        beadBuf.position(0)
        attrib(glow, "aPos", beadBuf, 3, 6, 0); attrib(glow, "aUV", beadBuf, 2, 6, 3); attrib(glow, "aT", beadBuf, 1, 6, 5)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        // Labels: place names on the ground, years on the side of their ring that faces the camera.
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        use(board)
        boardAttribs(boardBuf!!)
        val qi = quadIndex!!
        qi.position(w.cards.size * 6)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, labelQuads * 6, GLES20.GL_UNSIGNED_SHORT, qi)
        val labels = labels
        val yb = yearBuf
        if (labels != null && yb != null && w.years.isNotEmpty()) {
            yb.clear()
            val a = orbit.yaw - 0.8f
            val rr = w.radius + 0.6f
            var n = 0
            w.years.forEachIndexed { i, y ->
                if (labels.yearSlot[i] < 0) return@forEachIndexed
                val wd = labels.yearWidth[i] * ThreadAtlas.LABEL_WORLD_H * 8f
                putQuad(yb, sin(a) * rr, y.y + ThreadAtlas.LABEL_WORLD_H * 0.7f, cos(a) * rr, wd, ThreadAtlas.LABEL_WORLD_H, ThreadAtlas.labelUv(labels.yearSlot[i], labels.yearWidth[i]), y.t, 1f)
                n++
            }
            yb.position(0)
            boardAttribs(yb)
            qi.position(0)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, n * 6, GLES20.GL_UNSIGNED_SHORT, qi)
        }
        qi.position(0)
        GLES20.glDepthMask(true)
    }

    private fun boardAttribs(b: FloatBuffer) {
        attrib(board, "aCenter", b, 3, BOARD, 0); attrib(board, "aCorner", b, 2, BOARD, 3); attrib(board, "aSize", b, 2, BOARD, 5)
        attrib(board, "aUV", b, 2, BOARD, 7); attrib(board, "aT", b, 1, BOARD, 9); attrib(board, "aKind", b, 1, BOARD, 10)
    }

    // ---------------------------------------------------------------------------------------------------------------

    private val locations = HashMap<String, Int>()

    /** Switches program with no vertex array left on from the last one (a driver may read every enabled array). */
    private fun use(p: Int) {
        for (i in 0 until 8) GLES20.glDisableVertexAttribArray(i)
        GLES20.glUseProgram(p)
    }

    private fun loc(p: Int, name: String): Int = locations.getOrPut("$p/$name") { GLES20.glGetUniformLocation(p, name) }

    private fun attrib(p: Int, name: String, b: FloatBuffer, size: Int, stride: Int, offset: Int) {
        val a = locations.getOrPut("$p@$name") { GLES20.glGetAttribLocation(p, name) }
        if (a < 0) return
        b.position(offset)
        GLES20.glVertexAttribPointer(a, size, GLES20.GL_FLOAT, false, stride * 4, b)
        GLES20.glEnableVertexAttribArray(a)
        b.position(0)
    }

    private fun program(vs: String, fs: String): Int {
        fun shader(type: Int, src: String) = GLES20.glCreateShader(type).also {
            GLES20.glShaderSource(it, src); GLES20.glCompileShader(it)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(it, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) android.util.Log.w("MoriWorld", "shader: " + GLES20.glGetShaderInfoLog(it))
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) android.util.Log.w("MoriWorld", "program: " + GLES20.glGetProgramInfoLog(p))
        return p
    }

    companion object {
        private const val BOARD = 11
        private val QUAD = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to -1f, 1f to 1f, -1f to 1f)
        private val CORNERS = listOf(-0.5f to -0.5f, 0.5f to -0.5f, 0.5f to 0.5f, -0.5f to 0.5f)
        private val QUAD_INDEX = intArrayOf(0, 1, 2, 0, 2, 3)

        private fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

        private const val SKY_VS = """
attribute vec2 aPos; varying float vY;
void main() { vY = aPos.y * 0.5 + 0.5; gl_Position = vec4(aPos, 0.999, 1.0); }"""
        private const val SKY_FS = """
precision mediump float; varying float vY; uniform float uHorizon;
void main() {
  vec3 top = vec3(0.025, 0.035, 0.10); vec3 low = vec3(0.13, 0.12, 0.29);
  vec3 c = mix(low, top, smoothstep(uHorizon - 0.1, 1.2, vY));
  c += vec3(0.38, 0.16, 0.22) * exp(-abs(vY - uHorizon) * 7.0) * 0.45;
  gl_FragColor = vec4(c, 1.0);
}"""
        private const val STAR_VS = """
attribute vec3 aPos; attribute float aSize; uniform mat4 uVP; uniform float uScale; varying float vA;
void main() { vec4 p = uVP * vec4(aPos, 1.0); gl_Position = vec4(p.xy, p.w * 0.999, p.w); gl_PointSize = aSize * uScale; vA = clamp(aPos.y * 4.0 + 0.4, 0.0, 1.0) * (0.35 + aSize * 0.1); }"""
        private const val STAR_FS = """
precision mediump float; varying float vA;
void main() { float d = length(gl_PointCoord - vec2(0.5)); float a = smoothstep(0.5, 0.0, d) * vA; gl_FragColor = vec4(vec3(0.85, 0.88, 1.0) * a, 0.0); }"""
        private const val GROUND_VS = """
attribute vec2 aXZ; uniform mat4 uVP; varying vec2 vXZ;
void main() { vXZ = aXZ; gl_Position = uVP * vec4(aXZ.x, 0.0, aXZ.y, 1.0); }"""
        private const val GROUND_FS = """
precision mediump float; varying vec2 vXZ; uniform float uRadius;
void main() {
  float r = length(vXZ);
  float fade = 1.0 - smoothstep(uRadius * 0.85, uRadius * 1.7, r);
  float ring = pow(abs(cos(r * 1.5708)), 48.0) * 0.5;
  float spoke = pow(abs(cos(atan(vXZ.y, vXZ.x) * 4.0)), 300.0) * 0.25 * smoothstep(0.5, 2.0, r);
  vec3 base = mix(vec3(0.10, 0.13, 0.27), vec3(0.06, 0.08, 0.18), clamp(r / (uRadius * 1.3), 0.0, 1.0));
  vec3 c = base + vec3(0.30, 0.38, 0.65) * (ring + spoke) * 0.35;
  float a = fade * 0.92;
  gl_FragColor = vec4(c * a, a);
}"""
        private const val GLOW_VS = """
attribute vec3 aPos; attribute vec2 aUV; attribute float aT; uniform mat4 uVP; varying vec2 vUV; varying float vT;
void main() { vUV = aUV; vT = aT; gl_Position = uVP * vec4(aPos, 1.0); }"""
        private const val GLOW_FS = """
precision mediump float; varying vec2 vUV; varying float vT; uniform float uNow; uniform float uMode; uniform vec3 uColor;
void main() {
  float d = length(vUV);
  if (d > 1.0) discard;
  float lived = step(vT, uNow + 0.0005);
  float g;
  if (uMode < 0.5) g = (exp(-abs(d - 0.8) * 20.0) * 0.8 + (1.0 - smoothstep(0.0, 0.85, d)) * 0.22) * mix(0.22, 1.0, lived);
  else g = pow(1.0 - d, 3.0) * 0.6 + exp(-d * d * 60.0) * 0.7;
  gl_FragColor = vec4(uColor * g, 0.0);
}"""
        private const val LINE_VS = """
attribute vec3 aPos; attribute float aT; uniform mat4 uVP; uniform float uLift; varying float vT;
void main() { vT = aT; gl_Position = uVP * vec4(aPos.x, aPos.y + uLift, aPos.z, 1.0); }"""
        private const val LINE_FS = """
precision mediump float; varying float vT; uniform float uNow; uniform vec4 uColor;
void main() { float a = uColor.a * mix(0.3, 1.0, step(vT, uNow + 0.0005)); gl_FragColor = vec4(uColor.rgb * a, 0.0); }"""
        private const val THREAD_VS = """
attribute vec3 aPos; attribute vec3 aDir; attribute float aSide; attribute float aT;
uniform mat4 uVP; uniform vec3 uEye; uniform float uWidth; varying float vSide; varying float vT;
void main() {
  vec3 toEye = normalize(uEye - aPos);
  vec3 side = cross(aDir, toEye);
  float l = length(side);
  side = l > 1e-5 ? side / l : vec3(1.0, 0.0, 0.0);
  vSide = aSide; vT = aT;
  gl_Position = uVP * vec4(aPos + side * aSide * uWidth, 1.0);
}"""
        private const val THREAD_FS = """
precision mediump float; varying float vSide; varying float vT; uniform float uNow;
void main() {
  float lived = step(vT, uNow + 0.0005);
  float core = 1.0 - vSide * vSide;
  vec3 c = mix(vec3(1.0, 0.42, 0.48), vec3(1.0, 0.84, 0.46), vT);
  float a = core * mix(0.14, 1.0, lived) + exp(-abs(vT - uNow) * 70.0) * core * 0.9;
  gl_FragColor = vec4(c * a, 0.0);
}"""
        private const val BOARD_VS = """
attribute vec3 aCenter; attribute vec2 aCorner; attribute vec2 aSize; attribute vec2 aUV; attribute float aT; attribute float aKind;
uniform mat4 uVP; uniform vec3 uRight; uniform float uSelT; uniform float uSelScale;
varying vec2 vUV; varying float vT; varying float vKind;
void main() {
  float s = (aKind < 0.5 && abs(aT - uSelT) < 0.0001) ? uSelScale : 1.0;
  vec3 p = aCenter + uRight * aCorner.x * aSize.x * s + vec3(0.0, 1.0, 0.0) * aCorner.y * aSize.y * s;
  vUV = aUV; vT = aT; vKind = aKind;
  gl_Position = uVP * vec4(p, 1.0);
}"""
        private const val BOARD_FS = """
precision mediump float; uniform sampler2D uTex; uniform float uNow; varying vec2 vUV; varying float vT; varying float vKind;
void main() {
  vec4 c = texture2D(uTex, vUV);
  if (c.a < 0.03) discard;
  float lived = step(vT, uNow + 0.0005);
  float a = vKind > 0.5 ? mix(0.5, 1.0, lived) : mix(0.22, 1.0, lived);
  vec3 g = vec3(dot(c.rgb, vec3(0.3, 0.59, 0.11)));
  gl_FragColor = vec4(mix(g, c.rgb, lived), c.a) * a;
}"""
    }
}

/** 4× multisampling when the device has it (smooth edges on the cards and the thread), else the plain config. */
class ThreadConfigChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        fun pick(samples: Int): EGLConfig? {
            val spec = mutableListOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_RENDERABLE_TYPE, 4 /* EGL_OPENGL_ES2_BIT */)
            if (samples > 0) spec += listOf(EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, samples)
            spec += EGL10.EGL_NONE
            val out = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            return if (egl.eglChooseConfig(display, spec.toIntArray(), out, 1, count) && count[0] > 0) out[0] else null
        }
        return pick(4) ?: pick(0) ?: error("No OpenGL ES 2 config")
    }
}

/** Distance in pixels a finger may move and still count as a tap. */
internal fun isTap(dx: Float, dy: Float, slop: Float): Boolean = hypot(dx, dy) <= slop

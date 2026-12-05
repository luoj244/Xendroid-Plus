package xendroid.compose.ui.x360

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/*
 * The player's 3D avatar on the social page: the figure from the .glb they imported (see
 * AvatarModel), drawn unlit (the file has its lighting baked into the textures) on a TextureView, so
 * it moves and fades with the page like any other part of it. Without a file, or when the file
 * cannot be read, the page keeps its plain figure.
 */

private const val TAG = "X360Avatar"

/** A figure read from a file, and where its head and feet fall in the view that frames it. */
internal class AvatarFigure(val model: AvatarModel, val fit: AvatarFit)

/**
 * Reads an avatar once and keeps it while its file stays the same. The profile picker shows several at once and
 * the social page one of them, so a few are kept: the one used longest ago is let go when another comes.
 */
internal object X360AvatarStore {
    private const val KEPT = 5
    private val figures = object : LinkedHashMap<String, AvatarFigure>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AvatarFigure>?) = size > KEPT
    }
    /** Files that could not be read, as they were then: not tried again until the file changes. */
    private val unreadable = HashSet<String>()

    @Synchronized
    fun cached(file: File): AvatarFigure? = figures[keyOf(file)]

    /** True for a file that was tried and is not a figure this can draw. */
    @Synchronized
    fun failed(file: File): Boolean = keyOf(file) in unreadable

    /** Null when the file is not a figure this can draw. */
    @Synchronized
    fun load(file: File): AvatarFigure? {
        val k = keyOf(file)
        figures[k]?.let { return it }
        if (k in unreadable) return null
        val loaded = runCatching {
            require(file.length() in 1..AvatarGlb.MAX_BYTES) { "the file is empty or too big" }
            val model = AvatarGlb.parse(file.readBytes())
            AvatarFigure(model, AvatarPlayer(model).fit)
        }.onFailure { Log.w(TAG, "could not read ${file.name}: ${it.message}") }.getOrNull()
        if (loaded != null) figures[k] = loaded else unreadable += k
        return loaded
    }

    private fun keyOf(file: File) = "${file.absolutePath}:${file.lastModified()}:${file.length()}"
}

/**
 * The player's avatar where the plain figure stood, drawn in [modifier]'s box. The picture is wider than the
 * box so arms held out are not cut, and taller than the figure, which does not fill it (it keeps room for
 * every pose); [onFit] says where the standing figure's head and feet fall in it, so the page can put them
 * where it wants them.
 *
 * [lift] is how far the figure hovers above the floor, as a fraction of its own height (0 standing). It is
 * read while drawing, not while composing, so a hover animates without recomposing the page.
 */
@Composable
internal fun X360Avatar(
    modifier: Modifier = Modifier,
    lift: () -> Float = NO_LIFT,
    /** Whose avatar: a profile's id; the profile signed in on the dashboard unless said. */
    xuid: String? = LocalX360PlayerXuid.current,
    onFit: (AvatarFit) -> Unit = {},
) {
    val context = LocalContext.current
    val revision = X360Custom.revision
    val file = remember(revision, xuid) { X360Custom.avatar(context, xuid) }
    if (file == null) {
        SideEffect { onFit(AvatarFit.FIGURE) }
        X360Figure(modifier, lift)
        return
    }
    // Another profile's avatar never shows in this one's place: the figure is read again for the file it stands for.
    var figure by remember(revision, xuid) { mutableStateOf(X360AvatarStore.cached(file)) }
    var failed by remember(revision, xuid) { mutableStateOf(X360AvatarStore.failed(file)) }
    LaunchedEffect(revision, xuid) {
        if (figure == null && !failed) {
            val loaded = withContext(Dispatchers.Default) { X360AvatarStore.load(file) }
            if (loaded == null) failed = true else figure = loaded
        }
    }
    val shown = figure
    when {
        failed -> {
            SideEffect { onFit(AvatarFit.FIGURE) }
            X360Figure(modifier, lift)
        }
        shown == null -> androidx.compose.foundation.layout.Box(modifier)
        else -> {
            SideEffect { onFit(shown.fit) }
            val view = remember { AvatarTextureView(context) }
            DisposableEffect(view) { onDispose { view.release() } }
            // How much of the picture's height the figure takes: a hover is a fraction of the figure's.
            val span = shown.fit.feet - shown.fit.head
            BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
                // The soft shadow under its feet; it stays on the floor while the figure hovers.
                Canvas(Modifier.fillMaxSize()) {
                    // The picture is centred on the box and wider than it: the feet are across the picture.
                    val pictureW = size.height * X360_AVATAR_ASPECT
                    val feetAcross = (size.width - pictureW) / 2f + shown.fit.feetX * pictureW
                    drawFloorShadow(lift(), shown.fit.feet, span * size.height, feetAcross)
                }
                AndroidView(
                    factory = { view },
                    modifier = Modifier.requiredSize(maxHeight * X360_AVATAR_ASPECT, maxHeight)
                        .graphicsLayer { translationY = -lift().coerceAtLeast(0f) * span * size.height },
                    update = { it.show(shown.model) },
                )
            }
        }
    }
}

/** The picture the avatar is drawn in, wide to tall: wide enough that the camera is set by the figure's height. */
internal const val X360_AVATAR_ASPECT = 1.5f

private val NO_LIFT: () -> Float = { 0f }

/**
 * The soft shadow a figure stands on, drawn in the figure's box with its centre [feetAt] of the way down and
 * [cx] across: a
 * flat oval that fades to nothing at its edge (the radius is a share of the figure's height [figureH]), with a
 * tighter, darker pool right under the feet. It tightens and fades as the figure hovers [hover] of its height
 * off the floor.
 */
internal fun DrawScope.drawFloorShadow(hover: Float, feetAt: Float, figureH: Float, cx: Float = size.width / 2f) {
    val spread = x360ShadowSpread(hover)
    val strength = x360ShadowStrength(hover)
    val cy = size.height * feetAt
    drawShadowPool(cx, cy, figureH * 0.15f * spread, figureH * 0.026f * spread, 0.20f * strength)
    drawShadowPool(cx, cy, figureH * 0.075f * spread, figureH * 0.017f * spread, 0.26f * strength)
}

/** One oval of shadow: darkest in the middle, fading smoothly to nothing at its rim in both directions. */
private fun DrawScope.drawShadowPool(cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float) {
    if (rx <= 0f || ry <= 0f) return
    val centre = Offset(cx, cy)
    // A round gradient squashed flat, so it fades across the oval's height as it does along its width.
    scale(1f, ry / rx, pivot = centre) {
        drawCircle(
            Brush.radialGradient(
                0f to Color.Black.copy(alpha = alpha),
                0.45f to Color.Black.copy(alpha = alpha * 0.62f),
                0.8f to Color.Black.copy(alpha = alpha * 0.16f),
                1f to Color.Transparent,
                center = centre, radius = rx,
            ),
            radius = rx, center = centre,
        )
    }
}

/** A transparent view that draws the avatar on its own thread while it has a surface. */
internal class AvatarTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var worker: AvatarRenderer? = null
    private var model: AvatarModel? = null

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    fun show(model: AvatarModel?) {
        this.model = model
        worker?.model = model
    }

    fun release() {
        worker?.stopAndJoin()
        worker = null
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        worker?.stopAndJoin()
        worker = AvatarRenderer(surface).also {
            it.model = model
            it.start()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        release()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}

/**
 * Plays the figure's animations: a greeting once when it appears, then its standing-around loop, with a gesture from
 * the file (a look round, a stretch, a yawn, a nap) now and then; see [AvatarSchedule]. Each change of clip blends
 * from the pose the figure was in, so nothing jumps.
 */
internal class AvatarPlayer(private val model: AvatarModel) {
    val rig = AvatarRig(model)
    /** What the camera frames (see [AvatarRig.framing]). */
    val frame = FloatArray(6)
    /** Where the standing figure's head and feet fall in the picture that frames it. */
    val fit: AvatarFit

    private val idle = model.clipNamed("standing").let { if (it >= 0) it else if (model.clips.isNotEmpty()) 0 else -1 }
    private val hello = model.clipNamed("hello")
    private val schedule = run {
        val lengths = FloatArray(model.clips.size) { model.clips[it].duration }
        val gestures = AvatarGestures.of(model.clips.map { it.name }, lengths, setOf(hello, idle))
        AvatarSchedule(lengths, hello, idle, gestures)
    }
    private var from: FloatArray? = null
    private var fadeStart = 0.0

    init {
        // The gestures are not part of the frame: they stay within what the greeting already needs.
        rig.framing(listOf(hello, idle).filter { it >= 0 }.distinct().toIntArray(), frame)
        val standing = FloatArray(6)
        rig.rest()
        if (idle >= 0) rig.apply(model.clips[idle], 0f)
        rig.update()
        rig.bounds(standing)
        val footX = rig.footX(standing)
        rig.rest()
        rig.update()
        fit = AvatarCamera.fit(frame, standing, X360_AVATAR_ASPECT, footX)
    }

    fun step(now: Double) {
        if (schedule.clip < 0) return
        if (schedule.advance(now)) {
            from = rig.snapshot()
            fadeStart = now
        }
        rig.rest()
        rig.apply(model.clips[schedule.clip], schedule.time(now))
        from?.let { f ->
            val a = ((now - fadeStart) / FADE_SECONDS).toFloat()
            if (a >= 1f) from = null else rig.blendFrom(f, a)
        }
        rig.update()
    }

    private companion object {
        const val FADE_SECONDS = 0.3
    }
}

/**
 * The render thread: EGL on the view's surface, and one picture for every refresh of the screen, on the same
 * Choreographer tick the page itself is drawn on, until stopped. Posing the figure takes about a millisecond, so
 * there is no reason to draw it less often than the page round it moves (at 30 a second beside a page at 120 it
 * looked like it lagged) and none to draw it more often: a swap never waits for the view, so a loop free of the
 * tick made 160 pictures a second, 120 of them seen, each at a slightly different point in the animation. The tick's
 * own time says where the animation is, so frames land evenly and a late one catches up.
 */
private class AvatarRenderer(private val surface: SurfaceTexture) : Thread("x360-avatar"), Choreographer.FrameCallback {
    @Volatile var model: AvatarModel? = null
    @Volatile private var running = true
    @Volatile private var looper: Looper? = null

    private var egl: AvatarEgl? = null
    private var scene: AvatarGlScene? = null
    private var player: AvatarPlayer? = null
    private var shown: AvatarModel? = null
    private var epoch = 0L
    private val mvp = FloatArray(16)
    private var frames = 0
    private var reportFrom = 0L
    private var late = 0L
    private var work = 0L

    init {
        isDaemon = true
    }

    fun stopAndJoin() {
        running = false
        looper?.quit()
        runCatching { join(1000) }
    }

    override fun run() {
        // Drawn on time like the page's own frames: a late picture is a stutter, and this one is cheap.
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY) }
        Looper.prepare()
        looper = Looper.myLooper()
        val gl = AvatarEgl.create(surface)
        if (gl == null || !running) {
            gl?.release()
            return
        }
        egl = gl
        try {
            Choreographer.getInstance().postFrameCallback(this)
            Looper.loop()
        } catch (t: Throwable) {
            Log.w(TAG, "the avatar stopped drawing: $t")
        } finally {
            runCatching { scene?.release() }
            gl.release()
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        val gl = egl
        if (!running || gl == null) {
            Looper.myLooper()?.quit()
            return
        }
        val started = System.nanoTime()
        val m = model
        if (m !== shown) {
            // A new figure: its textures take a while to make, so its clock starts at the next tick (the greeting
            // used to skip ahead by that long on its first frame).
            scene?.release()
            scene = null
            player = null
            shown = m
            epoch = 0L
            if (m != null) {
                player = AvatarPlayer(m)
                scene = AvatarGlScene(m)
            }
            if (TRACE) Log.i(TAG, "figure built in ${(System.nanoTime() - started) / 1_000_000} ms")
            Choreographer.getInstance().postFrameCallback(this)
            return
        }
        if (epoch == 0L) epoch = frameTimeNanos
        val w = gl.width()
        val h = gl.height()
        GLES30.glViewport(0, 0, w, h)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        val p = player
        val s = scene
        if (p != null && s != null && w > 0 && h > 0) {
            p.step((frameTimeNanos - epoch) / 1e9)
            AvatarCamera.viewProjection(p.frame, w.toFloat() / h, 0f, mvp)
            s.draw(p.rig, mvp)
        }
        val drawn = System.nanoTime()
        if (!gl.swap()) {
            Looper.myLooper()?.quit()
            return
        }
        if (TRACE) {
            if (frames == 0) reportFrom = started
            frames++
            late += started - frameTimeNanos
            work += drawn - started
            if (drawn - reportFrom >= REPORT_NANOS) {
                val secs = (drawn - reportFrom) / 1e9
                Log.i(TAG, "%.1f frames/s, %.2f ms drawing, started %.2f ms after the tick".format(frames / secs, work / 1e6 / frames, late / 1e6 / frames))
                frames = 0; late = 0; work = 0
            }
        }
        Choreographer.getInstance().postFrameCallback(this)
    }

    private companion object {
        const val REPORT_NANOS = 2_000_000_000L
    }
}

/** Logs the frame rate and what a frame costs, every two seconds: for looking into lag, off otherwise. */
private const val TRACE = false

/** An EGL context and window surface on the view's SurfaceTexture. */
private class AvatarEgl private constructor(
    private val display: EGLDisplay,
    private val context: EGLContext,
    private val surface: EGLSurface,
) {
    private val size = IntArray(1)

    fun width(): Int { EGL14.eglQuerySurface(display, surface, EGL14.EGL_WIDTH, size, 0); return size[0] }
    fun height(): Int { EGL14.eglQuerySurface(display, surface, EGL14.EGL_HEIGHT, size, 0); return size[0] }
    fun swap(): Boolean = EGL14.eglSwapBuffers(display, surface)

    fun release() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, surface)
        EGL14.eglDestroyContext(display, context)
    }

    companion object {
        fun create(texture: SurfaceTexture): AvatarEgl? {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return null
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
            fun attributes(samples: Int) = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 16,
                *(if (samples > 0) intArrayOf(EGL14.EGL_SAMPLE_BUFFERS, 1, EGL14.EGL_SAMPLES, samples) else IntArray(0)),
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            var ok = EGL14.eglChooseConfig(display, attributes(4), 0, configs, 0, 1, count, 0) && count[0] > 0
            if (!ok) ok = EGL14.eglChooseConfig(display, attributes(0), 0, configs, 0, 1, count, 0) && count[0] > 0
            val config = configs[0]
            if (!ok || config == null) return null
            val context = EGL14.eglCreateContext(
                display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0,
            )
            if (context == EGL14.EGL_NO_CONTEXT) return null
            val surface = EGL14.eglCreateWindowSurface(display, config, texture, intArrayOf(EGL14.EGL_NONE), 0)
            if (surface == EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroyContext(display, context)
                return null
            }
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                EGL14.eglDestroySurface(display, surface)
                EGL14.eglDestroyContext(display, context)
                return null
            }
            EGL14.eglSwapInterval(display, 1)
            return AvatarEgl(display, context, surface)
        }
    }
}

/** The figure's GL objects: shaders, vertex and index buffers, textures; draws a posed [AvatarRig]. */
private class AvatarGlScene(private val model: AvatarModel) {
    private val program: Int
    private val uMvp: Int
    private val uColor: Int
    private val uMode: Int
    private val uCutoff: Int
    private val positionBuffers = IntArray(model.vertexSets.size)
    private val uvBuffers = IntArray(model.vertexSets.size)
    private val indexBuffers = IntArray(model.primitives.size)
    private val arrays = IntArray(model.primitives.size)
    private val textures = IntArray(model.textures.size)
    private val white: Int
    private val upload: FloatBuffer

    init {
        program = link(VERTEX, FRAGMENT)
        uMvp = GLES30.glGetUniformLocation(program, "uMvp")
        uColor = GLES30.glGetUniformLocation(program, "uColor")
        uMode = GLES30.glGetUniformLocation(program, "uMode")
        uCutoff = GLES30.glGetUniformLocation(program, "uCutoff")
        GLES30.glUseProgram(program)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTex"), 0)

        GLES30.glGenBuffers(positionBuffers.size, positionBuffers, 0)
        GLES30.glGenBuffers(uvBuffers.size, uvBuffers, 0)
        var most = 0
        for ((i, vs) in model.vertexSets.withIndex()) {
            most = maxOf(most, vs.positions.size)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, positionBuffers[i])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vs.positions.size * 4, null, GLES30.GL_DYNAMIC_DRAW)
            val uv = floats(vs.uvs)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, uvBuffers[i])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vs.uvs.size * 4, uv, GLES30.GL_STATIC_DRAW)
        }
        upload = ByteBuffer.allocateDirect(maxOf(most, 3) * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

        GLES30.glGenBuffers(indexBuffers.size, indexBuffers, 0)
        GLES30.glGenVertexArrays(arrays.size, arrays, 0)
        for ((i, p) in model.primitives.withIndex()) {
            GLES30.glBindVertexArray(arrays[i])
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, positionBuffers[p.vertices])
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, uvBuffers[p.vertices])
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 0, 0)
            val idx = ByteBuffer.allocateDirect(p.indices.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
            idx.put(p.indices).position(0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, indexBuffers[i])
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, p.indices.size * 4, idx, GLES30.GL_STATIC_DRAW)
        }
        GLES30.glBindVertexArray(0)

        GLES30.glGenTextures(textures.size, textures, 0)
        for ((i, t) in model.textures.withIndex()) {
            val bytes = model.images.getOrNull(t.image)?.bytes
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[i])
            val bitmap = bytes?.let { decode(it) }
            if (bitmap != null) {
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
                bitmap.recycle()
                GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
            } else {
                solid(0xFFFFFFFF.toInt())
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            }
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, t.wrapS)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, t.wrapT)
        }
        val one = IntArray(1)
        GLES30.glGenTextures(1, one, 0)
        white = one[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, white)
        solid(0xFFFFFFFF.toInt())
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
    }

    private fun solid(argb: Int) {
        val px = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        px.setPixel(0, 0, argb)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, px, 0)
        px.recycle()
    }

    /** A picture decoded without premultiplying, so partly clear texels keep their colour. */
    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_TEXTURE) sample *= 2
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = false
            inSampleSize = sample
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun floats(a: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().also { it.put(a).position(0) }

    fun draw(rig: AvatarRig, mvp: FloatArray) {
        GLES30.glUseProgram(program)
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glFrontFace(GLES30.GL_CCW)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        for ((i, pos) in rig.positions.withIndex()) {
            upload.clear()
            upload.put(pos).position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, positionBuffers[i])
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, pos.size * 4, upload)
        }
        // Solid parts first, then see-through ones over them.
        for (pass in 0..1) {
            for ((i, p) in model.primitives.withIndex()) {
                val blend = p.alpha == AvatarAlpha.BLEND
                if (blend != (pass == 1)) continue
                if (p.doubleSided) GLES30.glDisable(GLES30.GL_CULL_FACE) else GLES30.glEnable(GLES30.GL_CULL_FACE)
                if (blend) {
                    GLES30.glEnable(GLES30.GL_BLEND)
                    GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                    GLES30.glDepthMask(false)
                } else {
                    GLES30.glDisable(GLES30.GL_BLEND)
                    GLES30.glDepthMask(true)
                }
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (p.texture >= 0) textures[p.texture] else white)
                GLES30.glUniform4f(uColor, p.color[0], p.color[1], p.color[2], p.color[3])
                GLES30.glUniform1i(uMode, p.alpha.ordinal)
                GLES30.glUniform1f(uCutoff, p.cutoff)
                GLES30.glBindVertexArray(arrays[i])
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, p.indices.size, GLES30.GL_UNSIGNED_INT, 0)
            }
        }
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun release() {
        GLES30.glDeleteProgram(program)
        GLES30.glDeleteBuffers(positionBuffers.size, positionBuffers, 0)
        GLES30.glDeleteBuffers(uvBuffers.size, uvBuffers, 0)
        GLES30.glDeleteBuffers(indexBuffers.size, indexBuffers, 0)
        GLES30.glDeleteVertexArrays(arrays.size, arrays, 0)
        GLES30.glDeleteTextures(textures.size, textures, 0)
        GLES30.glDeleteTextures(1, intArrayOf(white), 0)
    }

    private companion object {
        /** Pictures bigger than this are shrunk (halved) when read, to keep memory small. */
        const val MAX_TEXTURE = 2048

        const val VERTEX = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
uniform mat4 uMvp;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

        // The file's lighting is in its textures, so this only looks them up. Colours are written
        // premultiplied, which is what a TextureView composes.
        const val FRAGMENT = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uTex;
uniform vec4 uColor;
uniform int uMode;
uniform float uCutoff;
out vec4 outColor;
void main() {
    vec4 c = texture(uTex, vUv) * uColor;
    if (uMode == 1 && c.a < uCutoff) discard;
    if (uMode != 2) c.a = 1.0;
    outColor = vec4(c.rgb * c.a, c.a);
}
"""

        fun link(vertex: String, fragment: String): Int {
            val v = compile(GLES30.GL_VERTEX_SHADER, vertex)
            val f = compile(GLES30.GL_FRAGMENT_SHADER, fragment)
            val p = GLES30.glCreateProgram()
            GLES30.glAttachShader(p, v)
            GLES30.glAttachShader(p, f)
            GLES30.glLinkProgram(p)
            GLES30.glDeleteShader(v)
            GLES30.glDeleteShader(f)
            val ok = IntArray(1)
            GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "avatar shader did not link: " + GLES30.glGetProgramInfoLog(p) }
            return p
        }

        fun compile(type: Int, source: String): Int {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, source)
            GLES30.glCompileShader(s)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "avatar shader did not compile: " + GLES30.glGetShaderInfoLog(s) }
            return s
        }
    }
}

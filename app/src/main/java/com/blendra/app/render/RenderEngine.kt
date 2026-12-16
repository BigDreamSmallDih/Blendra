package com.blendra.app.render

import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import com.blendra.app.camera.OrbitCameraState
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper

/**
 * Owns the Filament engine-level objects for one viewport and drives the
 * render loop.
 *
 * Lifecycle: [attachTo] once, [resume]/[pause] with the Activity, [destroy]
 * once. Everything must be called on the main thread (Filament's Java API is
 * not thread safe).
 *
 * The loop runs only while [resume]d, the surface exists and the engine is not
 * destroyed; `running` guarantees at most one Choreographer callback is queued,
 * so loops can never be duplicated.
 */
class RenderEngine {

    companion object {
        init {
            // Loads libfilament-jni.so. Filament's Engine does not do this
            // itself; without it Engine.create() throws UnsatisfiedLinkError.
            Filament.init()
        }
    }

    val engine: Engine = Engine.create(Engine.Backend.OPENGL)
    val renderer: Renderer = engine.createRenderer()
    val scene: Scene = engine.createScene()
    val view: View = engine.createView()
    private val cameraEntity: Int = EntityManager.get().create()
    val camera: Camera = engine.createCamera(cameraEntity)

    /** Called once per frame, before rendering, with the elapsed seconds since the previous frame. */
    var onFrame: ((deltaSeconds: Float) -> Unit)? = null

    /** Current viewport size in pixels (0 until the surface has been laid out). */
    var viewportWidth = 0
        private set
    var viewportHeight = 0
        private set

    private var swapChain: SwapChain? = null
    private var uiHelper: UiHelper? = null
    private var displayHelper: DisplayHelper? = null
    private val choreographer: Choreographer = Choreographer.getInstance()

    private var aspect = 1.0
    private var lastFrameNanos = 0L
    private var running = false
    private var destroyed = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running || destroyed) return
            choreographer.postFrameCallback(this)

            val dt = if (lastFrameNanos == 0L) 0f
            else ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.1f)
            lastFrameNanos = frameTimeNanos
            onFrame?.invoke(dt)

            val chain = swapChain ?: return
            if (renderer.beginFrame(chain, frameTimeNanos)) {
                renderer.render(view)
                renderer.endFrame()
            }
        }
    }

    init {
        view.scene = scene
        view.camera = camera
        renderer.clearOptions = renderer.clearOptions.apply {
            clear = true
            // Linear values (~sRGB 61,61,64): the neutral dark grey Blender uses for its viewport.
            clearColor = floatArrayOf(0.047f, 0.047f, 0.051f, 1.0f)
        }
        updateProjection()
    }

    /** Connects the renderer to [surfaceView]. Surface create/destroy/resize are handled by [UiHelper]. */
    fun attachTo(surfaceView: SurfaceView) {
        check(uiHelper == null) { "attachTo called twice" }
        val display = DisplayHelper(surfaceView.context)
        displayHelper = display
        val helper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        helper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface)
                display.attach(renderer, surfaceView.display)
            }

            override fun onDetachedFromSurface() {
                display.detach()
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                }
                swapChain = null
            }

            override fun onResized(width: Int, height: Int) {
                view.viewport = Viewport(0, 0, width, height)
                viewportWidth = width
                viewportHeight = height
                aspect = width.toDouble() / height.coerceAtLeast(1)
                updateProjection()
            }
        }
        uiHelper = helper
        helper.attachTo(surfaceView)
    }

    /** Starts rendering (idempotent). Call from the Activity's resume. */
    fun resume() {
        if (destroyed) return
        if (!running) {
            running = true
            lastFrameNanos = 0L
            choreographer.postFrameCallback(frameCallback)
        }
    }

    /** Stops rendering (idempotent). Call from the Activity's pause. */
    fun pause() {
        running = false
        choreographer.removeFrameCallback(frameCallback)
    }

    /** Stops rendering and releases every native resource owned here. Idempotent. */
    fun destroy() {
        if (destroyed) return
        pause()
        destroyed = true
        onFrame = null
        uiHelper?.detach()
        displayHelper?.detach()
        swapChain?.let { engine.destroySwapChain(it) }
        swapChain = null
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }

    private fun updateProjection() {
        camera.setProjection(OrbitCameraState.FOV_DEGREES.toDouble(), aspect, 0.05, 200.0, Camera.Fov.VERTICAL)
    }
}

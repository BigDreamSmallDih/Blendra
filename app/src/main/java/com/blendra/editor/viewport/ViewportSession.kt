package com.blendra.editor.viewport

import android.view.SurfaceView
import com.blendra.editor.camera.CameraController
import com.blendra.editor.material.MaterialLibrary
import com.blendra.editor.objects.ObjectManager
import com.blendra.editor.picking.ObjectPicker
import com.blendra.editor.render.EditorLighting
import com.blendra.editor.render.GroundGrid
import com.blendra.editor.render.RenderEngine
import com.blendra.editor.render.SelectionHighlight
import com.blendra.editor.objects.SpawnPlacement
import com.blendra.editor.scene.ObjectKind
import com.blendra.editor.scene.SceneListener
import com.blendra.editor.scene.SceneManager
import com.blendra.editor.scene.SceneObject
import com.blendra.editor.transform.Transform

/**
 * Composition root of the 3D viewport: creates the render engine and every
 * system that lives in it, wires them together, and tears them down in the
 * right order. UI code talks to this class only.
 */
class ViewportSession {

    private val renderEngine = RenderEngine()
    private val materials = MaterialLibrary(renderEngine.engine)
    val sceneManager = SceneManager()
    private val lighting = EditorLighting(renderEngine.engine, renderEngine.scene)
    private val grid = GroundGrid(renderEngine.engine, renderEngine.scene, materials.unlit)
    private val objects = ObjectManager(renderEngine.engine, renderEngine.scene, materials, sceneManager)
    private val highlight = SelectionHighlight(
        renderEngine.engine, renderEngine.scene, materials.unlit, sceneManager, objects,
    )
    private val cameraController = CameraController(renderEngine.camera)
    private val picker = ObjectPicker(renderEngine.view, sceneManager)
    private var selectionListener: SceneListener? = null
    private var destroyed = false

    private val touchCallbacks = object : ViewportTouchHandler.Callbacks {
        override fun onOrbit(dxPx: Float, dyPx: Float) = cameraController.orbitBy(dxPx, dyPx)
        override fun onZoom(scaleFactor: Float) = cameraController.zoomBy(scaleFactor)
        override fun onTap(xPx: Float, yPx: Float) = picker.pickAt(xPx.toInt(), yPx.toInt())
    }

    init {
        // The default cube rests on the grid (its bottom face at y = 0).
        objects.create(ObjectKind.CUBE, Transform(position = SpawnPlacement.positionFor(0)))
        renderEngine.onFrame = { dt -> cameraController.update(dt) }
    }

    /**
     * Invoked on the main thread when the selection changes, and when the
     * selected object's transform changes. Receives null when nothing is selected.
     */
    fun setOnSelectedObjectChanged(callback: ((SceneObject?) -> Unit)?) {
        selectionListener?.let { sceneManager.removeListener(it) }
        selectionListener = callback?.let { cb ->
            object : SceneListener {
                override fun onSelectionChanged(previousId: Int?, currentId: Int?) {
                    cb(currentId?.let { sceneManager[it] })
                }

                override fun onTransformChanged(obj: SceneObject) {
                    if (obj.id == sceneManager.selectedId) cb(obj)
                }
            }.also { sceneManager.addListener(it) }
        }
    }

    /** Adds a primitive next to the existing objects and selects it. */
    fun addObject(kind: ObjectKind): SceneObject {
        val position = SpawnPlacement.positionFor(sceneManager.objects.size)
        val obj = objects.create(kind, Transform(position = position))
        sceneManager.select(obj.id)
        return obj
    }

    /** Deletes the selected object. Returns false when nothing is selected. */
    fun deleteSelected(): Boolean {
        val id = sceneManager.selectedId ?: return false
        return objects.remove(id)
    }

    fun setTransform(id: Int, transform: Transform) {
        sceneManager.setTransform(id, transform)
    }

    fun attachTo(surfaceView: SurfaceView) {
        renderEngine.attachTo(surfaceView)
        surfaceView.setOnTouchListener(ViewportTouchHandler(surfaceView.context, touchCallbacks))
    }

    fun detachFrom(surfaceView: SurfaceView) {
        surfaceView.setOnTouchListener(null)
    }

    fun resume() = renderEngine.resume()

    fun pause() = renderEngine.pause()

    /** Releases everything. Order matters: users of materials/scene first, the Engine last. */
    fun destroy() {
        if (destroyed) return
        destroyed = true
        renderEngine.pause()
        setOnSelectedObjectChanged(null)
        picker.destroy()
        highlight.destroy()
        objects.destroy()
        grid.destroy()
        lighting.destroy()
        materials.destroy()
        renderEngine.destroy()
    }
}

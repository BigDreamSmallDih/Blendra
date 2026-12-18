package com.blendra.app.render

import com.blendra.app.objects.ObjectManager
import com.blendra.app.scene.SceneListener
import com.blendra.app.scene.SceneManager
import com.blendra.app.scene.SceneObject
import com.blendra.app.transform.Vec3
import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.Scene as FilamentScene

/**
 * Visual feedback for the selected object: the object is tinted orange (via
 * [ObjectManager.setHighlighted]) and a wireframe box, slightly larger than
 * the object's unit bounds, is drawn around it.
 */
class SelectionHighlight(
    engine: Engine,
    scene: FilamentScene,
    unlit: Material,
    private val sceneManager: SceneManager,
    private val objects: ObjectManager,
) : SceneListener {

    private val outline = LineMesh(
        engine, scene, unlit, BOX_POSITIONS, BOX_INDICES, floatArrayOf(1.0f, 0.62f, 0.15f, 1f), visible = false,
    )

    init {
        sceneManager.addListener(this)
    }

    /** While true the tint and the outline box are hidden (used for clean screenshots). */
    var suppressed: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            val id = sceneManager.selectedId ?: return
            val obj = sceneManager[id] ?: return
            objects.setHighlighted(id, !value)
            outline.isVisible = !value && obj.visible
        }

    override fun onSelectionChanged(previousId: Int?, currentId: Int?) {
        previousId?.let { objects.setHighlighted(it, false) }
        val obj = currentId?.let { sceneManager[it] }
        if (obj == null) {
            outline.isVisible = false
        } else {
            objects.setHighlighted(obj.id, !suppressed)
            placeOutline(obj)
            outline.isVisible = obj.visible && !suppressed
        }
    }

    override fun onVisibilityChanged(obj: SceneObject) {
        if (obj.id == sceneManager.selectedId) outline.isVisible = obj.visible && !suppressed
    }

    override fun onTransformChanged(obj: SceneObject) {
        if (obj.id == sceneManager.selectedId) placeOutline(obj)
    }

    private fun placeOutline(obj: SceneObject) {
        val s = obj.transform.scale
        val padded = obj.transform.copy(scale = Vec3(s.x * PAD, s.y * PAD, s.z * PAD))
        outline.setTransform(padded.toMatrix())
    }

    fun destroy() {
        sceneManager.removeListener(this)
        outline.destroy()
    }

    private companion object {
        const val PAD = 1.02f
        const val H = 0.5f
        val BOX_POSITIONS = floatArrayOf(
            -H, -H, -H, H, -H, -H, H, -H, H, -H, -H, H,
            -H, H, -H, H, H, -H, H, H, H, -H, H, H,
        )
        val BOX_INDICES = shortArrayOf(
            0, 1, 1, 2, 2, 3, 3, 0,
            4, 5, 5, 6, 6, 7, 7, 4,
            0, 4, 1, 5, 2, 6, 3, 7,
        )
    }
}

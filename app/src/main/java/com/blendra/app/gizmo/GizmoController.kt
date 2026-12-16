package com.blendra.app.gizmo

import com.blendra.app.camera.ScreenProjection
import com.blendra.app.scene.SceneManager
import com.blendra.app.transform.RotationMath
import com.blendra.app.transform.Transform
import com.blendra.app.transform.TransformEditor
import com.blendra.app.transform.Vec3

/**
 * Direct manipulation of the selected object with the current [tool]:
 * drag an axis handle to move or scale along it, drag a ring to rotate about
 * its axis. Works in world axes. Pure Kotlin (no Android types).
 */
class GizmoController(
    private val sceneManager: SceneManager,
    private val projection: () -> ScreenProjection?,
    private val density: () -> Float,
    /** Called once when a drag ends with a changed transform (for undo history). */
    private val onDragFinished: (id: Int, before: Transform, after: Transform) -> Unit = { _, _, _ -> },
) {
    var tool: EditorTool = EditorTool.SELECT
        set(value) {
            field = value
            onUp()
        }

    /** Axis being dragged (0..2) or -1. */
    var activeAxis: Int = -1
        private set
    private var activeSample = -1
    private var dragObjectId = -1
    private var dragStart: Transform? = null

    /** Gizmo geometry for the current selection, or null when nothing should be drawn. */
    fun layout(): GizmoLayout? {
        if (tool == EditorTool.SELECT) return null
        val obj = sceneManager.selectedId?.let { sceneManager[it] } ?: return null
        if (!obj.visible) return null
        val proj = projection() ?: return null
        return GizmoLayout.build(proj, obj.transform.position, LENGTH_DP * density())
    }

    /** Starts a drag if ([x], [y]) hits a handle. Returns true when the gizmo consumed the touch. */
    fun onDown(x: Float, y: Float): Boolean {
        val layout = layout() ?: return false
        val radius = HIT_DP * density()
        when (tool) {
            EditorTool.MOVE, EditorTool.SCALE -> {
                activeAxis = layout.hitAxis(x, y, radius)
                activeSample = -1
            }
            EditorTool.ROTATE -> {
                val hit = layout.hitRing(x, y, radius)
                activeAxis = hit?.axis ?: -1
                activeSample = hit?.sample ?: -1
            }
            EditorTool.SELECT -> activeAxis = -1
        }
        if (activeAxis >= 0) {
            val id = sceneManager.selectedId
            dragObjectId = id ?: -1
            dragStart = id?.let { sceneManager[it]?.transform }
        }
        return activeAxis >= 0
    }

    fun onDrag(dx: Float, dy: Float) {
        if (activeAxis < 0) return
        val id = sceneManager.selectedId ?: return
        val obj = sceneManager[id] ?: return
        val layout = layout() ?: return
        val t = obj.transform
        val updated: Transform = when (tool) {
            EditorTool.MOVE -> {
                val d = layout.axisDelta(activeAxis, dx, dy)
                t.copy(position = add(t.position, activeAxis, d))
            }
            EditorTool.SCALE -> {
                val d = layout.axisDelta(activeAxis, dx, dy)
                TransformEditor.set(t, com.blendra.app.transform.TransformMode.SCALE, activeAxis, component(t.scale, activeAxis) + d)
            }
            EditorTool.ROTATE -> {
                val angle = layout.ringAngle(activeAxis, activeSample, dx, dy)
                val m = RotationMath.multiply(RotationMath.fromAxisAngle(activeAxis, angle), RotationMath.fromEuler(t.rotationDegrees))
                t.copy(rotationDegrees = RotationMath.toEulerDegrees(m))
            }
            EditorTool.SELECT -> return
        }
        sceneManager.setTransform(id, updated)
    }

    fun onUp() {
        val start = dragStart
        val end = sceneManager[dragObjectId]?.transform
        if (activeAxis >= 0 && start != null && end != null && start != end) onDragFinished(dragObjectId, start, end)
        activeAxis = -1
        activeSample = -1
        dragObjectId = -1
        dragStart = null
    }

    private fun add(v: Vec3, axis: Int, d: Float) = when (axis) {
        0 -> v.copy(x = (v.x + d).coerceIn(-TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION))
        1 -> v.copy(y = (v.y + d).coerceIn(-TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION))
        else -> v.copy(z = (v.z + d).coerceIn(-TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION))
    }

    private fun component(v: Vec3, axis: Int) = when (axis) { 0 -> v.x; 1 -> v.y; else -> v.z }

    companion object {
        const val LENGTH_DP = 80f
        const val HIT_DP = 22f
    }
}

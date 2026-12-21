package com.blendra.app.viewport

import com.blendra.app.camera.CameraBasis
import com.blendra.app.gizmo.EditorTool
import com.blendra.app.gizmo.GizmoLayout
import com.blendra.app.scene.SceneObject

/** Everything the UI needs to know about the scene content. */
data class SceneSnapshot(
    val objects: List<SceneObject>,
    val selectedId: Int?,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
) {
    val selected: SceneObject? get() = objects.firstOrNull { it.id == selectedId }
}

/** What the transform gizmo overlay has to draw (coordinates are viewport pixels). */
data class GizmoFrame(val tool: EditorTool, val layout: GizmoLayout, val activeAxis: Int)

/** Per-frame view state for overlays: camera axes (navigation gizmo) and the transform gizmo. */
data class ViewInfo(val basis: CameraBasis, val gizmo: GizmoFrame?, val edit: EditOverlay? = null)

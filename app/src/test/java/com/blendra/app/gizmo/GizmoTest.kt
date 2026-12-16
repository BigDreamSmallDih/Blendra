package com.blendra.app.gizmo

import com.blendra.app.camera.OrbitCameraState
import com.blendra.app.camera.ScreenProjection
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.SceneManager
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GizmoTest {
    private val scene = SceneManager()
    private val camera = OrbitCameraState()
    private val gizmo = GizmoController(
        scene,
        projection = { ScreenProjection.of(camera, 1920f, 1080f) },
        density = { 1f },
    )
    private val id = scene.register("Cube", Transform(), 1, ObjectKind.CUBE).id

    private fun selectObject() = scene.select(id)

    @Test fun noLayoutWithoutSelectionOrToolOrWhenHidden() {
        gizmo.tool = EditorTool.MOVE
        assertNull(gizmo.layout()) // nothing selected
        selectObject()
        assertNotNull(gizmo.layout())
        gizmo.tool = EditorTool.SELECT
        assertNull(gizmo.layout())
        gizmo.tool = EditorTool.MOVE
        scene.setVisible(id, false)
        assertNull(gizmo.layout())
    }

    @Test fun handleLengthOnScreenIsConstant() {
        selectObject(); gizmo.tool = EditorTool.MOVE
        val near = gizmo.layout()!!
        camera.zoom(0.5f); repeat(200) { camera.step(1f / 60f) } // farther away
        val far = gizmo.layout()!!
        fun len(l: GizmoLayout, a: Int) = Math.hypot((l.tips[a].x - l.origin.x).toDouble(), (l.tips[a].y - l.origin.y).toDouble())
        // Axis 1 (up) is nearly perpendicular to the view direction, so it keeps its full length.
        assertEquals(len(near, 1), len(far, 1), 6.0)
        assertTrue(far.axisLength > near.axisLength) // same pixels cover more world units when far
    }

    @Test fun moveDragAlongTheHandleMovesByAxisLength() {
        selectObject(); gizmo.tool = EditorTool.MOVE
        val l = gizmo.layout()!!
        val tip = l.tips[0]
        assertTrue(gizmo.onDown(tip.x, tip.y))
        assertEquals(0, gizmo.activeAxis)
        gizmo.onDrag(tip.x - l.origin.x, tip.y - l.origin.y)
        assertEquals(l.axisLength, scene[id]!!.transform.position.x, 1e-3f)
        assertEquals(0f, scene[id]!!.transform.position.y, 1e-5f)
        gizmo.onUp()
        assertEquals(-1, gizmo.activeAxis)
    }

    @Test fun touchAwayFromHandlesIsNotConsumed() {
        selectObject(); gizmo.tool = EditorTool.MOVE
        assertFalse(gizmo.onDown(5f, 5f))
        gizmo.onDrag(10f, 10f) // no active handle: nothing happens
        assertEquals(Vec3.ZERO, scene[id]!!.transform.position)
    }

    @Test fun scaleDragGrowsAndIsClamped() {
        selectObject(); gizmo.tool = EditorTool.SCALE
        val l = gizmo.layout()!!
        val tip = l.tips[0]
        assertTrue(gizmo.onDown(tip.x, tip.y))
        gizmo.onDrag(tip.x - l.origin.x, tip.y - l.origin.y)
        assertTrue(scene[id]!!.transform.scale.x > 1f)
        repeat(5) { gizmo.onDrag(-5000f, 0f) }
        assertEquals(0.1f, scene[id]!!.transform.scale.x, 1e-6f)
    }

    @Test fun ringDragRotatesAboutThatAxis() {
        selectObject(); gizmo.tool = EditorTool.ROTATE
        val l = gizmo.layout()!!
        val k = 6 // 45 degrees around the Y ring; this point is not on the other rings
        val p = l.rings[1][k]
        assertTrue(gizmo.onDown(p.x, p.y))
        assertEquals(1, gizmo.activeAxis)
        val a = l.rings[1][k - 1]; val b = l.rings[1][k + 1]
        gizmo.onDrag(b.x - a.x, b.y - a.y) // one "step" along the tangent = 15 degrees
        val r = scene[id]!!.transform.rotationDegrees
        assertEquals(15f, r.y, 0.05f)
        assertEquals(0f, r.x, 0.05f); assertEquals(0f, r.z, 0.05f)
    }

    @Test fun switchingToolCancelsActiveDrag() {
        selectObject(); gizmo.tool = EditorTool.MOVE
        val tip = gizmo.layout()!!.tips[1]
        gizmo.onDown(tip.x, tip.y)
        gizmo.tool = EditorTool.ROTATE
        assertEquals(-1, gizmo.activeAxis)
    }
}

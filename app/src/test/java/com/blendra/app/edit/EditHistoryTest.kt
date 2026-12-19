package com.blendra.app.edit

import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.scene.SceneManager
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Applies history commands to a real [SceneManager], like the viewport session does with Filament. */
private class SceneOps(val scene: SceneManager) : EditOps {
    override fun create(spec: ObjectSpec) {
        scene.register(spec.name, spec.transform, entity = spec.id + 1000, kind = spec.kind, id = spec.id, visible = spec.visible, material = spec.material)
    }
    override fun remove(id: Int) { scene.remove(id) }
    override fun setTransform(id: Int, transform: Transform) { scene.setTransform(id, transform) }
    override fun rename(id: Int, name: String) { scene.rename(id, name) }
    override fun setVisible(id: Int, visible: Boolean) { scene.setVisible(id, visible) }
    override fun setMaterial(id: Int, material: ObjectMaterial) { scene.setMaterial(id, material) }
    override fun replaceMesh(id: Int, mesh: com.blendra.app.scene.CustomMesh, transform: Transform) { scene.replaceMesh(id, mesh, transform) }
    override fun select(id: Int?) = scene.select(id)
}

class EditHistoryTest {
    private var now = 0L
    private val scene = SceneManager()
    private val ops = SceneOps(scene)
    private val history = EditHistory(limit = 5, mergeWindowMs = 800, clock = { now })

    private fun addObject(name: String = "Cube", at: Transform = Transform()): Int {
        val o = scene.register(name, at, entity = 7, kind = ObjectKind.CUBE)
        history.record(AddObject(o.toSpec()))
        return o.id
    }

    @Test fun addIsUndoneAndRedoneWithSameIdAndName() {
        val id = addObject("Cube.001", Transform(position = Vec3(1f, 2f, 3f)))
        assertTrue(history.undo(ops))
        assertNull(scene[id])
        assertTrue(history.redo(ops))
        assertEquals("Cube.001", scene[id]?.name)
        assertEquals(1f, scene[id]?.transform?.position?.x)
        assertEquals(id, scene.selectedId)
    }

    @Test fun deleteUndoRestoresEverythingAndSelects() {
        val id = addObject("Sphere", Transform(scale = Vec3(2f, 2f, 2f)))
        scene.setVisible(id, false)
        val spec = scene[id]!!.toSpec()
        scene.remove(id)
        history.record(DeleteObject(spec))
        history.undo(ops)
        val back = scene[id]!!
        assertEquals("Sphere", back.name)
        assertEquals(2f, back.transform.scale.x)
        assertFalse(back.visible)
        assertEquals(id, scene.selectedId)
        history.redo(ops)
        assertNull(scene[id])
    }

    @Test fun restoredIdIsNotHandedOutAgain() {
        val id = addObject()
        history.undo(ops); history.redo(ops)
        val next = scene.register("Other", Transform(), 9, ObjectKind.CUBE)
        assertTrue(next.id != id)
    }

    @Test fun laterEditsStillWorkAfterDeleteAndRestore() {
        val id = addObject()
        now = 10_000
        val moved = Transform(position = Vec3(5f, 0f, 0f))
        scene.setTransform(id, moved)
        history.record(TransformChange(id, Transform(), moved))
        now = 20_000
        val spec = scene[id]!!.toSpec()
        scene.remove(id); history.record(DeleteObject(spec))
        history.undo(ops)                        // restore
        history.undo(ops)                        // undo the move
        assertEquals(0f, scene[id]!!.transform.position.x)
        history.undo(ops)                        // undo the add
        assertNull(scene[id])
        assertFalse(history.canUndo)
        assertTrue(history.canRedo)
    }

    @Test fun editsWithinWindowMergeIntoOneStep() {
        val id = addObject()
        now = 10_000
        var t = Transform()
        repeat(3) { i ->
            val before = t
            t = t.copy(position = Vec3((i + 1) * 0.25f, 0f, 0f))
            scene.setTransform(id, t)
            history.record(TransformChange(id, before, t))
            now += 200
        }
        history.undo(ops) // one undo reverts all three taps
        assertEquals(0f, scene[id]!!.transform.position.x)
        assertTrue(history.canUndo) // the add is still there
    }

    @Test fun editsOutsideWindowAreSeparateSteps() {
        val id = addObject()
        now = 10_000
        val a = Transform(position = Vec3(1f, 0f, 0f))
        scene.setTransform(id, a); history.record(TransformChange(id, Transform(), a))
        now = 12_000
        val b = Transform(position = Vec3(2f, 0f, 0f))
        scene.setTransform(id, b); history.record(TransformChange(id, a, b))
        history.undo(ops)
        assertEquals(1f, scene[id]!!.transform.position.x)
    }

    @Test fun newEditAfterUndoDoesNotMergeIntoOlderStepAndClearsRedo() {
        val id = addObject()
        now = 10_000
        val a = Transform(position = Vec3(1f, 0f, 0f))
        scene.setTransform(id, a); history.record(TransformChange(id, Transform(), a))
        history.undo(ops)
        assertTrue(history.canRedo)
        now = 10_100 // within the window of the undone step
        val c = Transform(position = Vec3(3f, 0f, 0f))
        scene.setTransform(id, c); history.record(TransformChange(id, Transform(), c))
        assertFalse(history.canRedo)
        history.undo(ops)
        assertTrue("the add must survive", scene[id] != null)
    }

    @Test fun renameTypingMergesAndUndoRestoresOriginalName() {
        val id = addObject("Cube")
        now = 10_000
        var name = "Cube"
        for (next in listOf("M", "My", "My box")) {
            val before = name; name = next
            scene.rename(id, name); history.record(RenameChange(id, before, name))
            now += 100
        }
        history.undo(ops)
        assertEquals("Cube", scene[id]!!.name)
        history.redo(ops)
        assertEquals("My box", scene[id]!!.name)
    }

    @Test fun visibilityIsUndoable() {
        val id = addObject()
        scene.setVisible(id, false); history.record(VisibilityChange(id, true, false))
        history.undo(ops)
        assertTrue(scene[id]!!.visible)
    }

    @Test fun limitDropsOldestSteps() {
        repeat(8) { now += 5_000; addObject("O$it") }
        var undone = 0
        while (history.undo(ops)) undone++
        assertEquals(5, undone)
        assertEquals(3, scene.objects.size) // the three oldest adds can no longer be undone
    }

    @Test fun emptyHistoryDoesNothing() {
        assertFalse(history.undo(ops)); assertFalse(history.redo(ops))
        assertFalse(history.canUndo); assertFalse(history.canRedo)
        history.clear()
        assertNotNull(history)
    }
}

package com.blendra.app.scene

import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneManagerTest {
    private fun SceneManager.add(name: String, entity: Int) =
        register(name, Transform(), entity, ObjectKind.CUBE)

    @Test fun idsAreUniqueAndNeverReused() {
        val sm = SceneManager()
        val a = sm.add("A", 10)
        val b = sm.add("B", 11)
        assertNotEquals(a.id, b.id)
        sm.remove(b.id)
        val c = sm.add("C", 12)
        assertNotEquals(b.id, c.id)
        assertNotEquals(a.id, c.id)
    }

    @Test fun storesNameAndTransform() {
        val sm = SceneManager()
        val t = Transform(position = Vec3(1f, 2f, 3f))
        val obj = sm.register("Box", t, 5, ObjectKind.CUBE)
        assertEquals("Box", sm[obj.id]?.name)
        assertEquals(t, sm[obj.id]?.transform)
        sm.rename(obj.id, "Renamed")
        sm.setTransform(obj.id, Transform(position = Vec3(9f, 9f, 9f)))
        assertEquals("Renamed", sm[obj.id]?.name)
        assertEquals(9f, sm[obj.id]?.transform?.position?.x)
    }

    @Test fun findByEntityIgnoresZeroAndUnknown() {
        val sm = SceneManager()
        val a = sm.add("A", 42)
        assertEquals(a.id, sm.findByEntity(42)?.id)
        assertNull(sm.findByEntity(0))
        assertNull(sm.findByEntity(99))
    }

    @Test fun selectionTracksAndClears() {
        val sm = SceneManager()
        val a = sm.add("A", 1)
        sm.select(a.id)
        assertEquals(a.id, sm.selectedId)
        sm.select(null)
        assertNull(sm.selectedId)
    }

    @Test fun selectingUnknownIdIsIgnored() {
        val sm = SceneManager()
        val a = sm.add("A", 1)
        sm.select(a.id)
        sm.select(1234)
        assertEquals(a.id, sm.selectedId)
    }

    @Test fun removingSelectedObjectClearsSelectionBeforeRemoval() {
        val sm = SceneManager()
        val a = sm.add("A", 1)
        val events = ArrayList<String>()
        sm.addListener(object : SceneListener {
            override fun onSelectionChanged(previousId: Int?, currentId: Int?) {
                events += "select:$previousId->$currentId"
                assertTrue("object must still exist during deselect", sm[a.id] != null)
            }
            override fun onObjectRemoved(obj: SceneObject) { events += "removed:${obj.id}" }
        })
        sm.select(a.id)
        assertTrue(sm.remove(a.id) != null)
        assertEquals(listOf("select:null->${a.id}", "select:${a.id}->null", "removed:${a.id}"), events)
        assertNull(sm.selectedId)
        assertNull(sm[a.id])
    }

    @Test fun removeUnknownReturnsNull() {
        assertNull(SceneManager().remove(7))
    }

    @Test fun transformChangeNotifiesListener() {
        val sm = SceneManager()
        val a = sm.add("A", 1)
        var seen: SceneObject? = null
        sm.addListener(object : SceneListener {
            override fun onTransformChanged(obj: SceneObject) { seen = obj }
        })
        assertTrue(sm.setTransform(a.id, Transform(position = Vec3(1f, 0f, 0f))))
        assertEquals(1f, seen?.transform?.position?.x)
        assertFalse(sm.setTransform(999, Transform()))
    }

    @Test fun visibilityAndRenameNotifyAndPersist() {
        val sm = SceneManager()
        val a = sm.add("A", 1)
        val seen = ArrayList<String>()
        sm.addListener(object : SceneListener {
            override fun onVisibilityChanged(obj: SceneObject) { seen += "vis:${obj.visible}" }
            override fun onObjectRenamed(obj: SceneObject) { seen += "name:${obj.name}" }
        })
        assertTrue(sm[a.id]!!.visible)
        sm.setVisible(a.id, false)
        sm.setVisible(a.id, false) // no change, no event
        sm.rename(a.id, "B")
        assertEquals(listOf("vis:false", "name:B"), seen)
        assertFalse(sm[a.id]!!.visible)
        assertFalse(sm.setVisible(99, true))
    }

    @Test fun explicitIdRestoresObjectAndKeepsCounterAhead() {
        val sm = SceneManager()
        val a = sm.add("A", 1)
        sm.remove(a.id)
        val restored = sm.register("A", Transform(), 2, ObjectKind.CUBE, id = a.id, visible = false)
        assertEquals(a.id, restored.id)
        assertFalse(restored.visible)
        val fresh = sm.add("B", 3)
        assertTrue(fresh.id > a.id)
        val far = sm.register("F", Transform(), 4, ObjectKind.CUBE, id = 50)
        assertEquals(50, far.id)
        assertTrue(sm.add("C", 5).id > 50)
    }

    @Test(expected = IllegalArgumentException::class) fun explicitIdInUseIsRejected() {
        val sm = SceneManager()
        val a = sm.add("A", 1)
        sm.register("Dup", Transform(), 2, ObjectKind.CUBE, id = a.id)
    }
}

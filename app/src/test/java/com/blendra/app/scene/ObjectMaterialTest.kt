package com.blendra.app.scene

import com.blendra.app.edit.MaterialChange
import com.blendra.app.edit.EditHistory
import com.blendra.app.edit.EditOps
import com.blendra.app.edit.ObjectSpec
import com.blendra.app.storage.ExportItem
import com.blendra.app.storage.GlbExporter
import com.blendra.app.storage.Json
import com.blendra.app.storage.ProjectFile
import com.blendra.app.objects.Primitives
import com.blendra.app.transform.Transform
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObjectMaterialTest {
    @Test fun hexRoundTripsAndParses() {
        assertEquals("#FF8800", ObjectMaterial.DEFAULT.withColor("#ff8800")!!.hex())
        assertEquals("#BBBBBE", ObjectMaterial.DEFAULT.hex())
        assertNull(ObjectMaterial.parseHex("#12"))
        assertNull(ObjectMaterial.parseHex("#GG0000"))
        assertNotNull(ObjectMaterial.parseHex("00ff00"))
    }

    @Test fun linearConversionMatchesSrgb() {
        val white = ObjectMaterial(1f, 1f, 1f).linear()
        assertEquals(1f, white[0], 1e-5f)
        assertEquals(0.2140f, ObjectMaterial(0.5f, 0.5f, 0.5f).linear()[0], 1e-3f)
        assertEquals(0f, ObjectMaterial(0f, 0f, 0f).linear()[1], 1e-6f)
    }

    @Test(expected = IllegalArgumentException::class) fun outOfRangeIsRejected() { ObjectMaterial(1.1f, 0f, 0f) }

    @Test fun sceneManagerReportsMaterialChangesOnce() {
        val sm = SceneManager()
        var calls = 0
        sm.addListener(object : SceneListener { override fun onMaterialChanged(obj: SceneObject) { calls++ } })
        val o = sm.register("A", Transform(), 1, ObjectKind.CUBE)
        val red = ObjectMaterial(1f, 0f, 0f)
        assertTrue(sm.setMaterial(o.id, red)); assertTrue(sm.setMaterial(o.id, red))
        assertEquals(1, calls); assertEquals(red, sm[o.id]!!.material)
        assertTrue(!sm.setMaterial(99, red))
    }

    @Test fun projectKeepsMaterialsAndStillLoadsVersion1() {
        val spec = ObjectSpec(1, "Gold", ObjectKind.SPHERE, Transform(), true, ObjectMaterial(1f, 0.8431373f, 0f, 0.3f, 1f))
        val back = ProjectFile.decode(ProjectFile.encode(listOf(spec)))
        assertEquals("#FFD700", back[0].material.hex()); assertEquals(0.3f, back[0].material.roughness); assertEquals(1f, back[0].material.metallic)
        val v1 = """{"format":"blendra-project","version":1,"objects":[{"id":1,"name":"Old","kind":"CUBE","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]}]}"""
        assertEquals(ObjectMaterial.DEFAULT, ProjectFile.decode(v1)[0].material)
        val bad = """{"format":"blendra-project","version":2,"objects":[{"id":1,"name":"X","kind":"CUBE","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1],"material":{"color":"red"}}]}"""
        try { ProjectFile.decode(bad); throw AssertionError("accepted") } catch (_: ProjectFile.ProjectFormatException) {}
        val range = bad.replace("\"color\":\"red\"", "\"color\":\"#FF0000\",\"roughness\":2")
        try { ProjectFile.decode(range); throw AssertionError("accepted") } catch (_: ProjectFile.ProjectFormatException) {}
    }

    @Test fun glbHasOneMaterialPerDistinctLookAndSharedGeometry() {
        val red = ObjectMaterial(1f, 0f, 0f, 0.4f, 0f)
        fun item(n: String, m: ObjectMaterial) = ExportItem(n, Transform(), "Cube", Primitives.mesh(ObjectKind.CUBE), m)
        val bytes = GlbExporter.export(listOf(item("a", red), item("b", red), item("c", ObjectMaterial.DEFAULT)))
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val json = Json.parse(String(bytes, 20, b.getInt(12), Charsets.UTF_8)) as Map<*, *>
        val materials = json["materials"] as List<*>
        assertEquals(2, materials.size)
        assertEquals(listOf(1.0, 0.0, 0.0, 1.0), ((materials[0] as Map<*, *>)["pbrMetallicRoughness"] as Map<*, *>)["baseColorFactor"])
        assertEquals(2, (json["meshes"] as List<*>).size)
        assertEquals(3, (json["accessors"] as List<*>).size) // geometry is stored once
        val nodes = json["nodes"] as List<*>
        assertEquals((nodes[0] as Map<*, *>)["mesh"], (nodes[1] as Map<*, *>)["mesh"])
        assertTrue((nodes[0] as Map<*, *>)["mesh"] != (nodes[2] as Map<*, *>)["mesh"])
    }

    @Test fun materialUndoRestoresTheOldLookAndMergesQuickChanges() {
        val sm = SceneManager()
        val o = sm.register("A", Transform(), 1, ObjectKind.CUBE)
        val ops = object : EditOps {
            override fun create(spec: ObjectSpec) {}
            override fun remove(id: Int) {}
            override fun setTransform(id: Int, transform: Transform) {}
            override fun rename(id: Int, name: String) {}
            override fun setVisible(id: Int, visible: Boolean) {}
            override fun setMaterial(id: Int, material: ObjectMaterial) { sm.setMaterial(id, material) }
            override fun replaceMesh(id: Int, mesh: com.blendra.app.scene.CustomMesh, transform: com.blendra.app.transform.Transform) { sm.replaceMesh(id, mesh, transform) }
            override fun select(id: Int?) = sm.select(id)
        }
        var now = 0L
        val history = EditHistory(clock = { now })
        val a = ObjectMaterial(1f, 0f, 0f); val b = ObjectMaterial(0f, 1f, 0f)
        sm.setMaterial(o.id, a); history.record(MaterialChange(o.id, ObjectMaterial.DEFAULT, a))
        now = 100
        sm.setMaterial(o.id, b); history.record(MaterialChange(o.id, a, b))
        history.undo(ops)
        assertEquals(ObjectMaterial.DEFAULT, sm[o.id]!!.material)
        history.redo(ops)
        assertEquals(b, sm[o.id]!!.material)
    }
}

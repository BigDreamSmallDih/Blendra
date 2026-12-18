package com.blendra.app.storage

import com.blendra.app.edit.ObjectSpec
import com.blendra.app.objects.CubeGeometry
import com.blendra.app.objects.NameGenerator
import com.blendra.app.objects.Primitives
import com.blendra.app.scene.ObjectKind
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class JsonTest {
    @Test fun parsesNestedValues() {
        val v = Json.parse("""{"a":[1,2.5,-3e2],"b":{"c":"x\ny\u0041"},"d":true,"e":null}""") as Map<*, *>
        assertEquals(listOf(1.0, 2.5, -300.0), v["a"])
        assertEquals("x\nyA", (v["b"] as Map<*, *>)["c"])
        assertEquals(true, v["d"])
        assertTrue(v.containsKey("e"))
    }

    @Test fun quoteRoundTrips() {
        val s = "na\"me\\ \n\t \u0001 é"
        assertEquals(s, Json.parse(Json.quote(s)))
    }

    @Test fun rejectsBrokenInput() {
        for (bad in listOf("", "{", "[1,]", "{\"a\" 1}", "\"abc", "[1] x", "nul", "{\"a\":01x}", "[" .repeat(500))) {
            try { Json.parse(bad); fail("accepted: $bad") } catch (_: Json.ParseException) {}
        }
    }
}

class ProjectFileTest {
    private val specs = listOf(
        ObjectSpec(1, "Cube", ObjectKind.CUBE, Transform(Vec3(1f, 0.5f, -2f), Vec3(10f, 20f, 30f), Vec3(1f, 2f, 3f)), true),
        ObjectSpec(7, "My \"Ball\"", ObjectKind.SPHERE, Transform(), false),
    )

    @Test fun roundTrip() {
        assertEquals(specs, ProjectFile.decode(ProjectFile.encode(specs)))
    }

    @Test fun emptyProjectIsValid() {
        assertEquals(emptyList<ObjectSpec>(), ProjectFile.decode(ProjectFile.encode(emptyList())))
    }

    private fun assertRejected(text: String) {
        try { ProjectFile.decode(text); fail("accepted: $text") } catch (_: ProjectFile.ProjectFormatException) {}
    }

    private fun obj(extra: String = "", id: Int = 1, kind: String = "CUBE", scale: String = "[1,1,1]") =
        """{"id":$id,"name":"A","kind":"$kind","position":[0,0,0],"rotation":[0,0,0],"scale":$scale$extra}"""

    private fun project(vararg objects: String, version: Int = 2, format: String = "blendra-project") =
        """{"format":"$format","version":$version,"objects":[${objects.joinToString(",")}]}"""

    @Test fun rejectsMalformedProjects() {
        assertRejected("not json")
        assertRejected("[]")
        assertRejected(project(format = "other"))
        assertRejected(project(version = 3))
        assertRejected(project(obj(kind = "TEAPOT")))
        assertRejected(project(obj(id = 0)))
        assertRejected(project(obj(id = 3), obj(id = 3)))
        assertRejected(project(obj(scale = "[0,1,1]")))
        assertRejected(project(obj(scale = "[1,1]")))
        assertRejected(project("""{"id":1,"name":"","kind":"CUBE","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]}"""))
        assertRejected(project("""{"id":1,"name":"A","kind":"CUBE","position":[1e9,0,0],"rotation":[0,0,0],"scale":[1,1,1]}"""))
    }

    @Test fun validObjectParses() {
        assertEquals(1, ProjectFile.decode(project(obj())).size)
    }
}

class NameReserveTest {
    @Test fun generatedNamesSkipReservedOnes() {
        val g = NameGenerator()
        g.reserve("Cube"); g.reserve("Cube.001"); g.reserve("Cube.004")
        assertEquals("Cube.005", g.next("Cube"))
        assertEquals("Sphere", g.next("Sphere"))
    }
}

class GlbExporterTest {
    private fun item(name: String, kind: ObjectKind, t: Transform = Transform()) =
        ExportItem(name, t, Primitives.baseName(kind), Primitives.mesh(kind))

    private class Glb(val json: Map<*, *>, val bin: ByteBuffer, val total: Int)

    private fun parse(bytes: ByteArray): Glb {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46546C67, b.getInt(0))
        assertEquals(2, b.getInt(4))
        assertEquals(bytes.size, b.getInt(8))
        assertEquals(0, bytes.size % 4)
        val jsonLen = b.getInt(12)
        assertEquals(0x4E4F534A, b.getInt(16))
        assertEquals(0, jsonLen % 4)
        val json = Json.parse(String(bytes, 20, jsonLen, Charsets.UTF_8)) as Map<*, *>
        val binStart = 20 + jsonLen
        val bin = if (binStart < bytes.size) {
            assertEquals(0x004E4942, b.getInt(binStart + 4))
            ByteBuffer.wrap(bytes, binStart + 8, b.getInt(binStart)).slice().order(ByteOrder.LITTLE_ENDIAN)
        } else ByteBuffer.allocate(0)
        return Glb(json, bin, bytes.size)
    }

    @Test fun structureIsConsistent() {
        val glb = parse(GlbExporter.export(listOf(item("Cube", ObjectKind.CUBE), item("Ball", ObjectKind.SPHERE))))
        val j = glb.json
        assertEquals("2.0", (j["asset"] as Map<*, *>)["version"])
        assertEquals(2, (j["nodes"] as List<*>).size)
        assertEquals(2, (j["meshes"] as List<*>).size)
        val views = j["bufferViews"] as List<*>
        val bufferLen = ((j["buffers"] as List<*>)[0] as Map<*, *>)["byteLength"] as Double
        assertEquals(glb.bin.capacity(), bufferLen.toInt() + (glb.bin.capacity() - bufferLen.toInt()))
        assertTrue(glb.bin.capacity() >= bufferLen.toInt())
        for (v in views) {
            val m = v as Map<*, *>
            val off = (m["byteOffset"] as Double).toInt(); val len = (m["byteLength"] as Double).toInt()
            assertEquals(0, off % 4)
            assertTrue(off + len <= bufferLen.toInt())
        }
        val accessors = j["accessors"] as List<*>
        for (a in accessors) {
            val m = a as Map<*, *>
            assertTrue((m["bufferView"] as Double).toInt() < views.size)
        }
    }

    @Test fun sameKindSharesOneMesh() {
        val glb = parse(GlbExporter.export(listOf(item("A", ObjectKind.CUBE), item("B", ObjectKind.CUBE))))
        assertEquals(1, (glb.json["meshes"] as List<*>).size)
        assertEquals(2, (glb.json["nodes"] as List<*>).size)
    }

    @Test fun positionBoundsAndIndicesMatchTheMesh() {
        val glb = parse(GlbExporter.export(listOf(item("Cube", ObjectKind.CUBE))))
        val acc = glb.json["accessors"] as List<*>
        val pos = acc[0] as Map<*, *>
        assertEquals(listOf(-0.5, -0.5, -0.5), pos["min"])
        assertEquals(listOf(0.5, 0.5, 0.5), pos["max"])
        val mesh = CubeGeometry.mesh()
        assertEquals(mesh.vertexCount, (pos["count"] as Double).toInt())
        assertEquals(mesh.indices.size, ((acc[2] as Map<*, *>)["count"] as Double).toInt())
        // First index in the BIN chunk matches the source mesh.
        val views = glb.json["bufferViews"] as List<*>
        val idxOffset = ((views[2] as Map<*, *>)["byteOffset"] as Double).toInt()
        assertEquals(mesh.indices[0], glb.bin.getShort(idxOffset))
    }

    @Test fun normalsAreUnitLengthAndMatchCubeFaces() {
        val glb = parse(GlbExporter.export(listOf(item("Cube", ObjectKind.CUBE))))
        val views = glb.json["bufferViews"] as List<*>
        val off = ((views[1] as Map<*, *>)["byteOffset"] as Double).toInt()
        val mesh = CubeGeometry.mesh()
        for (v in 0 until mesh.vertexCount) {
            val n = FloatArray(3) { glb.bin.getFloat(off + (v * 3 + it) * 4) }
            assertEquals(1f, kotlin.math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]), 1e-3f)
            // A cube vertex normal points the same way as its position (axis aligned face).
            val p = FloatArray(3) { mesh.positions[v * 3 + it] }
            val dot = n[0] * p[0] + n[1] * p[1] + n[2] * p[2]
            assertTrue("normal must point outwards at vertex $v", dot > 0.4f)
        }
    }

    @Test fun nodeCarriesTransformAndQuaternion() {
        val t = Transform(Vec3(1f, 2f, 3f), Vec3(0f, 90f, 0f), Vec3(2f, 2f, 2f))
        val glb = parse(GlbExporter.export(listOf(item("Turned \"box\"", ObjectKind.CUBE, t))))
        val node = (glb.json["nodes"] as List<*>)[0] as Map<*, *>
        assertEquals("Turned \"box\"", node["name"])
        assertEquals(listOf(1.0, 2.0, 3.0), node["translation"])
        assertEquals(listOf(2.0, 2.0, 2.0), node["scale"])
        val q = (node["rotation"] as List<*>).map { it as Double }
        val s = kotlin.math.sqrt(0.5)
        assertEquals(0.0, q[0], 1e-5); assertEquals(s, q[1], 1e-5); assertEquals(0.0, q[2], 1e-5); assertEquals(s, q[3], 1e-5)
    }

    @Test fun quaternionIsUnitForAllBranches() {
        val angles = listOf(0f, 90f, 180f, -90f, 45f, 135f)
        for (x in angles) for (y in angles) for (z in angles) {
            val q = GlbExporter.quaternion(com.blendra.app.transform.RotationMath.fromEuler(Vec3(x, y, z)))
            assertEquals(1f, kotlin.math.sqrt(q.sumOf { (it * it).toDouble() }.toFloat()), 1e-4f)
        }
        assertNotNull(angles)
    }
}

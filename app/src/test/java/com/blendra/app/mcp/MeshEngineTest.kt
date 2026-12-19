package com.blendra.app.mcp

import com.blendra.app.edit.ObjectSpec
import com.blendra.app.objects.CustomMeshGeometry
import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.storage.Json
import com.blendra.app.storage.ProjectFile
import com.blendra.app.transform.Transform
import kotlin.math.PI
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MeshEngineTest {
    private fun ok(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Ok)?.command ?: error("rejected: $text")
    private fun bad(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Invalid)?.message ?: error("accepted: $text")

    /** Signed volume of a closed triangle mesh; positive when the triangles wind counter-clockwise seen from outside. */
    private fun volume(m: MeshSpec): Double {
        var v = 0.0
        for (t in 0 until m.triangleCount) {
            fun p(k: Int) = DoubleArray(3) { m.positions[m.triangles[t * 3 + k] * 3 + it].toDouble() }
            val a = p(0); val b = p(1); val c = p(2)
            v += a[0] * (b[1] * c[2] - b[2] * c[1]) - a[1] * (b[0] * c[2] - b[2] * c[0]) + a[2] * (b[0] * c[1] - b[1] * c[0])
        }
        return v / 6.0
    }

    private val tetra = """{"tool":"create_mesh","args":{"name":"Tetra","vertices":[[0,0,0],[2,0,0],[0,2,0],[0,0,2]],"faces":[[0,2,1],[0,1,3],[0,3,2],[1,2,3]]}}"""

    @Test fun placeNormalisesIntoUnitBoxAndKeepsTheWorldPosition() {
        val pos = floatArrayOf(0f, 0f, 0f, 2f, 0f, 0f, 0f, 4f, 0f, 0f, 0f, 6f)
        val placed = CustomMesh.place(pos, intArrayOf(0, 2, 1, 0, 1, 3), smooth = false, doubleSided = false)
        placed.mesh.vertices.forEach { assertTrue(abs(it) <= 0.5f + 1e-5f) }
        val back = placed.mesh.worldPositions(placed.transform)
        for (i in pos.indices) assertEquals(pos[i], back[i], 1e-4f)
        assertEquals(1f, placed.transform.position.x, 1e-5f)
        assertEquals(2f, placed.transform.scale.x, 1e-5f)
    }

    @Test fun flatSheetsGetMinimumThickness() {
        val pos = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 1f)
        val placed = CustomMesh.place(pos, intArrayOf(0, 2, 1), false, false)
        assertEquals(CustomMesh.MIN_EXTENT, placed.transform.scale.y, 1e-6f)
        val back = placed.mesh.worldPositions(placed.transform)
        for (i in pos.indices) assertEquals(pos[i], back[i], 1e-4f)
    }

    @Test fun geometryIsWellFormedForEveryShadingMode() {
        val placed = CustomMesh.place(floatArrayOf(0f, 0f, 0f, 2f, 0f, 0f, 0f, 2f, 0f, 0f, 0f, 2f), intArrayOf(0, 2, 1, 0, 1, 3, 0, 3, 2, 1, 2, 3), false, false)
        for (smooth in listOf(false, true)) for (double in listOf(false, true)) {
            val m = CustomMeshGeometry.toMeshData(CustomMesh(placed.mesh.vertices, placed.mesh.triangles, smooth, double))
            assertTrue(m.indices.isNotEmpty())
            assertEquals(m.vertexCount * 4, m.tangentFrames.size)
            m.indices.forEach { assertTrue(it.toInt() in 0 until m.vertexCount) }
            m.positions.forEach { assertTrue(abs(it) <= 0.5f + 1e-5f) }
            val expectTriangles = 4 * (if (double) 2 else 1)
            assertEquals(expectTriangles, m.indices.size / 3)
        }
    }

    @Test fun latheOfAClosedProfileIsAnOutwardSolid() {
        val profile = listOf(floatArrayOf(0f, 0f), floatArrayOf(1f, 0f), floatArrayOf(1f, 2f), floatArrayOf(0f, 2f))
        val spec = MeshGenerators.lathe(profile, 64, smooth = true)
        val expected = PI * 1.0 * 1.0 * 2.0
        assertEquals(expected, volume(spec), expected * 0.02)
    }

    @Test fun extrudeSquareWorksForBothWindings() {
        val ccw = listOf(floatArrayOf(0f, 0f), floatArrayOf(2f, 0f), floatArrayOf(2f, 2f), floatArrayOf(0f, 2f))
        for (outline in listOf(ccw, ccw.reversed())) {
            val spec = MeshGenerators.extrude(outline, 0f, 3f, smooth = false)
            assertEquals(12.0, volume(spec), 1e-3)
        }
    }

    @Test fun extrudeHandlesConcaveOutlines() {
        // An L shape: 3x3 square minus a 2x2 corner, area 5.
        val l = listOf(
            floatArrayOf(0f, 0f), floatArrayOf(3f, 0f), floatArrayOf(3f, 1f),
            floatArrayOf(1f, 1f), floatArrayOf(1f, 3f), floatArrayOf(0f, 3f),
        )
        for (outline in listOf(l, l.reversed())) {
            val spec = MeshGenerators.extrude(outline, 1f, 2f, smooth = false)
            assertEquals(10.0, volume(spec), 1e-3)
        }
    }

    @Test fun createMeshParsesAndTriangulatesPolygons() {
        val c = ok(tetra) as Command.CreateMesh
        assertEquals("Tetra", c.name)
        assertEquals(4, c.mesh.vertexCount)
        assertEquals(4, c.mesh.triangleCount)
        val quad = ok("""{"tool":"create_mesh","args":{"vertices":[[0,0,0],[1,0,0],[1,1,0],[0,1,0]],"faces":[[0,1,2,3]],"double_sided":true}}""") as Command.CreateMesh
        assertEquals(2, quad.mesh.triangleCount)
        assertTrue(quad.mesh.doubleSided)
    }

    @Test fun createMeshRejectsBadInput() {
        bad("""{"tool":"create_mesh","args":{"vertices":[[0,0,0],[1,0,0],[0,1,0]],"faces":[[0,1,5]]}}""")
        bad("""{"tool":"create_mesh","args":{"vertices":[[0,0,0],[1,0,0],[0,1,0]],"faces":[[0,1,1]]}}""")
        bad("""{"tool":"create_mesh","args":{"vertices":[[0,0,0],[1,0,0],[0,1,0]],"faces":[]}}""")
        bad("""{"tool":"create_mesh","args":{"vertices":[[0,0,0],[1,0,0],[0,1,0]],"faces":[[0,1]]}}""")
        bad("""{"tool":"create_mesh","args":{"vertices":[[0,0,0],[1,0,0],[0,1000,0]],"faces":[[0,1,2]]}}""")
        bad("""{"tool":"create_mesh","args":{"vertices":[[0,0],[1,0,0],[0,1,0]],"faces":[[0,1,2]]}}""")
        bad("""{"tool":"create_mesh","args":{"vertices":[[0,0,0],[1,0,0],[0,1,0]],"faces":[[0,1,2]],"path":"/sdcard"}}""")
        bad("""{"tool":"create_object","args":{"kind":"mesh"}}""")
        val many = (0..CustomMesh.MAX_VERTICES).joinToString(",", "[", "]") { "[0,0,$it]" }
        bad("""{"tool":"create_mesh","args":{"vertices":$many,"faces":[[0,1,2]]}}""")
    }

    @Test fun latheAndExtrudeParse() {
        val l = ok("""{"tool":"create_lathe","args":{"profile":[[0,0],[1,0],[1,2],[0,2]],"segments":16,"color":"#FF0000"}}""") as Command.CreateMesh
        assertTrue(l.mesh.triangleCount > 0)
        assertEquals("#FF0000", l.material?.color)
        ok("""{"tool":"create_extrude","args":{"outline":[[0,0],[1,0],[1,1]],"height":2}}""")
        bad("""{"tool":"create_lathe","args":{"profile":[[0,0]]}}""")
        bad("""{"tool":"create_lathe","args":{"profile":[[-1,0],[1,1]]}}""")
        bad("""{"tool":"create_lathe","args":{"profile":[[0,0],[1,1]],"segments":2}}""")
        bad("""{"tool":"create_lathe","args":{"profile":[[0,0],[1,1]],"segments":3.5}}""")
        bad("""{"tool":"create_extrude","args":{"outline":[[0,0],[1,0],[2,0]],"height":1}}""")
        bad("""{"tool":"create_extrude","args":{"outline":[[0,0],[1,0],[1,1]]}}""")
    }

    @Test fun runnerCreatesReadsAndUpdatesMeshes() {
        val scene = TestScene()
        val runner = CommandRunner(scene)
        fun json(c: Command) = Json.parse((runner.run(c) as CommandRunner.Outcome.Success).json) as Map<*, *>

        val created = json(ok(tetra))["created"] as Map<*, *>
        assertEquals("mesh", created["kind"])
        assertEquals(4.0, created["triangles"])
        val id = (created["id"] as Double).toInt()

        val got = json(ok("""{"tool":"get_mesh","args":{"id":$id}}"""))
        val verts = got["vertices"] as List<*>
        val expect = listOf(listOf(0.0, 0.0, 0.0), listOf(2.0, 0.0, 0.0), listOf(0.0, 2.0, 0.0), listOf(0.0, 0.0, 2.0))
        for (i in expect.indices) for (k in 0..2) assertEquals(expect[i][k], ((verts[i] as List<*>)[k] as Double), 1e-3)
        assertEquals(4, (got["faces"] as List<*>).size)

        val updated = json(ok("""{"tool":"update_mesh","args":{"id":$id,"vertices":[[0,0,0],[4,0,0],[0,4,0],[0,0,4]],"faces":[[0,2,1],[0,1,3],[0,3,2],[1,2,3]]}}"""))
        assertEquals(4.0, ((updated["updated"] as Map<*, *>)["scale"] as List<*>)[0])

        // A primitive is not a mesh.
        val cube = json(ok("""{"tool":"create_object","args":{"kind":"cube"}}"""))["created"] as Map<*, *>
        val cid = (cube["id"] as Double).toInt()
        val fail = runner.run(ok("""{"tool":"get_mesh","args":{"id":$cid}}""")) as CommandRunner.Outcome.Failure
        assertTrue(fail.message.contains("not a custom mesh"))
        assertTrue(runner.run(ok("""{"tool":"update_mesh","args":{"id":$cid,"vertices":[[0,0,0],[1,0,0],[0,1,0]],"faces":[[0,1,2]]}}""")) is CommandRunner.Outcome.Failure)
    }

    @Test fun projectFileRoundTripsMeshes() {
        val placed = CustomMesh.place(floatArrayOf(0f, 0f, 0f, 2f, 0f, 0f, 0f, 2f, 0f, 0f, 0f, 2f), intArrayOf(0, 2, 1, 0, 1, 3), true, true)
        val spec = ObjectSpec(3, "Tetra", ObjectKind.MESH, placed.transform, true, mesh = placed.mesh)
        val text = ProjectFile.encode(listOf(spec))
        val back = ProjectFile.decode(text).single()
        assertEquals(ObjectKind.MESH, back.kind)
        val m = back.mesh!!
        assertTrue(m.smooth); assertTrue(m.doubleSided)
        assertEquals(placed.mesh.vertices.toList(), m.vertices.toList())
        assertEquals(placed.mesh.triangles.toList(), m.triangles.toList())
    }

    @Test fun projectFileRejectsBrokenMeshes() {
        fun project(obj: String) = """{"format":"blendra-project","version":3,"objects":[$obj]}"""
        val base = """"id":1,"name":"M","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]"""
        fun rejected(text: String) = try { ProjectFile.decode(text); fail("accepted: $text") } catch (e: ProjectFile.ProjectFormatException) { }
        rejected(project("""{$base,"kind":"MESH"}"""))
        rejected(project("""{$base,"kind":"MESH","mesh":{"v":[0,0,0,1,0,0,0,1,0],"t":[0,1,9]}}"""))
        rejected(project("""{$base,"kind":"MESH","mesh":{"v":[0,0,0,1,0],"t":[0,1,2]}}"""))
        rejected(project("""{$base,"kind":"CUBE","mesh":{"v":[0,0,0,1,0,0,0,1,0],"t":[0,1,2]}}"""))
    }
}

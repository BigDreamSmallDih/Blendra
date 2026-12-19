package com.blendra.app.mcp

import com.blendra.app.storage.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs

class MeshOpsTest {
    private fun cube(s: Float = 1f, ox: Float = 0f): MeshSpec {
        val pos = FloatArray(24)
        for (i in 0..7) {
            pos[i * 3] = ox + (if (i and 1 == 0) -s else s)
            pos[i * 3 + 1] = if (i and 2 == 0) -s else s
            pos[i * 3 + 2] = if (i and 4 == 0) -s else s
        }
        val tris = intArrayOf(
            0, 2, 3, 0, 3, 1, 4, 5, 7, 4, 7, 6, 0, 4, 6, 0, 6, 2,
            1, 3, 7, 1, 7, 5, 0, 1, 5, 0, 5, 4, 2, 6, 7, 2, 7, 3,
        )
        return MeshSpec(pos, tris, false, false)
    }

    private fun volume(m: MeshSpec): Double {
        var v = 0.0
        for (t in 0 until m.triangleCount) {
            fun p(k: Int) = DoubleArray(3) { m.positions[m.triangles[t * 3 + k] * 3 + it].toDouble() }
            val a = p(0); val b = p(1); val c = p(2)
            v += a[0] * (b[1] * c[2] - b[2] * c[1]) - a[1] * (b[0] * c[2] - b[2] * c[0]) + a[2] * (b[0] * c[1] - b[1] * c[0])
        }
        return v / 6.0
    }

    /** Every edge is used by exactly two triangles, once in each direction. */
    private fun assertClosed(m: MeshSpec) {
        val directed = HashMap<Pair<Int, Int>, Int>()
        for (t in 0 until m.triangleCount) for (k in 0..2) {
            val a = m.triangles[t * 3 + k]; val b = m.triangles[t * 3 + (k + 1) % 3]
            directed[a to b] = (directed[a to b] ?: 0) + 1
        }
        for ((e, n) in directed) {
            assertEquals("edge $e used $n times", 1, n)
            assertTrue("edge $e has no partner", directed.containsKey(e.second to e.first))
        }
    }

    private fun euler(m: MeshSpec): Int {
        val edges = HashSet<Pair<Int, Int>>()
        for (t in 0 until m.triangleCount) for (k in 0..2) {
            val a = m.triangles[t * 3 + k]; val b = m.triangles[t * 3 + (k + 1) % 3]
            edges += minOf(a, b) to maxOf(a, b)
        }
        val used = m.triangles.toSet().size
        return used - edges.size + m.triangleCount
    }

    private fun bounds(m: MeshSpec, axis: Int): Pair<Float, Float> {
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
        for (i in 0 until m.vertexCount) { lo = minOf(lo, m.positions[i * 3 + axis]); hi = maxOf(hi, m.positions[i * 3 + axis]) }
        return lo to hi
    }

    @Test fun testCubeIsAValidClosedSolid() {
        assertEquals(8.0, volume(cube()), 1e-4)
        assertClosed(cube())
        assertEquals(2, euler(cube()))
    }

    @Test fun weldMergesDuplicatesAndDropsDegenerates() {
        val m = MeshSpec(floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f), intArrayOf(0, 1, 2, 3, 4, 3), false, false)
        val w = MeshOps.weld(m)
        assertEquals(3, w.vertexCount)
        assertEquals(1, w.triangleCount)
    }

    @Test fun mirrorKeepsTheSolidOutwardAndFlipsPositions() {
        val m = MeshOps.mirror(cube(1f, ox = 3f), axis = 0, about = 0f)
        assertEquals(8.0, volume(m), 1e-4)
        assertClosed(m)
        val (lo, hi) = bounds(m, 0)
        assertEquals(-4f, lo, 1e-5f); assertEquals(-2f, hi, 1e-5f)
    }

    @Test fun joinAppendsParts() {
        val j = MeshOps.join(listOf(cube(1f, 0f), cube(1f, 5f)))
        assertEquals(16, j.vertexCount)
        assertEquals(24, j.triangleCount)
        assertEquals(16.0, volume(j), 1e-4)
    }

    @Test fun subdivisionStaysClosedAndQuadruplesTriangles() {
        val one = MeshOps.subdivide(cube(), 1)
        assertEquals(48, one.triangleCount)
        assertClosed(one)
        assertEquals(2, euler(one))
        val v = volume(one)
        assertTrue("volume $v", v > 2.0 && v < 8.0)
        assertEquals(192, MeshOps.subdivide(cube(), 2).triangleCount)
    }

    @Test fun subdividingAnOpenSheetKeepsItsBoundary() {
        val sheet = MeshSpec(floatArrayOf(0f, 0f, 0f, 2f, 0f, 0f, 0f, 0f, 2f, 2f, 0f, 2f), intArrayOf(0, 2, 1, 1, 2, 3), false, false)
        val s = MeshOps.subdivide(sheet, 1)
        assertEquals(8, s.triangleCount)
        val (lo, hi) = bounds(s, 0)
        assertEquals(0f, lo, 1e-5f); assertEquals(2f, hi, 1e-5f)
    }

    @Test fun smoothingShrinksButKeepsTheCountsAndAValidSolid() {
        val s = MeshOps.smooth(cube(), iterations = 1, strength = 0.2f)
        assertEquals(12, s.triangleCount)
        assertClosed(s)
        assertTrue(volume(s) < 8.0 && volume(s) > 0.5)
    }

    @Test fun bevelChamfersEveryEdgeOfACube() {
        val b = MeshOps.bevel(cube(), amount = 0.2f, angleDegrees = 30f)
        assertClosed(b)
        assertEquals(2, euler(b))
        val v = volume(b)
        assertTrue("volume $v", v > 7.0 && v < 8.0)
        assertEquals(24, b.triangles.toSet().size)
        for (axis in 0..2) { val (lo, hi) = bounds(b, axis); assertEquals(-1f, lo, 1e-5f); assertEquals(1f, hi, 1e-5f) }
    }

    @Test fun bevelWorksOnConcaveExtrusions() {
        val l = listOf(floatArrayOf(0f, 0f), floatArrayOf(3f, 0f), floatArrayOf(3f, 1f), floatArrayOf(1f, 1f), floatArrayOf(1f, 3f), floatArrayOf(0f, 3f))
        val extruded = MeshGenerators.extrude(l, 0f, 2f, smooth = false)
        val b = MeshOps.bevel(extruded, amount = 0.1f, angleDegrees = 30f)
        assertClosed(b)
        assertEquals(2, euler(b))
        assertTrue(volume(b) < 10.0 && volume(b) > 9.0)
    }

    @Test fun bevelRejectsBadMeshes() {
        fun fails(block: () -> Unit, part: String) = try { block(); fail("expected failure") } catch (e: MeshOpException) {
            assertTrue(e.message, e.message!!.contains(part))
        }
        fails({ MeshOps.bevel(MeshOps.subdivide(cube(), 2), 0.05f, 60f) }, "no sharp")
        fails({ MeshOps.bevel(cube(), 5f, 30f) }, "too large")
        val open = MeshSpec(floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f), intArrayOf(0, 1, 2), false, false)
        fails({ MeshOps.bevel(open, 0.01f, 30f) }, "closed")
    }

    @Test fun linearArrayMakesShiftedCopies() {
        val a = MeshOps.arrayLinear(cube(), 3, 4f, 0f, 0f)
        assertEquals(24, a.vertexCount); assertEquals(36, a.triangleCount)
        assertEquals(24.0, volume(a), 1e-4)
        val (lo, hi) = bounds(a, 0)
        assertEquals(-1f, lo, 1e-5f); assertEquals(9f, hi, 1e-5f)
    }

    @Test fun radialArrayRingsTheAxis() {
        val a = MeshOps.arrayRadial(cube(0.5f, ox = 4f), 4, axis = 1, cx = 0f, cy = 0f, cz = 0f)
        assertEquals(32, a.vertexCount)
        assertEquals(4.0, volume(a), 1e-4)
        val (lo, hi) = bounds(a, 0)
        assertEquals(-4.5f, lo, 1e-4f); assertEquals(4.5f, hi, 1e-4f)
        val (ylo, yhi) = bounds(a, 1)
        assertEquals(-0.5f, ylo, 1e-5f); assertEquals(0.5f, yhi, 1e-5f)
    }

    @Test fun taperShrinksTheTopAndKeepsTheSolidValid() {
        val t = MeshOps.taper(cube(), axis = 1, amount = 0.5f)
        assertClosed(t)
        val (lo, hi) = bounds(t, 0)
        assertEquals(-1f, lo, 1e-5f); assertEquals(1f, hi, 1e-5f)
        val v = volume(t)
        assertTrue("volume $v", v < 8.0 && v > 3.0)
        var topMax = 0f
        for (i in 0 until t.vertexCount) if (t.positions[i * 3 + 1] > 0.9f) topMax = maxOf(topMax, abs(t.positions[i * 3]))
        assertEquals(0.5f, topMax, 1e-5f)
    }

    @Test fun twistKeepsLengthAndRotatesTheTop() {
        val t = MeshOps.twist(cube(), axis = 1, degrees = 90f)
        assertClosed(t)
        val (ylo, yhi) = bounds(t, 1)
        assertEquals(-1f, ylo, 1e-5f); assertEquals(1f, yhi, 1e-5f)
        // a top corner (1, 1, 1) turned by 90 degrees about y lands on (1, 1, -1) (z' = x*sin + z*cos)
        for (i in 0 until t.vertexCount) if (t.positions[i * 3 + 1] > 0.9f) assertEquals(1f, abs(t.positions[i * 3]), 1e-4f)
        // an 8-vertex cube twists its sides into folded triangles, so the volume only has to stay positive and below the cube's
        assertTrue(volume(t) > 2.0 && volume(t) < 8.0 + 1e-3)
    }

    @Test fun deformRejectsAMeshWithNoLength() {
        val flat = MeshSpec(floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f), intArrayOf(0, 1, 2), false, false)
        try { MeshOps.taper(flat, 1, 0.5f); fail("expected failure") } catch (e: MeshOpException) { assertTrue(e.message!!.contains("length")) }
    }

    @Test fun parserAndRunnerHandleArrayAndDeform() {
        bad("""{"tool":"array_object","args":{"id":1,"count":1}}""")
        bad("""{"tool":"array_object","args":{"id":1,"count":3,"mode":"spiral"}}""")
        bad("""{"tool":"array_object","args":{"id":1,"count":3,"offset":[1,2]}}""")
        bad("""{"tool":"deform_mesh","args":{"id":1,"mode":"bend","amount":1}}""")
        bad("""{"tool":"deform_mesh","args":{"id":1,"mode":"taper","amount":1.5}}""")
        val scene = TestScene()
        val runner = CommandRunner(scene)
        fun json(text: String) = Json.parse((runner.run(ok(text)) as CommandRunner.Outcome.Success).json) as Map<*, *>
        val cube = (((json("""{"tool":"create_object","args":{"kind":"cube"}}""")["created"]) as Map<*, *>)["id"] as Double).toInt()
        val arr = (json("""{"tool":"array_object","args":{"id":$cube,"count":4,"offset":[2,0,0]}}""")["created"]) as Map<*, *>
        assertEquals("mesh", arr["kind"])
        val ring = (json("""{"tool":"array_object","args":{"id":$cube,"mode":"radial","count":6,"axis":"y","center":[0,0,3]}}""")["created"]) as Map<*, *>
        assertEquals("mesh", ring["kind"])
        val meshId = (arr["id"] as Double).toInt()
        assertTrue(runner.run(ok("""{"tool":"deform_mesh","args":{"id":$cube,"mode":"twist","amount":45}}""")) is CommandRunner.Outcome.Failure)
        assertTrue(runner.run(ok("""{"tool":"deform_mesh","args":{"id":$meshId,"mode":"twist","axis":"x","amount":45}}""")) is CommandRunner.Outcome.Success)
        // 48 triangles x 50 copies is over the 8000 triangle limit.
        assertTrue(runner.run(ok("""{"tool":"array_object","args":{"id":$meshId,"count":50}}""")) is CommandRunner.Outcome.Failure)
    }

    // ---- through the command layer ------------------------------------------------------------------------------

    private fun ok(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Ok)?.command ?: error("rejected: $text")
    private fun bad(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Invalid)?.message ?: error("accepted: $text")

    @Test fun parserAcceptsAndRejectsTheNewTools() {
        assertEquals(Command.JoinObjects(listOf(1, 2), "All", true), ok("""{"tool":"join_objects","args":{"ids":[1,2],"name":"All"}}"""))
        assertEquals(Command.MirrorObject(3, 0, 1.5f, true, null), ok("""{"tool":"mirror_object","args":{"id":3,"axis":"x","about":1.5,"join":true}}"""))
        assertEquals(Command.ConvertToMesh(4, false), ok("""{"tool":"convert_to_mesh","args":{"id":4,"hide_source":false}}"""))
        assertEquals(Command.SubdivideMesh(2, 2), ok("""{"tool":"subdivide_mesh","args":{"id":2,"levels":2}}"""))
        assertEquals(Command.SmoothMesh(2, 3, 0.5f, true), ok("""{"tool":"smooth_mesh","args":{"id":2}}"""))
        assertEquals(Command.BevelMesh(2, 0.1f, 30f), ok("""{"tool":"bevel_mesh","args":{"id":2,"amount":0.1}}"""))
        bad("""{"tool":"join_objects","args":{"ids":[1]}}""")
        bad("""{"tool":"join_objects","args":{"ids":[1,1]}}""")
        bad("""{"tool":"mirror_object","args":{"id":1,"axis":"w"}}""")
        bad("""{"tool":"subdivide_mesh","args":{"id":1,"levels":4}}""")
        bad("""{"tool":"subdivide_mesh","args":{"id":1,"levels":1.5}}""")
        bad("""{"tool":"bevel_mesh","args":{"id":1}}""")
        bad("""{"tool":"smooth_mesh","args":{"id":1,"strength":2}}""")
    }

    @Test fun runnerJoinsMirrorsAndConvertsThroughTheScene() {
        val scene = TestScene()
        val runner = CommandRunner(scene)
        fun call(text: String) = runner.run(ok(text))
        fun json(text: String) = Json.parse((call(text) as CommandRunner.Outcome.Success).json) as Map<*, *>
        fun created(text: String) = ((json(text)["created"]) as Map<*, *>)

        val a = (created("""{"tool":"create_object","args":{"kind":"cube","position":[0,0.5,0],"color":"#FF0000"}}""")["id"] as Double).toInt()
        val b = (created("""{"tool":"create_object","args":{"kind":"sphere","position":[3,0.5,0]}}""")["id"] as Double).toInt()

        val joined = created("""{"tool":"join_objects","args":{"ids":[$a,$b],"name":"Pair"}}""")
        assertEquals("mesh", joined["kind"])
        assertEquals("Pair", joined["name"])
        assertTrue(scene.objects.first { it.id == a }.visible.not())
        assertTrue(scene.objects.first { it.id == b }.visible.not())

        val mirrored = created("""{"tool":"mirror_object","args":{"id":$a,"axis":"x","about":0}}""")
        assertEquals("mesh", mirrored["kind"])

        val converted = created("""{"tool":"convert_to_mesh","args":{"id":$b}}""")
        val meshId = (converted["id"] as Double).toInt()
        val sub = json("""{"tool":"subdivide_mesh","args":{"id":$meshId}}""")
        assertTrue(((sub["updated"] as Map<*, *>)["triangles"] as Double) > (converted["triangles"] as Double))

        // Operations that need a mesh refuse primitives, and unknown ids are reported.
        assertTrue(call("""{"tool":"subdivide_mesh","args":{"id":$a}}""") is CommandRunner.Outcome.Failure)
        assertTrue(call("""{"tool":"bevel_mesh","args":{"id":$a,"amount":0.1}}""") is CommandRunner.Outcome.Failure)
        assertTrue(call("""{"tool":"join_objects","args":{"ids":[$a,999]}}""") is CommandRunner.Outcome.Failure)
        assertTrue(call("""{"tool":"convert_to_mesh","args":{"id":$meshId}}""") is CommandRunner.Outcome.Failure)
    }

    @Test fun bevelOnAConvertedCubeSucceedsInTheRunner() {
        val scene = TestScene()
        val runner = CommandRunner(scene)
        fun json(text: String) = Json.parse((runner.run(ok(text)) as CommandRunner.Outcome.Success).json) as Map<*, *>
        val cube = ((json("""{"tool":"create_object","args":{"kind":"cube"}}""")["created"]) as Map<*, *>)["id"] as Double
        val mesh = (((json("""{"tool":"convert_to_mesh","args":{"id":${cube.toInt()}}}""")["created"]) as Map<*, *>)["id"] as Double).toInt()
        val bevelled = json("""{"tool":"bevel_mesh","args":{"id":$mesh,"amount":0.1}}""")
        val tris = ((bevelled["updated"] as Map<*, *>)["triangles"] as Double)
        assertTrue("triangles $tris", abs(tris - 44.0) < 1.0)
    }
}

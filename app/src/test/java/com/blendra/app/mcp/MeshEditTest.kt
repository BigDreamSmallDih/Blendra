package com.blendra.app.mcp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MeshEditTest {
    /** Welded unit cube, outward counter-clockwise triangles. */
    private fun cube(): MeshSpec {
        val p = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 1f, 1f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 1f, 0f, 1f, 1f, 1f, 1f, 0f, 1f, 1f)
        val q = intArrayOf(
            0, 3, 2, 0, 2, 1, // z=0 (normal -z)
            4, 5, 6, 4, 6, 7, // z=1 (+z)
            0, 1, 5, 0, 5, 4, // y=0 (-y)
            3, 7, 6, 3, 6, 2, // y=1 (+y)
            0, 4, 7, 0, 7, 3, // x=0 (-x)
            1, 2, 6, 1, 6, 5, // x=1 (+x)
        )
        return MeshSpec(p, q, false, false)
    }

    private fun assertClosedManifold(m: MeshSpec) {
        val edges = HashMap<Long, Int>()
        for (t in 0 until m.triangleCount) for (k in 0..2) {
            val a = m.triangles[t * 3 + k]; val b = m.triangles[t * 3 + (k + 1) % 3]
            edges.merge(a.toLong() * 0x100000000L + b, 1, Int::plus)
        }
        for ((e, n) in edges) {
            val a = (e ushr 32).toInt(); val b = (e and 0xFFFFFFFFL).toInt()
            assertEquals("edge $a->$b used once", 1, n)
            assertTrue("edge $a->$b has an opposite", edges.containsKey(b.toLong() * 0x100000000L + a))
        }
    }

    private fun volume(m: MeshSpec): Double {
        var v = 0.0
        for (t in 0 until m.triangleCount) {
            val a = m.triangles[t * 3]; val b = m.triangles[t * 3 + 1]; val c = m.triangles[t * 3 + 2]
            fun p(i: Int, k: Int) = m.positions[i * 3 + k].toDouble()
            v += p(a, 0) * (p(b, 1) * p(c, 2) - p(b, 2) * p(c, 1)) - p(a, 1) * (p(b, 0) * p(c, 2) - p(b, 2) * p(c, 0)) + p(a, 2) * (p(b, 0) * p(c, 1) - p(b, 1) * p(c, 0))
        }
        return v / 6.0
    }

    @Test fun cubeFixtureIsAClosedUnitCube() {
        assertClosedManifold(cube())
        assertEquals(1.0, volume(cube()), 1e-6)
    }

    @Test fun extrudeTopFaceStaysClosedAndAddsVolume() {
        val c = cube()
        val r = MeshEdit.extrudeFaces(c, setOf(6, 7), 1f) // the +y face
        assertClosedManifold(r.spec)
        assertEquals(2.0, volume(r.spec), 1e-5)
        assertEquals(2, r.selectedFaces.size)
        assertEquals(8 + 4, r.spec.vertexCount)
        assertEquals(12 - 2 + 2 + 8, r.spec.triangleCount)
    }

    @Test fun extrudeInwardRemovesVolume() {
        val r = MeshEdit.extrudeFaces(cube(), setOf(6, 7), -0.5f)
        assertClosedManifold(r.spec)
        assertEquals(0.5, volume(r.spec), 1e-5)
    }

    @Test fun insetKeepsTheShapeClosed() {
        val c = cube()
        val r = MeshEdit.insetFaces(c, setOf(6, 7), 0.3f)
        assertClosedManifold(r.spec)
        assertEquals(1.0, volume(r.spec), 1e-5)
        assertEquals(2, r.selectedFaces.size)
    }

    @Test fun deleteFaceOpensTheMeshAndDropsUnusedVertices() {
        val r = MeshEdit.deleteFaces(cube(), setOf(0, 1))
        assertEquals(10, r.triangleCount)
        assertEquals(8, r.vertexCount) // every corner is still used by the neighbours
    }

    @Test fun deleteVerticesRemovesTouchingFaces() {
        val r = MeshEdit.deleteVertices(cube(), setOf(0))
        assertTrue(r.triangleCount < 12)
        assertTrue(r.vertexCount < 8)
    }

    @Test fun translateMovesOnlyTheSelectedVertices() {
        val c = cube()
        val r = MeshEdit.translate(c, setOf(7), 0f, 2f, 0f)
        assertEquals(3f, r.positions[7 * 3 + 1], 1e-6f)
        assertEquals(c.positions[6 * 3 + 1], r.positions[6 * 3 + 1], 0f)
    }

    @Test fun mergeCollapsesAnEdge() {
        val r = MeshEdit.mergeVertices(cube(), setOf(0, 1))
        assertEquals(7, r.vertexCount)
        assertTrue(r.triangleCount < 12)
        assertTrue(r.triangles.all { it in 0 until r.vertexCount })
    }

    @Test fun badSelectionsAreRejected() {
        fun fails(block: () -> Unit) { try { block(); fail("expected MeshOpException") } catch (_: MeshOpException) {} }
        fails { MeshEdit.extrudeFaces(cube(), emptySet(), 1f) }
        fails { MeshEdit.extrudeFaces(cube(), setOf(99), 1f) }
        fails { MeshEdit.insetFaces(cube(), setOf(0), 1.5f) }
        fails { MeshEdit.mergeVertices(cube(), setOf(0)) }
        fails { MeshEdit.deleteFaces(cube(), (0 until 12).toSet()) }
        fails { MeshEdit.translate(cube(), setOf(50), 1f, 0f, 0f) }
    }

    @Test fun subdivideAllFacesQuadruplesTrianglesAndKeepsTheShape() {
        val r = MeshEdit.subdivideFaces(cube(), (0 until 12).toSet())
        assertClosedManifold(r.spec)
        assertEquals(48, r.spec.triangleCount)
        assertEquals(1.0, volume(r.spec), 1e-6)
        assertEquals(48, r.selectedFaces.size)
    }

    @Test fun subdivideOneFaceSplitsNeighboursWithoutCracks() {
        val r = MeshEdit.subdivideFaces(cube(), setOf(6))
        assertClosedManifold(r.spec)
        assertEquals(1.0, volume(r.spec), 1e-6)
        assertEquals(4, r.selectedFaces.size)
        assertTrue(r.spec.triangleCount > 12 + 3)
    }

    @Test fun subdivideTwoNeighbouringFacesStaysClosed() {
        val r = MeshEdit.subdivideFaces(cube(), setOf(6, 0))
        assertClosedManifold(r.spec)
        assertEquals(1.0, volume(r.spec), 1e-6)
    }

    @Test fun flippingEveryFaceNegatesTheVolume() {
        val r = MeshEdit.flipFaces(cube(), (0 until 12).toSet())
        assertEquals(-1.0, volume(r), 1e-6)
    }

    @Test fun scalingAboutTheCentre() {
        val r = MeshEdit.scaleVertices(cube(), (0 until 8).toSet(), 2f)
        assertEquals(8.0, volume(r), 1e-5)
        assertClosedManifold(r)
        try { MeshEdit.scaleVertices(cube(), setOf(0), 100f); fail() } catch (_: MeshOpException) {}
    }
}

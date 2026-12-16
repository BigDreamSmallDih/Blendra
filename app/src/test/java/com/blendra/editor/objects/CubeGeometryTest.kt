package com.blendra.editor.objects

import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CubeGeometryTest {
    private val pos = CubeGeometry.positions()
    private val nrm = CubeGeometry.normals()
    private val idx = CubeGeometry.indices()

    @Test fun countsMatch() {
        assertEquals(CubeGeometry.VERTEX_COUNT * 3, pos.size)
        assertEquals(CubeGeometry.VERTEX_COUNT * 4, CubeGeometry.tangentFrames().size)
        assertEquals(CubeGeometry.INDEX_COUNT, idx.size)
    }

    @Test fun allCoordinatesAreHalfUnit() {
        pos.forEach { assertEquals(0.5f, abs(it), 1e-6f) }
    }

    @Test fun indicesAreInRange() {
        idx.forEach { assertTrue(it in 0 until CubeGeometry.VERTEX_COUNT) }
    }

    @Test fun trianglesWindCounterClockwiseOutward() {
        for (t in 0 until idx.size / 3) {
            val a = idx[t * 3].toInt(); val b = idx[t * 3 + 1].toInt(); val c = idx[t * 3 + 2].toInt()
            val e1 = FloatArray(3) { pos[b * 3 + it] - pos[a * 3 + it] }
            val e2 = FloatArray(3) { pos[c * 3 + it] - pos[a * 3 + it] }
            val n = floatArrayOf(
                e1[1] * e2[2] - e1[2] * e2[1],
                e1[2] * e2[0] - e1[0] * e2[2],
                e1[0] * e2[1] - e1[1] * e2[0],
            )
            val dot = n[0] * nrm[a * 3] + n[1] * nrm[a * 3 + 1] + n[2] * nrm[a * 3 + 2]
            assertTrue("triangle $t faces inward", dot > 0f)
        }
    }

    @Test fun eachVertexLiesOnItsFacePlane() {
        for (v in 0 until CubeGeometry.VERTEX_COUNT) {
            val d = pos[v * 3] * nrm[v * 3] + pos[v * 3 + 1] * nrm[v * 3 + 1] + pos[v * 3 + 2] * nrm[v * 3 + 2]
            assertEquals(0.5f, d, 1e-6f)
        }
    }

    private fun rotate(q: FloatArray, v: FloatArray): FloatArray {
        val (x, y, z, w) = q.toList()
        // v' = v + 2*cross(q.xyz, cross(q.xyz, v) + w*v)
        val cx = y * v[2] - z * v[1] + w * v[0]
        val cy = z * v[0] - x * v[2] + w * v[1]
        val cz = x * v[1] - y * v[0] + w * v[2]
        return floatArrayOf(
            v[0] + 2 * (y * cz - z * cy),
            v[1] + 2 * (z * cx - x * cz),
            v[2] + 2 * (x * cy - y * cx),
        )
    }

    @Test fun tangentFrameQuaternionRotatesZOntoNormalAndIsHandedPositive() {
        val frames = CubeGeometry.tangentFrames()
        for (v in 0 until CubeGeometry.VERTEX_COUNT) {
            val q = FloatArray(4) { frames[v * 4 + it] / 32767f }
            val len = sqrt(q.sumOf { (it * it).toDouble() }).toFloat()
            assertEquals(1f, len, 1e-3f)
            assertTrue("w must be > 0 for a right-handed frame", q[3] > 0f)
            val n = rotate(q, floatArrayOf(0f, 0f, 1f))
            for (a in 0..2) assertEquals("vertex $v axis $a", nrm[v * 3 + a], n[a], 2e-3f)
            // tangent x bitangent == normal (right-handed)
            val t = rotate(q, floatArrayOf(1f, 0f, 0f))
            val b = rotate(q, floatArrayOf(0f, 1f, 0f))
            val c = floatArrayOf(t[1] * b[2] - t[2] * b[1], t[2] * b[0] - t[0] * b[2], t[0] * b[1] - t[1] * b[0])
            for (a in 0..2) assertEquals(n[a], c[a], 2e-3f)
        }
    }
}

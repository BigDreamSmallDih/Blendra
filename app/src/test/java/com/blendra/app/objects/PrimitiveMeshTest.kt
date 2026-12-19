package com.blendra.app.objects

import com.blendra.app.scene.ObjectKind
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrimitiveMeshTest {
    private val kinds = ObjectKind.values().filter { it != ObjectKind.MESH }

    @Test fun everyMeshIsWellFormedAndInsideUnitBox() {
        for (k in kinds) {
            val m = Primitives.mesh(k)
            assertTrue("$k has no triangles", m.indices.isNotEmpty())
            m.indices.forEach { assertTrue("$k index out of range", it.toInt() in 0 until m.vertexCount) }
            m.positions.forEach { assertTrue("$k outside unit box", abs(it) <= 0.5f + 1e-5f) }
        }
    }

    @Test fun trianglesFaceOutwardAndMatchFrameNormals() {
        for (k in kinds) {
            val m = Primitives.mesh(k)
            var solid = 0
            for (t in 0 until m.indices.size / 3) {
                val a = m.indices[t * 3].toInt(); val b = m.indices[t * 3 + 1].toInt(); val c = m.indices[t * 3 + 2].toInt()
                val e1 = FloatArray(3) { m.positions[b * 3 + it] - m.positions[a * 3 + it] }
                val e2 = FloatArray(3) { m.positions[c * 3 + it] - m.positions[a * 3 + it] }
                val n = floatArrayOf(
                    e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0],
                )
                val area2 = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2])
                if (area2 < 1e-7f) continue // degenerate triangle at a sphere pole
                solid++
                // Vertex normal decoded from the tangent frame: rotate +Z by q.
                val q = FloatArray(4) { m.tangentFrames[a * 4 + it] / 32767f }
                val vn = floatArrayOf(
                    2 * (q[0] * q[2] + q[3] * q[1]),
                    2 * (q[1] * q[2] - q[3] * q[0]),
                    1 - 2 * (q[0] * q[0] + q[1] * q[1]),
                )
                val dot = (n[0] * vn[0] + n[1] * vn[1] + n[2] * vn[2]) / area2
                assertTrue("$k triangle $t winds inward or mismatches normal (dot=$dot)", dot > 0.3f)
            }
            assertTrue("$k has no solid triangles", solid > 0)
        }
    }

    @Test fun tangentFramesAreUnitQuaternionsWithPositiveW() {
        for (k in kinds) {
            val m = Primitives.mesh(k)
            for (v in 0 until m.vertexCount) {
                val q = FloatArray(4) { m.tangentFrames[v * 4 + it] / 32767f }
                assertEquals("$k vertex $v", 1f, sqrt(q.sumOf { (it * it).toDouble() }).toFloat(), 2e-3f)
                assertTrue(q[3] > 0f)
            }
        }
    }

    @Test fun sphereVerticesLieOnRadius() {
        val m = SphereGeometry.mesh()
        for (v in 0 until m.vertexCount) {
            val r = sqrt(m.positions[v * 3].let { it * it } + m.positions[v * 3 + 1].let { it * it } + m.positions[v * 3 + 2].let { it * it })
            assertEquals(0.5f, r, 1e-5f)
        }
    }

    @Test fun cylinderHasCapsAndWall() {
        val m = CylinderGeometry.mesh()
        assertEquals(2 * (CylinderGeometry.SEGMENTS + 1) + 2 * (CylinderGeometry.SEGMENTS + 2), m.vertexCount)
        assertEquals(CylinderGeometry.SEGMENTS * 2 + CylinderGeometry.SEGMENTS * 2, m.indices.size / 3)
    }
}

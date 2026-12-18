package com.blendra.app.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyTest {

    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    @Test fun skyIsBrighterAboveThanBelow() {
        val up = Sky.radiance(0f, 1f, 0f)
        val down = Sky.radiance(0f, -1f, 0f)
        assertTrue(up[2] > down[2])
        assertTrue(up.all { it > 0f && it.isFinite() })
        assertTrue(down.all { it > 0f && it.isFinite() })
    }

    @Test fun shHasTwentySevenFiniteValues() {
        val sh = Sky.irradianceSh()
        assertEquals(27, sh.size)
        assertTrue(sh.all { it.isFinite() })
        assertTrue(sh[0] in 0.1f..1.5f)
    }

    @Test fun shMatchesBruteForceCosineIntegral() {
        val sh = Sky.irradianceSh()
        for (n in listOf(floatArrayOf(0f, 1f, 0f), floatArrayOf(0f, -1f, 0f), floatArrayOf(1f, 0f, 0f))) {
            // Brute force: E(n) / pi = 1/pi * integral of L(w) * max(0, n.w) dw.
            val steps = 90
            val sum = DoubleArray(3)
            for (a in 0 until steps) {
                val theta = (a + 0.5) * PI / steps
                for (b in 0 until steps * 2) {
                    val phi = (b + 0.5) * PI / steps
                    val w = floatArrayOf((sin(theta) * cos(phi)).toFloat(), cos(theta).toFloat(), (sin(theta) * sin(phi)).toFloat())
                    val c = max(0f, dot(n, w))
                    if (c == 0f) continue
                    val l = Sky.radiance(w[0], w[1], w[2])
                    val dw = sin(theta) * (PI / steps) * (PI / steps)
                    for (k in 0..2) sum[k] += l[k] * c * dw / PI
                }
            }
            val x = n[0]; val y = n[1]; val z = n[2]
            val poly = floatArrayOf(1f, y, z, x, x * y, y * z, 3 * z * z - 1, x * z, x * x - y * y)
            for (k in 0..2) {
                var v = 0.0
                for (i in 0 until 9) v += sh[i * 3 + k] * poly[i]
                assertEquals("channel $k normal ${n.toList()}", sum[k], v, 0.15 * sum[k] + 0.02)
            }
        }
    }

    @Test fun faceDirectionsAreUnitAndPointToTheirFace() {
        val axes = listOf(
            floatArrayOf(1f, 0f, 0f), floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 1f, 0f),
            floatArrayOf(0f, -1f, 0f), floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 0f, -1f),
        )
        for (face in 0 until 6) {
            val d = Sky.faceDirection(face, 8, 8, 16)
            assertEquals(1.0, sqrt((d[0] * d[0] + d[1] * d[1] + d[2] * d[2]).toDouble()), 1e-5)
            assertTrue("face $face", dot(d, axes[face]) > 0.9f)
        }
        // The top row of a side face looks upward.
        assertTrue(Sky.faceDirection(0, 8, 0, 16)[1] > 0f)
    }
}

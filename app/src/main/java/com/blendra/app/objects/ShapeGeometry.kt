package com.blendra.app.objects

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Adds a flat convex polygon (fan triangulated) with one normal, wound counter-clockwise seen from outside. */
internal fun MeshBuilder.polygon(points: List<FloatArray>, normal: FloatArray) {
    val t = floatArrayOf(points[1][0] - points[0][0], points[1][1] - points[0][1], points[1][2] - points[0][2])
    val len = sqrt(t[0] * t[0] + t[1] * t[1] + t[2] * t[2])
    for (i in 0..2) t[i] /= len
    val first = vertexCount
    for (p in points) vertex(p, t, normal)
    for (i in 1 until points.size - 1) {
        val a = points[0]; val b = points[i]; val c = points[i + 1]
        val e1 = floatArrayOf(b[0] - a[0], b[1] - a[1], b[2] - a[2])
        val e2 = floatArrayOf(c[0] - a[0], c[1] - a[1], c[2] - a[2])
        val cx = e1[1] * e2[2] - e1[2] * e2[1]
        val cy = e1[2] * e2[0] - e1[0] * e2[2]
        val cz = e1[0] * e2[1] - e1[1] * e2[0]
        if (cx * normal[0] + cy * normal[1] + cz * normal[2] >= 0f) triangle(first, first + i, first + i + 1)
        else triangle(first, first + i + 1, first + i)
    }
}

private fun pt(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)

/** Cone: base radius 0.5 at y = -0.5, apex at y = +0.5. */
object ConeGeometry {
    const val SEGMENTS = 32

    fun mesh(): MeshData {
        val m = MeshBuilder()
        val k = 1f / sqrt(1.25f) // slope normal = (cos, 0.5, sin) / sqrt(1.25)
        fun normal(theta: Double) = floatArrayOf(cos(theta).toFloat() * k, 0.5f * k, sin(theta).toFloat() * k)
        fun tangent(theta: Double) = floatArrayOf(-sin(theta).toFloat(), 0f, cos(theta).toFloat())
        for (j in 0 until SEGMENTS) {
            val t0 = 2.0 * PI * j / SEGMENTS
            val t1 = 2.0 * PI * (j + 1) / SEGMENTS
            val a = m.vertex(pt(0.5f * cos(t0).toFloat(), -0.5f, 0.5f * sin(t0).toFloat()), tangent(t0), normal(t0))
            val b = m.vertex(pt(0.5f * cos(t1).toFloat(), -0.5f, 0.5f * sin(t1).toFloat()), tangent(t1), normal(t1))
            val apex = m.vertex(pt(0f, 0.5f, 0f), tangent((t0 + t1) / 2), normal((t0 + t1) / 2))
            m.triangle(a, apex, b)
        }
        m.polygon(
            List(SEGMENTS) { j ->
                val t = 2.0 * PI * j / SEGMENTS
                pt(0.5f * cos(t).toFloat(), -0.5f, 0.5f * sin(t).toFloat())
            },
            floatArrayOf(0f, -1f, 0f),
        )
        return m.build()
    }
}

/** Torus lying in the XZ plane: ring radius 0.375, tube radius 0.125 (so it fills x and z of the unit box). */
object TorusGeometry {
    const val MAJOR_SEGMENTS = 32
    const val MINOR_SEGMENTS = 16
    private const val R = 0.375f
    private const val r = 0.125f

    fun mesh(): MeshData {
        val m = MeshBuilder()
        for (i in 0..MAJOR_SEGMENTS) {
            val th = 2.0 * PI * i / MAJOR_SEGMENTS
            val ct = cos(th).toFloat(); val st = sin(th).toFloat()
            for (j in 0..MINOR_SEGMENTS) {
                val ps = 2.0 * PI * j / MINOR_SEGMENTS
                val cp = cos(ps).toFloat(); val sp = sin(ps).toFloat()
                val n = floatArrayOf(cp * ct, sp, cp * st)
                m.vertex(pt((R + r * cp) * ct, r * sp, (R + r * cp) * st), floatArrayOf(-st, 0f, ct), n)
            }
        }
        val row = MINOR_SEGMENTS + 1
        for (i in 0 until MAJOR_SEGMENTS) for (j in 0 until MINOR_SEGMENTS) {
            val a = i * row + j
            val b = a + row
            m.triangle(a, a + 1, b)
            m.triangle(a + 1, b + 1, b)
        }
        return m.build()
    }
}

/** Flat square in the XZ plane (y = 0), 1 x 1, visible from both sides. */
object PlaneGeometry {
    fun mesh(): MeshData {
        val m = MeshBuilder()
        val quad = listOf(pt(-0.5f, 0f, -0.5f), pt(0.5f, 0f, -0.5f), pt(0.5f, 0f, 0.5f), pt(-0.5f, 0f, 0.5f))
        m.polygon(quad, floatArrayOf(0f, 1f, 0f))
        m.polygon(quad, floatArrayOf(0f, -1f, 0f))
        return m.build()
    }
}

/** Capsule along Y: radius 0.25, total height 1 (cylinder part 0.5 plus two hemispheres). */
object CapsuleGeometry {
    const val SEGMENTS = 24
    const val HEMI_RINGS = 6
    private const val RADIUS = 0.25f
    private const val HALF_STRAIGHT = 0.25f

    fun mesh(): MeshData {
        val m = MeshBuilder()
        // Rings from the top pole to the bottom pole; the two equator rings (top half and bottom half) form the wall.
        val rings = ArrayList<Pair<Double, Float>>() // polar angle, y offset of the hemisphere centre
        for (i in 0..HEMI_RINGS) rings += (PI / 2 * i / HEMI_RINGS) to HALF_STRAIGHT
        for (i in 0..HEMI_RINGS) rings += (PI / 2 + PI / 2 * i / HEMI_RINGS) to -HALF_STRAIGHT
        for ((phi, yOff) in rings) {
            val sp = sin(phi).toFloat(); val cp = cos(phi).toFloat()
            for (j in 0..SEGMENTS) {
                val th = 2.0 * PI * j / SEGMENTS
                val st = sin(th).toFloat(); val ct = cos(th).toFloat()
                val n = floatArrayOf(sp * ct, cp, sp * st)
                m.vertex(pt(RADIUS * n[0], yOff + RADIUS * n[1], RADIUS * n[2]), floatArrayOf(-st, 0f, ct), n)
            }
        }
        val row = SEGMENTS + 1
        for (i in 0 until rings.size - 1) for (j in 0 until SEGMENTS) {
            val a = i * row + j
            val b = a + row
            m.triangle(a, a + 1, b)
            m.triangle(a + 1, b + 1, b)
        }
        return m.build()
    }
}

/** Ramp: a cube cut diagonally. Vertical face at +Z, slope descending towards -Z, triangular sides. */
object WedgeGeometry {
    fun mesh(): MeshData {
        val m = MeshBuilder()
        val s = 1f / sqrt(2f)
        m.polygon(listOf(pt(-0.5f, -0.5f, -0.5f), pt(0.5f, -0.5f, -0.5f), pt(0.5f, -0.5f, 0.5f), pt(-0.5f, -0.5f, 0.5f)), floatArrayOf(0f, -1f, 0f))
        m.polygon(listOf(pt(-0.5f, -0.5f, 0.5f), pt(0.5f, -0.5f, 0.5f), pt(0.5f, 0.5f, 0.5f), pt(-0.5f, 0.5f, 0.5f)), floatArrayOf(0f, 0f, 1f))
        m.polygon(listOf(pt(-0.5f, -0.5f, -0.5f), pt(0.5f, -0.5f, -0.5f), pt(0.5f, 0.5f, 0.5f), pt(-0.5f, 0.5f, 0.5f)), floatArrayOf(0f, s, -s))
        m.polygon(listOf(pt(0.5f, -0.5f, -0.5f), pt(0.5f, 0.5f, 0.5f), pt(0.5f, -0.5f, 0.5f)), floatArrayOf(1f, 0f, 0f))
        m.polygon(listOf(pt(-0.5f, -0.5f, -0.5f), pt(-0.5f, 0.5f, 0.5f), pt(-0.5f, -0.5f, 0.5f)), floatArrayOf(-1f, 0f, 0f))
        return m.build()
    }
}

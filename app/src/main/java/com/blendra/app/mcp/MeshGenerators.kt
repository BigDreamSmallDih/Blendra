package com.blendra.app.mcp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Raw mesh as clients describe it: world-space xyz per vertex and triangle corner indices. */
class MeshSpec(val positions: FloatArray, val triangles: IntArray, val smooth: Boolean, val doubleSided: Boolean) {
    val vertexCount: Int get() = positions.size / 3
    val triangleCount: Int get() = triangles.size / 3
}

/** Pure functions that build [MeshSpec]s for the lathe and extrude tools (Mesh Engine 1.0). */
object MeshGenerators {

    /**
     * Revolves [profile] (radius, y) pairs, listed bottom to top, around the Y axis. A radius of 0 collapses a ring
     * to a single point, so start and end the profile at radius 0 for a closed solid.
     */
    fun lathe(profile: List<FloatArray>, segments: Int, smooth: Boolean): MeshSpec {
        val positions = ArrayList<Float>()
        val rings = ArrayList<IntArray>()
        for (p in profile) {
            val r = p[0]; val y = p[1]
            if (r < 1e-6f) {
                positions += listOf(0f, y, 0f)
                rings += IntArray(segments) { positions.size / 3 - 1 }
            } else {
                val start = positions.size / 3
                for (j in 0 until segments) {
                    val th = 2.0 * PI * j / segments
                    positions += listOf(r * cos(th).toFloat(), y, r * sin(th).toFloat())
                }
                rings += IntArray(segments) { start + it }
            }
        }
        val tris = ArrayList<Int>()
        for (i in 0 until rings.size - 1) for (j in 0 until segments) {
            val j2 = (j + 1) % segments
            val face = distinct(intArrayOf(rings[i][j], rings[i + 1][j], rings[i + 1][j2], rings[i][j2]))
            fan(face, tris)
        }
        return MeshSpec(positions.toFloatArray(), tris.toIntArray(), smooth, false)
    }

    /** Extrudes the (x, z) [outline] from y = [baseY] up to baseY + [height]. Concave outlines are fine; they must not cross themselves. */
    fun extrude(outline: List<FloatArray>, baseY: Float, height: Float, smooth: Boolean): MeshSpec {
        var pts = outline.map { floatArrayOf(it[0], it[1]) }
        // The side-wall winding below is outward for outlines with a negative shoelace area in (x, z).
        if (area(pts) > 0f) pts = pts.reversed()
        val n = pts.size
        val positions = ArrayList<Float>()
        for (p in pts) positions += listOf(p[0], baseY, p[1])
        for (p in pts) positions += listOf(p[0], baseY + height, p[1])
        val tris = ArrayList<Int>()
        for (i in 0 until n) {
            val j = (i + 1) % n
            tris += listOf(i, j, n + j); tris += listOf(i, n + j, n + i)
        }
        for (t in earClip(pts)) {
            // Top cap faces up, bottom cap faces down.
            val (a, b, c) = t
            if (upward(pts, a, b, c)) {
                tris += listOf(n + a, n + b, n + c); tris += listOf(c, b, a)
            } else {
                tris += listOf(n + a, n + c, n + b); tris += listOf(a, b, c)
            }
        }
        return MeshSpec(positions.toFloatArray(), tris.toIntArray(), smooth, false)
    }

    /** Signed shoelace area of an (x, z) polygon. */
    internal fun area(p: List<FloatArray>): Float {
        var s = 0f
        for (i in p.indices) {
            val a = p[i]; val b = p[(i + 1) % p.size]
            s += a[0] * b[1] - b[0] * a[1]
        }
        return s / 2f
    }

    private fun upward(p: List<FloatArray>, a: Int, b: Int, c: Int): Boolean {
        // y component of (b - a) x (c - a) with points on the XZ plane.
        val e1x = p[b][0] - p[a][0]; val e1z = p[b][1] - p[a][1]
        val e2x = p[c][0] - p[a][0]; val e2z = p[c][1] - p[a][1]
        return e1z * e2x - e1x * e2z > 0f
    }

    private fun distinct(face: IntArray): IntArray {
        val out = ArrayList<Int>()
        for (i in face.indices) if (face[i] != face[(i + 1) % face.size]) out += face[i]
        return out.toIntArray()
    }

    private fun fan(face: IntArray, out: MutableList<Int>) {
        if (face.size < 3) return
        for (k in 1 until face.size - 1) { out += face[0]; out += face[k]; out += face[k + 1] }
    }

    /** Ear clipping of a simple polygon given as (x, z) points; returns index triples. */
    private fun earClip(p: List<FloatArray>): List<Triple<Int, Int, Int>> {
        val idx = p.indices.toMutableList()
        val sign = if (area(p) < 0f) -1f else 1f
        val out = ArrayList<Triple<Int, Int, Int>>()
        var guard = idx.size * idx.size + 10
        while (idx.size > 3 && guard-- > 0) {
            var clipped = false
            for (k in idx.indices) {
                val a = idx[(k + idx.size - 1) % idx.size]; val b = idx[k]; val c = idx[(k + 1) % idx.size]
                val cross = (p[b][0] - p[a][0]) * (p[c][1] - p[b][1]) - (p[c][0] - p[b][0]) * (p[b][1] - p[a][1])
                if (cross * sign <= 1e-9f) continue
                if (idx.any { it != a && it != b && it != c && inside(p, it, a, b, c) }) continue
                out += Triple(a, b, c)
                idx.removeAt(k)
                clipped = true
                break
            }
            if (!clipped) break
        }
        if (idx.size == 3) out += Triple(idx[0], idx[1], idx[2])
        return out
    }

    private fun inside(p: List<FloatArray>, q: Int, a: Int, b: Int, c: Int): Boolean {
        fun s(u: Int, v: Int, w: Int) = (p[u][0] - p[w][0]) * (p[v][1] - p[w][1]) - (p[v][0] - p[w][0]) * (p[u][1] - p[w][1])
        val d1 = s(q, a, b); val d2 = s(q, b, c); val d3 = s(q, c, a)
        val neg = d1 < 0f || d2 < 0f || d3 < 0f
        val pos = d1 > 0f || d2 > 0f || d3 > 0f
        return !(neg && pos) && !(abs(d1) < 1e-9f && abs(d2) < 1e-9f && abs(d3) < 1e-9f)
    }
}

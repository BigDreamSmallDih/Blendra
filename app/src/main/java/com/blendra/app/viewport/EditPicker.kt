package com.blendra.app.viewport

import kotlin.math.max
import kotlin.math.min

/**
 * Screen-space picking for Edit Mode. Inputs are the projected vertices (pixels, [ok] false for points behind
 * the camera). Edit Mode shows the mesh as x-ray, so picking ignores occlusion: vertices and edges pick the
 * closest to the finger, faces pick the one nearest the camera under it. Pure Kotlin so it is unit tested.
 */
object EditPicker {
    /** Index of the vertex closest to (tx, ty) within [radius] pixels, or -1. */
    fun nearestVertex(xs: FloatArray, ys: FloatArray, ok: BooleanArray, tx: Float, ty: Float, radius: Float): Int {
        var best = -1
        var bestD = radius * radius
        for (i in xs.indices) {
            if (!ok[i]) continue
            val dx = xs[i] - tx; val dy = ys[i] - ty
            val d = dx * dx + dy * dy
            if (d <= bestD) { bestD = d; best = i }
        }
        return best
    }

    /** Index (into the pair list [edges]) of the edge closest to (tx, ty) within [radius] pixels, or -1. */
    fun nearestEdge(xs: FloatArray, ys: FloatArray, ok: BooleanArray, edges: IntArray, tx: Float, ty: Float, radius: Float): Int {
        var best = -1
        var bestD = radius * radius
        for (e in 0 until edges.size / 2) {
            val a = edges[e * 2]; val b = edges[e * 2 + 1]
            if (!ok[a] || !ok[b]) continue
            val d = distSq(tx, ty, xs[a], ys[a], xs[b], ys[b])
            if (d <= bestD) { bestD = d; best = e }
        }
        return best
    }

    /** The triangle under (tx, ty) that is nearest the camera, or -1. */
    fun frontFace(xs: FloatArray, ys: FloatArray, depth: FloatArray, ok: BooleanArray, tris: IntArray, tx: Float, ty: Float): Int {
        var best = -1
        var bestDepth = Float.MAX_VALUE
        for (f in 0 until tris.size / 3) {
            val a = tris[f * 3]; val b = tris[f * 3 + 1]; val c = tris[f * 3 + 2]
            if (!ok[a] || !ok[b] || !ok[c]) continue
            if (!inside(tx, ty, xs[a], ys[a], xs[b], ys[b], xs[c], ys[c])) continue
            val d = (depth[a] + depth[b] + depth[c]) / 3f
            if (d < bestDepth) { bestDepth = d; best = f }
        }
        return best
    }

    /** Every undirected edge once, as vertex pairs. */
    fun uniqueEdges(tris: IntArray): IntArray {
        val seen = LinkedHashSet<Long>()
        for (f in 0 until tris.size / 3) for (k in 0..2) {
            val a = tris[f * 3 + k]; val b = tris[f * 3 + (k + 1) % 3]
            seen += min(a, b).toLong() * 0x100000000L + max(a, b)
        }
        val out = IntArray(seen.size * 2)
        var i = 0
        for (key in seen) { out[i++] = (key ushr 32).toInt(); out[i++] = (key and 0xFFFFFFFFL).toInt() }
        return out
    }

    private fun distSq(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val abx = bx - ax; val aby = by - ay
        val len2 = abx * abx + aby * aby
        val t = if (len2 < 1e-9f) 0f else (((px - ax) * abx + (py - ay) * aby) / len2).coerceIn(0f, 1f)
        val cx = ax + abx * t - px; val cy = ay + aby * t - py
        return cx * cx + cy * cy
    }

    private fun inside(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float): Boolean {
        val d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by)
        val d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy)
        val d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay)
        val neg = d1 < 0 || d2 < 0 || d3 < 0
        val pos = d1 > 0 || d2 > 0 || d3 > 0
        return !(neg && pos)
    }
}

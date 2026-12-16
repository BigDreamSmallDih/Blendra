package com.blendra.app.gizmo

import com.blendra.app.camera.ScreenPoint
import com.blendra.app.camera.ScreenProjection
import com.blendra.app.transform.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class RingHit(val axis: Int, val sample: Int)

/**
 * Screen-space geometry of the transform gizmo for one object: three axis
 * handles and three rotation rings, all with a constant on-screen size.
 * Pure Kotlin; hit testing and drag mapping are unit tested.
 *
 * @property axisLength world-space length that makes an axis handle [lengthPx] long on screen.
 */
data class GizmoLayout(
    val origin: ScreenPoint,
    val axisLength: Float,
    val tips: List<ScreenPoint>,
    val rings: List<List<ScreenPoint>>,
) {
    /** Index of the axis handle (segment origin -> tip) closest to ([x], [y]) within [radiusPx], or -1. */
    fun hitAxis(x: Float, y: Float, radiusPx: Float): Int {
        var best = -1
        var bestDist = radiusPx
        for (axis in 0..2) {
            val tip = tips[axis]
            val len = dist(origin.x, origin.y, tip.x, tip.y)
            if (len < MIN_HANDLE_PX) continue
            val d = distanceToSegment(x, y, origin.x, origin.y, tip.x, tip.y)
            if (d <= bestDist) { bestDist = d; best = axis }
        }
        return best
    }

    /** The ring sample closest to ([x], [y]) within [radiusPx], or null. */
    fun hitRing(x: Float, y: Float, radiusPx: Float): RingHit? {
        var best: RingHit? = null
        var bestDist = radiusPx
        for (axis in 0..2) rings[axis].forEachIndexed { i, p ->
            val d = dist(x, y, p.x, p.y)
            if (d <= bestDist) { bestDist = d; best = RingHit(axis, i) }
        }
        return best
    }

    /** World distance along [axis] corresponding to a screen drag of ([dx], [dy]) pixels. */
    fun axisDelta(axis: Int, dx: Float, dy: Float): Float {
        val tip = tips[axis]
        val vx = tip.x - origin.x; val vy = tip.y - origin.y
        val l2 = vx * vx + vy * vy
        if (l2 < MIN_HANDLE_PX * MIN_HANDLE_PX) return 0f
        return (dx * vx + dy * vy) / l2 * axisLength
    }

    /** Rotation in radians about [axis] for a drag of ([dx], [dy]) pixels, measured at ring [sample]. */
    fun ringAngle(axis: Int, sample: Int, dx: Float, dy: Float): Float {
        val ring = rings[axis]
        val n = ring.size
        val a = ring[(sample - 1 + n) % n]
        val b = ring[(sample + 1) % n]
        val tx = b.x - a.x; val ty = b.y - a.y
        val l2 = tx * tx + ty * ty
        if (l2 < 1e-3f) return 0f
        val span = 2f * (2f * PI.toFloat() / n) // the angle covered between neighbours a and b
        return span * (dx * tx + dy * ty) / l2
    }

    companion object {
        const val RING_SAMPLES = 48
        const val MIN_HANDLE_PX = 12f

        val AXES = arrayOf(Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f), Vec3(0f, 0f, 1f))

        // Ring plane bases (u, v) with u x v = axis, so increasing angle is a positive rotation.
        private val RING_U = arrayOf(Vec3(0f, 1f, 0f), Vec3(0f, 0f, 1f), Vec3(1f, 0f, 0f))
        private val RING_V = arrayOf(Vec3(0f, 0f, 1f), Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f))

        /** Returns null when any part of the gizmo would be behind the camera. */
        fun build(projection: ScreenProjection, origin: Vec3, lengthPx: Float): GizmoLayout? {
            val o = projection.project(origin) ?: return null
            val len = lengthPx / projection.pixelsPerUnit(o.depth)
            val tips = ArrayList<ScreenPoint>(3)
            for (a in AXES) {
                tips += projection.project(Vec3(origin.x + a.x * len, origin.y + a.y * len, origin.z + a.z * len))
                    ?: return null
            }
            val rings = ArrayList<List<ScreenPoint>>(3)
            for (axis in 0..2) {
                val u = RING_U[axis]; val v = RING_V[axis]
                val pts = ArrayList<ScreenPoint>(RING_SAMPLES)
                for (i in 0 until RING_SAMPLES) {
                    val th = 2.0 * PI * i / RING_SAMPLES
                    val c = cos(th).toFloat(); val s = sin(th).toFloat()
                    pts += projection.project(
                        Vec3(
                            origin.x + len * (u.x * c + v.x * s),
                            origin.y + len * (u.y * c + v.y * s),
                            origin.z + len * (u.z * c + v.z * s),
                        ),
                    ) ?: return null
                }
                rings += pts
            }
            return GizmoLayout(o, len, tips, rings)
        }

        private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = ax - bx; val dy = ay - by
            return sqrt(dx * dx + dy * dy)
        }

        private fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val vx = bx - ax; val vy = by - ay
            val l2 = vx * vx + vy * vy
            val t = if (l2 == 0f) 0f else (((px - ax) * vx + (py - ay) * vy) / l2).coerceIn(0f, 1f)
            return dist(px, py, ax + t * vx, ay + t * vy)
        }
    }
}

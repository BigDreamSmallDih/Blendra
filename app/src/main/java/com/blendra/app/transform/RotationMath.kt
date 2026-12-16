package com.blendra.app.transform

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 3x3 rotation matrices (row-major FloatArray of 9) in the convention of
 * [Transform]: Euler angles in degrees with R = Rz * Ry * Rx.
 */
object RotationMath {

    fun fromEuler(degrees: Vec3): FloatArray {
        val rx = Math.toRadians(degrees.x.toDouble())
        val ry = Math.toRadians(degrees.y.toDouble())
        val rz = Math.toRadians(degrees.z.toDouble())
        val cx = cos(rx).toFloat(); val sx = sin(rx).toFloat()
        val cy = cos(ry).toFloat(); val sy = sin(ry).toFloat()
        val cz = cos(rz).toFloat(); val sz = sin(rz).toFloat()
        return floatArrayOf(
            cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx,
            sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx,
            -sy, cy * sx, cy * cx,
        )
    }

    /** Rotation by [radians] about world axis [axis] (0 = X, 1 = Y, 2 = Z), right-handed. */
    fun fromAxisAngle(axis: Int, radians: Float): FloatArray {
        val c = cos(radians); val s = sin(radians)
        return when (axis) {
            0 -> floatArrayOf(1f, 0f, 0f, 0f, c, -s, 0f, s, c)
            1 -> floatArrayOf(c, 0f, s, 0f, 1f, 0f, -s, 0f, c)
            2 -> floatArrayOf(c, -s, 0f, s, c, 0f, 0f, 0f, 1f)
            else -> throw IllegalArgumentException("axis must be 0..2")
        }
    }

    fun multiply(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(9)
        for (r in 0..2) for (c in 0..2) {
            out[r * 3 + c] = a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
        }
        return out
    }

    /** Euler angles (degrees) whose [fromEuler] equals [m]. Handles the gimbal-lock poles. */
    fun toEulerDegrees(m: FloatArray): Vec3 {
        val r20 = m[6].coerceIn(-1f, 1f)
        val x: Double; val y: Double; val z: Double
        if (abs(r20) < 0.99999f) {
            y = asin(-r20.toDouble())
            x = atan2(m[7].toDouble(), m[8].toDouble())
            z = atan2(m[3].toDouble(), m[0].toDouble())
        } else if (r20 < 0f) { // y = +90: only x - z is determined
            y = Math.PI / 2
            z = 0.0
            x = atan2(m[1].toDouble(), m[4].toDouble())
        } else { // y = -90: only x + z is determined
            y = -Math.PI / 2
            z = 0.0
            x = atan2(-m[1].toDouble(), m[4].toDouble())
        }
        return Vec3(
            Math.toDegrees(x).toFloat(),
            Math.toDegrees(y).toFloat(),
            Math.toDegrees(z).toFloat(),
        )
    }
}

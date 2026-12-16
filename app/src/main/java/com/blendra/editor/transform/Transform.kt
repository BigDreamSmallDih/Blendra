package com.blendra.editor.transform

import kotlin.math.cos
import kotlin.math.sin

/**
 * Position, rotation and scale of an object, stored the way a user edits them.
 *
 * Rotation is Euler angles in degrees. The rotation matrix is
 * `Rz * Ry * Rx`, i.e. X is applied first, then Y, then Z.
 */
data class Transform(
    val position: Vec3 = Vec3.ZERO,
    val rotationDegrees: Vec3 = Vec3.ZERO,
    val scale: Vec3 = Vec3.ONE,
) {
    /**
     * Returns the 4x4 local-to-parent matrix, column-major (the layout
     * Filament's `TransformManager.setTransform` expects): `T * R * S`.
     */
    fun toMatrix(): FloatArray {
        val rx = Math.toRadians(rotationDegrees.x.toDouble())
        val ry = Math.toRadians(rotationDegrees.y.toDouble())
        val rz = Math.toRadians(rotationDegrees.z.toDouble())
        val cx = cos(rx).toFloat(); val sx = sin(rx).toFloat()
        val cy = cos(ry).toFloat(); val sy = sin(ry).toFloat()
        val cz = cos(rz).toFloat(); val sz = sin(rz).toFloat()

        val r00 = cz * cy
        val r01 = cz * sy * sx - sz * cx
        val r02 = cz * sy * cx + sz * sx
        val r10 = sz * cy
        val r11 = sz * sy * sx + cz * cx
        val r12 = sz * sy * cx - cz * sx
        val r20 = -sy
        val r21 = cy * sx
        val r22 = cy * cx

        return floatArrayOf(
            r00 * scale.x, r10 * scale.x, r20 * scale.x, 0f,
            r01 * scale.y, r11 * scale.y, r21 * scale.y, 0f,
            r02 * scale.z, r12 * scale.z, r22 * scale.z, 0f,
            position.x, position.y, position.z, 1f,
        )
    }
}

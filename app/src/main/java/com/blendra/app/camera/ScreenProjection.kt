package com.blendra.app.camera

import com.blendra.app.transform.Vec3
import kotlin.math.tan

/** A point in view pixels (origin top-left) plus its distance in front of the camera. */
data class ScreenPoint(val x: Float, val y: Float, val depth: Float)

/**
 * Perspective projection that matches the Filament camera (look-at the target,
 * Y up, vertical field of view [fovDegrees], aspect = width / height).
 * Pure Kotlin so gizmo hit testing can be unit tested.
 */
class ScreenProjection(
    private val eye: Vec3,
    private val basis: CameraBasis,
    fovDegrees: Float,
    private val width: Float,
    private val height: Float,
) {
    private val tanHalf = tan(Math.toRadians(fovDegrees / 2.0)).toFloat()
    private val aspect = if (height > 0f) width / height else 1f

    /** Returns null for points behind (or too close to) the camera. */
    fun project(p: Vec3): ScreenPoint? {
        val dx = p.x - eye.x; val dy = p.y - eye.y; val dz = p.z - eye.z
        val x = dx * basis.right.x + dy * basis.right.y + dz * basis.right.z
        val y = dx * basis.up.x + dy * basis.up.y + dz * basis.up.z
        val z = dx * basis.forward.x + dy * basis.forward.y + dz * basis.forward.z
        if (z < NEAR) return null
        val ndcX = x / (z * tanHalf * aspect)
        val ndcY = y / (z * tanHalf)
        return ScreenPoint((ndcX * 0.5f + 0.5f) * width, (0.5f - ndcY * 0.5f) * height, z)
    }

    /** Pixels covered by one world unit facing the camera at [depth]. */
    fun pixelsPerUnit(depth: Float): Float = height / (2f * tanHalf * depth)

    companion object {
        const val NEAR = 0.05f

        fun of(state: OrbitCameraState, width: Float, height: Float) =
            ScreenProjection(state.eye(), state.basis(), OrbitCameraState.FOV_DEGREES, width, height)
    }
}

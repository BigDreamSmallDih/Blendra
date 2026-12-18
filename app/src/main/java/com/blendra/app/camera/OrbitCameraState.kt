package com.blendra.app.camera

import com.blendra.app.transform.Vec3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Math of an orbit camera that looks at a [target] point (the origin by
 * default). Pure Kotlin.
 *
 * Input changes *goal* values; [step] eases the current values towards them,
 * which is what makes camera movement smooth. Pitch is clamped to avoid
 * flipping over the poles, distance to avoid zooming into the target or out to
 * infinity, and the target to stay within [MAX_TARGET_RADIUS] of the origin.
 */
class OrbitCameraState(
    yawDegrees: Float = DEFAULT_YAW,
    pitchDegrees: Float = DEFAULT_PITCH,
    distance: Float = DEFAULT_DISTANCE,
) {
    var yawDegrees = yawDegrees
        private set
    var pitchDegrees = pitchDegrees.coerceIn(MIN_PITCH, MAX_PITCH)
        private set
    var distance = distance.coerceIn(MIN_DISTANCE, MAX_DISTANCE)
        private set
    var target: Vec3 = Vec3.ZERO
        private set

    private var goalYaw = this.yawDegrees
    private var goalPitch = this.pitchDegrees
    private var goalDistance = this.distance
    private var goalTarget: Vec3 = Vec3.ZERO

    /** Drag of ([dxPx], [dyPx]) pixels: dragging right/down rotates the scene with the finger. */
    fun orbit(dxPx: Float, dyPx: Float) {
        goalYaw -= dxPx * DEGREES_PER_PIXEL
        goalPitch = (goalPitch + dyPx * DEGREES_PER_PIXEL).coerceIn(MIN_PITCH, MAX_PITCH)
    }

    /** [scaleFactor] > 1 zooms in (fingers spread), < 1 zooms out. */
    fun zoom(scaleFactor: Float) {
        if (scaleFactor <= 0f || scaleFactor.isNaN()) return
        goalDistance = (goalDistance / scaleFactor).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    }

    /** Moves the target in the screen plane so the scene follows a two-finger drag of ([dxPx], [dyPx]). */
    fun pan(dxPx: Float, dyPx: Float, viewportHeightPx: Float) {
        if (viewportHeightPx <= 0f) return
        val worldPerPixel = 2f * goalDistance * tan(Math.toRadians(FOV_DEGREES / 2.0)).toFloat() / viewportHeightPx
        val b = basis()
        goalTarget = clampTarget(
            Vec3(
                goalTarget.x - b.right.x * dxPx * worldPerPixel + b.up.x * dyPx * worldPerPixel,
                goalTarget.y - b.right.y * dxPx * worldPerPixel + b.up.y * dyPx * worldPerPixel,
                goalTarget.z - b.right.z * dxPx * worldPerPixel + b.up.z * dyPx * worldPerPixel,
            ),
        )
    }

    /** Smoothly looks along the given angles, taking the shortest way round in yaw. */
    /** Sets the zoom distance (clamped), smoothly. */
    fun setDistanceGoal(d: Float) {
        goalDistance = d.coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    }

    /** Looks at the centre of a bounding sphere and backs off until the whole sphere is in view. */
    fun fitSphere(center: Vec3, radius: Float) {
        goalTarget = clampTarget(center)
        val half = Math.toRadians(FOV_DEGREES / 2.0)
        goalDistance = (radius / Math.tan(half).toFloat() * FIT_MARGIN).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    }

    fun snapTo(yawDegrees: Float, pitchDegrees: Float) {
        goalYaw = this.yawDegrees + wrap180(yawDegrees - this.yawDegrees)
        goalPitch = pitchDegrees.coerceIn(MIN_PITCH, MAX_PITCH)
    }

    /** Smoothly re-centres the view on [point]. */
    fun focusOn(point: Vec3) {
        goalTarget = clampTarget(point)
    }

    /** Back to the default view looking at the origin. */
    fun reset() {
        snapTo(DEFAULT_YAW, DEFAULT_PITCH)
        goalDistance = DEFAULT_DISTANCE
        goalTarget = Vec3.ZERO
    }

    /** Eases the current values towards the goals; frame-rate independent. */
    fun step(dtSeconds: Float) {
        val alpha = 1f - exp(-SMOOTHING * dtSeconds.coerceAtLeast(0f))
        yawDegrees += (goalYaw - yawDegrees) * alpha
        pitchDegrees += (goalPitch - pitchDegrees) * alpha
        distance += (goalDistance - distance) * alpha
        target = Vec3(
            target.x + (goalTarget.x - target.x) * alpha,
            target.y + (goalTarget.y - target.y) * alpha,
            target.z + (goalTarget.z - target.z) * alpha,
        )
    }

    /** Camera axes for the current angles (Y up). */
    fun basis(): CameraBasis {
        val yaw = Math.toRadians(yawDegrees.toDouble())
        val pitch = Math.toRadians(pitchDegrees.toDouble())
        val sy = sin(yaw).toFloat(); val cy = cos(yaw).toFloat()
        val sp = sin(pitch).toFloat(); val cp = cos(pitch).toFloat()
        return CameraBasis(
            right = Vec3(cy, 0f, -sy),
            up = Vec3(-sy * sp, cp, -cy * sp),
            forward = Vec3(-sy * cp, -sp, -cy * cp),
        )
    }

    /** Camera position in world space. */
    fun eye(): Vec3 {
        val f = basis().forward
        return Vec3(target.x - f.x * distance, target.y - f.y * distance, target.z - f.z * distance)
    }

    private fun clampTarget(v: Vec3): Vec3 {
        val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
        if (len <= MAX_TARGET_RADIUS) return v
        val k = MAX_TARGET_RADIUS / len
        return Vec3(v.x * k, v.y * k, v.z * k)
    }

    private fun wrap180(d: Float): Float {
        var r = d % 360f
        if (r > 180f) r -= 360f
        if (r <= -180f) r += 360f
        return if (abs(r) < 1e-6f) 0f else r
    }

    companion object {
        const val DEFAULT_YAW = 35f
        const val DEFAULT_PITCH = 25f
        const val DEFAULT_DISTANCE = 6f
        const val MIN_PITCH = -85f
        const val MAX_PITCH = 85f
        const val MIN_DISTANCE = 1.5f
        const val MAX_DISTANCE = 40f
        const val MAX_TARGET_RADIUS = 100f
        const val DEGREES_PER_PIXEL = 0.3f
        const val SMOOTHING = 18f

        /** Vertical field of view of the Filament camera. */
        const val FOV_DEGREES = 45f
        const val FIT_MARGIN = 1.25f
    }
}

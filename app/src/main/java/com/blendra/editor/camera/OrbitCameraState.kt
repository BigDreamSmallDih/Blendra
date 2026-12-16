package com.blendra.editor.camera

import com.blendra.editor.transform.Vec3
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Math of an orbit camera that always looks at the origin. Pure Kotlin.
 *
 * Input changes the *target* yaw/pitch/distance; [step] eases the *current*
 * values towards the targets, which is what makes camera movement smooth.
 * Pitch is clamped to avoid flipping over the poles and distance is clamped
 * to avoid zooming into the target or out to infinity.
 */
class OrbitCameraState(
    yawDegrees: Float = 35f,
    pitchDegrees: Float = 25f,
    distance: Float = 6f,
) {
    var yawDegrees = yawDegrees
        private set
    var pitchDegrees = pitchDegrees.coerceIn(MIN_PITCH, MAX_PITCH)
        private set
    var distance = distance.coerceIn(MIN_DISTANCE, MAX_DISTANCE)
        private set

    private var targetYaw = this.yawDegrees
    private var targetPitch = this.pitchDegrees
    private var targetDistance = this.distance

    /** Drag of ([dxPx], [dyPx]) pixels: dragging right/down rotates the scene with the finger. */
    fun orbit(dxPx: Float, dyPx: Float) {
        targetYaw -= dxPx * DEGREES_PER_PIXEL
        targetPitch = (targetPitch + dyPx * DEGREES_PER_PIXEL).coerceIn(MIN_PITCH, MAX_PITCH)
    }

    /** [scaleFactor] > 1 zooms in (fingers spread), < 1 zooms out. */
    fun zoom(scaleFactor: Float) {
        if (scaleFactor <= 0f || scaleFactor.isNaN()) return
        targetDistance = (targetDistance / scaleFactor).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    }

    /** Eases the current values towards the targets; frame-rate independent. */
    fun step(dtSeconds: Float) {
        val alpha = 1f - exp(-SMOOTHING * dtSeconds.coerceAtLeast(0f))
        yawDegrees += (targetYaw - yawDegrees) * alpha
        pitchDegrees += (targetPitch - pitchDegrees) * alpha
        distance += (targetDistance - distance) * alpha
    }

    /** Camera position in world space (Y up). */
    fun eye(): Vec3 {
        val yaw = Math.toRadians(yawDegrees.toDouble())
        val pitch = Math.toRadians(pitchDegrees.toDouble())
        val horizontal = distance * cos(pitch).toFloat()
        return Vec3(
            horizontal * sin(yaw).toFloat(),
            distance * sin(pitch).toFloat(),
            horizontal * cos(yaw).toFloat(),
        )
    }

    companion object {
        const val MIN_PITCH = -85f
        const val MAX_PITCH = 85f
        const val MIN_DISTANCE = 1.5f
        const val MAX_DISTANCE = 40f
        const val DEGREES_PER_PIXEL = 0.3f
        const val SMOOTHING = 18f
    }
}

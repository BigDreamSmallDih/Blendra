package com.blendra.app.camera

import com.blendra.app.transform.Vec3
import com.google.android.filament.Camera

/**
 * Drives a Filament [Camera] from user input. The maths lives in
 * [OrbitCameraState]; this class forwards input and writes the result to the
 * camera once per frame.
 */
class CameraController(private val camera: Camera, val state: OrbitCameraState = OrbitCameraState()) {

    init {
        apply()
    }

    fun orbitBy(dxPx: Float, dyPx: Float) = state.orbit(dxPx, dyPx)

    fun zoomBy(scaleFactor: Float) = state.zoom(scaleFactor)

    fun panBy(dxPx: Float, dyPx: Float, viewportHeightPx: Float) = state.pan(dxPx, dyPx, viewportHeightPx)

    fun snapTo(yawDegrees: Float, pitchDegrees: Float) = state.snapTo(yawDegrees, pitchDegrees)

    fun focusOn(point: Vec3) = state.focusOn(point)

    fun setDistance(distance: Float) = state.setDistanceGoal(distance)

    fun fitSphere(center: Vec3, radius: Float) = state.fitSphere(center, radius)

    fun reset() = state.reset()

    /** Call once per frame with the elapsed time. */
    fun update(dtSeconds: Float) {
        state.step(dtSeconds)
        apply()
    }

    private fun apply() {
        val e = state.eye()
        val t = state.target
        camera.lookAt(
            e.x.toDouble(), e.y.toDouble(), e.z.toDouble(),
            t.x.toDouble(), t.y.toDouble(), t.z.toDouble(),
            0.0, 1.0, 0.0,
        )
    }
}

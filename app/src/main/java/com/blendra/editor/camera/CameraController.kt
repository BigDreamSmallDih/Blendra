package com.blendra.editor.camera

import com.google.android.filament.Camera

/**
 * Drives a Filament [Camera] from user input. The maths lives in
 * [OrbitCameraState]; this class only forwards input and writes the result to
 * the camera once per frame.
 */
class CameraController(private val camera: Camera, val state: OrbitCameraState = OrbitCameraState()) {

    init {
        apply()
    }

    fun orbitBy(dxPx: Float, dyPx: Float) = state.orbit(dxPx, dyPx)

    fun zoomBy(scaleFactor: Float) = state.zoom(scaleFactor)

    /** Call once per frame with the elapsed time. */
    fun update(dtSeconds: Float) {
        state.step(dtSeconds)
        apply()
    }

    private fun apply() {
        val e = state.eye()
        camera.lookAt(e.x.toDouble(), e.y.toDouble(), e.z.toDouble(), 0.0, 0.0, 0.0, 0.0, 1.0, 0.0)
    }
}

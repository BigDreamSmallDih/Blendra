package com.blendra.editor.camera

import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitCameraStateTest {
    private fun OrbitCameraState.settle() = repeat(600) { step(1f / 60f) }

    @Test fun pitchIsClampedSoCameraNeverFlips() {
        val s = OrbitCameraState()
        s.orbit(0f, 100_000f)
        s.settle()
        assertEquals(OrbitCameraState.MAX_PITCH, s.pitchDegrees, 0.01f)
        s.orbit(0f, -1_000_000f)
        s.settle()
        assertEquals(OrbitCameraState.MIN_PITCH, s.pitchDegrees, 0.01f)
    }

    @Test fun distanceIsClamped() {
        val s = OrbitCameraState()
        repeat(100) { s.zoom(1.5f) }
        s.settle()
        assertEquals(OrbitCameraState.MIN_DISTANCE, s.distance, 0.001f)
        repeat(100) { s.zoom(0.5f) }
        s.settle()
        assertEquals(OrbitCameraState.MAX_DISTANCE, s.distance, 0.001f)
    }

    @Test fun invalidZoomIsIgnored() {
        val s = OrbitCameraState(distance = 6f)
        s.zoom(0f); s.zoom(-1f); s.zoom(Float.NaN)
        s.settle()
        assertEquals(6f, s.distance, 0.001f)
    }

    @Test fun movementIsSmoothedNotInstant() {
        val s = OrbitCameraState(yawDegrees = 0f)
        s.orbit(-100f, 0f) // target yaw +30
        s.step(1f / 60f)
        assertTrue(s.yawDegrees > 0f && s.yawDegrees < 30f)
        s.settle()
        assertEquals(30f, s.yawDegrees, 0.01f)
    }

    @Test fun eyeIsAtDistanceFromOrigin() {
        val s = OrbitCameraState(yawDegrees = 70f, pitchDegrees = 40f, distance = 8f)
        val e = s.eye()
        assertEquals(8f, sqrt(e.x * e.x + e.y * e.y + e.z * e.z), 1e-4f)
        assertTrue(e.y > 0f)
    }

    @Test fun eyeAtZeroAnglesIsOnPositiveZ() {
        val e = OrbitCameraState(0f, 0f, 5f).eye()
        assertEquals(0f, e.x, 1e-5f); assertEquals(0f, e.y, 1e-5f); assertEquals(5f, e.z, 1e-5f)
    }

    @Test fun largeFrameTimeDoesNotOvershoot() {
        val s = OrbitCameraState(yawDegrees = 0f)
        s.orbit(-100f, 0f)
        s.step(10f)
        assertTrue(s.yawDegrees <= 30.0001f)
    }
}

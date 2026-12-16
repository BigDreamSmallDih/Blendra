package com.blendra.app.camera

import com.blendra.app.transform.Vec3
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraPanAndProjectionTest {
    private fun OrbitCameraState.settle() = repeat(600) { step(1f / 60f) }
    private fun dot(a: Vec3, b: Vec3) = a.x * b.x + a.y * b.y + a.z * b.z

    @Test fun basisIsOrthonormalAndUpPointsUp() {
        val s = OrbitCameraState(70f, 40f, 5f)
        val b = s.basis()
        assertEquals(0f, dot(b.right, b.up), 1e-5f)
        assertEquals(0f, dot(b.right, b.forward), 1e-5f)
        assertEquals(0f, dot(b.up, b.forward), 1e-5f)
        assertEquals(1f, dot(b.up, b.up), 1e-5f)
        assertTrue(b.up.y > 0f)
        // Eye looks at the target.
        val e = s.eye()
        assertEquals(5f, sqrt(e.x * e.x + e.y * e.y + e.z * e.z), 1e-4f)
        assertEquals(-5f, dot(Vec3(e.x, e.y, e.z), b.forward), 1e-4f)
    }

    @Test fun panMovesTargetAlongScreenAxesAndKeepsDistance() {
        val s = OrbitCameraState(0f, 0f, 6f)
        s.pan(-100f, 0f, 1000f) // drag left -> scene follows -> target moves right (+X at yaw 0)
        s.settle()
        assertTrue(s.target.x > 0f)
        assertEquals(0f, s.target.y, 1e-4f)
        assertEquals(6f, s.distance, 1e-3f)
        s.pan(0f, 100f, 1000f) // drag down -> target moves up
        s.settle()
        assertTrue(s.target.y > 0f)
    }

    @Test fun panIsBoundedAndIgnoresEmptyViewport() {
        val s = OrbitCameraState()
        s.pan(1f, 1f, 0f)
        s.settle()
        assertEquals(Vec3.ZERO, s.target)
        repeat(100) { s.pan(-100_000f, 0f, 100f) }
        s.settle()
        val t = s.target
        assertTrue(sqrt(t.x * t.x + t.y * t.y + t.z * t.z) <= OrbitCameraState.MAX_TARGET_RADIUS + 0.01f)
    }

    @Test fun snapTakesShortestWayAndResetRestoresDefaults() {
        val s = OrbitCameraState(170f, 0f, 6f)
        s.snapTo(-170f, 0f) // 20 degrees apart through 180, not 340 the long way
        s.step(1f / 60f)
        assertTrue(s.yawDegrees > 170f)
        s.settle()
        assertEquals(190f, s.yawDegrees, 0.01f) // equivalent to -170
        s.pan(50f, 50f, 500f); s.zoom(2f); s.orbit(30f, 30f)
        s.reset(); s.settle()
        assertEquals(0f, s.target.x, 1e-3f)
        assertEquals(OrbitCameraState.DEFAULT_DISTANCE, s.distance, 1e-3f)
        assertEquals(OrbitCameraState.DEFAULT_PITCH, s.pitchDegrees, 1e-2f)
    }

    @Test fun focusOnMovesTarget() {
        val s = OrbitCameraState()
        s.focusOn(Vec3(2f, 1f, -3f)); s.settle()
        assertEquals(2f, s.target.x, 1e-3f); assertEquals(-3f, s.target.z, 1e-3f)
    }

    @Test fun targetProjectsToScreenCentre() {
        val p = ScreenProjection.of(OrbitCameraState(), 1920f, 1080f)
        val c = p.project(Vec3.ZERO)!!
        assertEquals(960f, c.x, 0.01f); assertEquals(540f, c.y, 0.01f)
        assertEquals(6f, c.depth, 1e-3f)
    }

    @Test fun rightAppearsRightAndUpAppearsUp() {
        val state = OrbitCameraState()
        val b = state.basis()
        val p = ScreenProjection.of(state, 1920f, 1080f)
        val origin = p.project(Vec3.ZERO)!!
        val r = p.project(b.right)!!
        val u = p.project(b.up)!!
        assertTrue(r.x > origin.x)
        assertEquals(origin.y, r.y, 1f)
        assertTrue(u.y < origin.y) // screen y grows downwards
    }

    @Test fun pixelsPerUnitMatchesProjectedUnitVector() {
        val state = OrbitCameraState(0f, 0f, 6f)
        val p = ScreenProjection.of(state, 1920f, 1080f)
        val o = p.project(Vec3.ZERO)!!
        val one = p.project(Vec3(1f, 0f, 0f))!!
        // The unit vector is slightly deeper than the origin only through perspective; compare to ppu at its depth.
        assertEquals(p.pixelsPerUnit(o.depth), abs(one.x - o.x), 3f)
    }

    @Test fun pointsBehindCameraAreNull() {
        val state = OrbitCameraState(0f, 0f, 6f) // eye at +Z looking to -Z
        val p = ScreenProjection.of(state, 1920f, 1080f)
        assertNull(p.project(Vec3(0f, 0f, 20f)))
        assertNotNull(p.project(Vec3(0f, 0f, -20f)))
    }
}

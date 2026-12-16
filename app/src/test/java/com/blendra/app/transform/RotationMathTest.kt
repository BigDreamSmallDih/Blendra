package com.blendra.app.transform

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class RotationMathTest {
    private val eps = 1e-4f

    private fun roundTrip(e: Vec3) {
        val m = RotationMath.fromEuler(e)
        val back = RotationMath.fromEuler(RotationMath.toEulerDegrees(m))
        assertArrayEquals("euler $e", m, back, eps)
    }

    @Test fun eulerRoundTripPreservesRotation() {
        listOf(
            Vec3(0f, 0f, 0f), Vec3(30f, 40f, 50f), Vec3(-120f, 10f, 170f), Vec3(10f, -80f, -30f),
            Vec3(45f, 90f, 0f), Vec3(20f, -90f, 70f), Vec3(179f, 5f, -179f),
        ).forEach { roundTrip(it) }
    }

    @Test fun matrixMatchesTransformRotationPart() {
        val e = Vec3(25f, -40f, 65f)
        val r = RotationMath.fromEuler(e)
        val m = Transform(rotationDegrees = e).toMatrix() // column-major 4x4
        for (row in 0..2) for (col in 0..2) assertEquals(r[row * 3 + col], m[col * 4 + row], eps)
    }

    @Test fun axisAngleMatchesSingleAxisEuler() {
        assertArrayEquals(RotationMath.fromEuler(Vec3(30f, 0f, 0f)), RotationMath.fromAxisAngle(0, Math.toRadians(30.0).toFloat()), eps)
        assertArrayEquals(RotationMath.fromEuler(Vec3(0f, 30f, 0f)), RotationMath.fromAxisAngle(1, Math.toRadians(30.0).toFloat()), eps)
        assertArrayEquals(RotationMath.fromEuler(Vec3(0f, 0f, 30f)), RotationMath.fromAxisAngle(2, Math.toRadians(30.0).toFloat()), eps)
    }

    @Test fun worldRotationComposesOnTheLeft() {
        // Rotating a Y-rotated object by 15 degrees about world Y adds up to 45.
        val m = RotationMath.multiply(
            RotationMath.fromAxisAngle(1, Math.toRadians(15.0).toFloat()),
            RotationMath.fromEuler(Vec3(0f, 30f, 0f)),
        )
        assertEquals(45f, RotationMath.toEulerDegrees(m).y, 1e-2f)
    }
}

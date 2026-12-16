package com.blendra.editor.transform

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class TransformTest {
    private val eps = 1e-5f

    @Test fun identityMatrix() {
        val expected = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
        assertArrayEquals(expected, Transform().toMatrix(), eps)
    }

    @Test fun translationIsInLastColumn() {
        val m = Transform(position = Vec3(1f, 2f, 3f)).toMatrix()
        assertEquals(1f, m[12], eps); assertEquals(2f, m[13], eps); assertEquals(3f, m[14], eps)
        assertEquals(1f, m[15], eps)
    }

    @Test fun scaleScalesColumns() {
        val m = Transform(scale = Vec3(2f, 3f, 4f)).toMatrix()
        assertEquals(2f, m[0], eps); assertEquals(3f, m[5], eps); assertEquals(4f, m[10], eps)
    }

    @Test fun rotationZ90MapsXToY() {
        val m = Transform(rotationDegrees = Vec3(0f, 0f, 90f)).toMatrix()
        // First column is the image of the X axis.
        assertEquals(0f, m[0], eps); assertEquals(1f, m[1], eps); assertEquals(0f, m[2], eps)
    }

    @Test fun rotationY90MapsXToMinusZ() {
        val m = Transform(rotationDegrees = Vec3(0f, 90f, 0f)).toMatrix()
        assertEquals(0f, m[0], eps); assertEquals(0f, m[1], eps); assertEquals(-1f, m[2], eps)
    }

    @Test fun rotationX90MapsYToZ() {
        val m = Transform(rotationDegrees = Vec3(90f, 0f, 0f)).toMatrix()
        // Second column is the image of the Y axis.
        assertEquals(0f, m[4], eps); assertEquals(0f, m[5], eps); assertEquals(1f, m[6], eps)
    }
}

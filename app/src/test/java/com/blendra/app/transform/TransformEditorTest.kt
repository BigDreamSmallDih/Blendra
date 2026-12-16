package com.blendra.app.transform

import org.junit.Assert.assertEquals
import org.junit.Test

class TransformEditorTest {
    private val id = Transform()

    @Test fun moveStepsAlongOneAxisOnly() {
        val t = TransformEditor.step(id, TransformMode.MOVE, 1, +1)
        assertEquals(Vec3(0f, 0.25f, 0f), t.position)
        assertEquals(id.rotationDegrees, t.rotationDegrees)
        assertEquals(id.scale, t.scale)
        assertEquals(-0.25f, TransformEditor.value(TransformEditor.step(id, TransformMode.MOVE, 2, -1), TransformMode.MOVE, 2), 0f)
    }

    @Test fun rotationWrapsIntoHalfOpenRange() {
        var t = id.copy(rotationDegrees = Vec3(0f, 180f, 0f))
        t = TransformEditor.step(t, TransformMode.ROTATE, 1, +1)
        assertEquals(-165f, t.rotationDegrees.y, 1e-4f)
        assertEquals(180f, TransformEditor.wrapDegrees(-180f), 0f)
        assertEquals(10f, TransformEditor.wrapDegrees(370f), 1e-4f)
    }

    @Test fun scaleNeverDropsBelowMinimum() {
        var t = id
        repeat(50) { t = TransformEditor.step(t, TransformMode.SCALE, 0, -1) }
        assertEquals(TransformEditor.MIN_SCALE, t.scale.x, 0f)
        assertEquals(1f, t.scale.y, 0f)
    }

    @Test fun scaleStepsStayOnTwoDecimals() {
        var t = id
        repeat(3) { t = TransformEditor.step(t, TransformMode.SCALE, 2, +1) }
        assertEquals(1.3f, t.scale.z, 1e-6f)
    }

    @Test fun positionIsBounded() {
        val t = TransformEditor.step(id.copy(position = Vec3(TransformEditor.MAX_POSITION, 0f, 0f)), TransformMode.MOVE, 0, +1)
        assertEquals(TransformEditor.MAX_POSITION, t.position.x, 0f)
    }

    @Test fun setClampsAndRejectsInvalidValues() {
        assertEquals(2.5f, TransformEditor.set(id, TransformMode.MOVE, 0, 2.5f).position.x, 0f)
        assertEquals(TransformEditor.MAX_POSITION, TransformEditor.set(id, TransformMode.MOVE, 1, 1e9f).position.y, 0f)
        assertEquals(-170f, TransformEditor.set(id, TransformMode.ROTATE, 2, 190f).rotationDegrees.z, 1e-4f)
        assertEquals(TransformEditor.MIN_SCALE, TransformEditor.set(id, TransformMode.SCALE, 0, -3f).scale.x, 0f)
        assertEquals(id, TransformEditor.set(id, TransformMode.MOVE, 0, Float.NaN))
    }
}

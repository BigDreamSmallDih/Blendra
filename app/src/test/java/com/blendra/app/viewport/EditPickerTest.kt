package com.blendra.app.viewport

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class EditPickerTest {
    private val xs = floatArrayOf(0f, 100f, 0f, 100f)
    private val ys = floatArrayOf(0f, 0f, 100f, 100f)
    private val ok = booleanArrayOf(true, true, true, true)

    @Test fun picksTheNearestVertexWithinTheRadius() {
        assertEquals(1, EditPicker.nearestVertex(xs, ys, ok, 90f, 8f, 30f))
        assertEquals(-1, EditPicker.nearestVertex(xs, ys, ok, 50f, 50f, 30f))
    }

    @Test fun ignoresVerticesBehindTheCamera() {
        assertEquals(-1, EditPicker.nearestVertex(xs, ys, booleanArrayOf(false, true, true, true), 2f, 2f, 20f))
    }

    @Test fun picksTheNearestEdge() {
        val edges = intArrayOf(0, 1, 1, 3)
        assertEquals(0, EditPicker.nearestEdge(xs, ys, ok, edges, 50f, 6f, 20f))
        assertEquals(1, EditPicker.nearestEdge(xs, ys, ok, edges, 95f, 60f, 20f))
        assertEquals(-1, EditPicker.nearestEdge(xs, ys, ok, edges, 40f, 70f, 20f))
    }

    @Test fun picksTheFrontMostFaceUnderTheFinger() {
        // Two overlapping screen triangles (vertices 0-2 and 4-6) at different depths.
        val x = floatArrayOf(0f, 100f, 0f, 0f, 0f, 100f, 0f)
        val y = floatArrayOf(0f, 0f, 100f, 0f, 0f, 0f, 100f)
        val d = floatArrayOf(5f, 5f, 5f, 0f, 2f, 2f, 2f)
        val all = BooleanArray(7) { true }
        val tris = intArrayOf(0, 1, 2, 4, 5, 6)
        assertEquals(1, EditPicker.frontFace(x, y, d, all, tris, 20f, 20f))
        assertEquals(-1, EditPicker.frontFace(x, y, d, all, tris, 90f, 90f))
    }

    @Test fun uniqueEdgesListsEachEdgeOnce() {
        // Two triangles sharing the edge 1-2.
        val e = EditPicker.uniqueEdges(intArrayOf(0, 1, 2, 1, 3, 2))
        assertEquals(5, e.size / 2)
        assertArrayEquals(intArrayOf(0, 1), e.copyOfRange(0, 2))
    }
}

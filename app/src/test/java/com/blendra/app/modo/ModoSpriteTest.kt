package com.blendra.app.modo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModoSpriteTest {
    @Test fun spriteIsARectangleOfCells() {
        assertEquals(16, ModoSprite.height)
        assertEquals(19, ModoSprite.columns)
        assertTrue(ModoSprite.rows.all { it.length == 19 && it.all { c -> c == '#' || c == '.' } })
    }

    @Test fun hasTwoEyesAndFiveLegs() {
        val eyeCells = (3..6).count { r -> ModoSprite.isWhite(5, r) } + (3..6).count { r -> ModoSprite.isWhite(12, r) }
        assertEquals(8, eyeCells)
        val legs = (0 until 19).count { c -> ModoSprite.isWhite(c, 15) }
        assertEquals(5, legs)
    }

    @Test fun bodyFillStaysInsideTheOutline() {
        val fill = ModoSprite.fillCells
        assertTrue(fill.isNotEmpty())
        // The flood fill must not leak out to the sprite border or into the legs area.
        assertTrue(fill.none { (c, r) -> c == 0 || r == 0 || c == 18 || r == 15 })
        assertTrue(fill.all { (_, r) -> r in 1..10 })
        assertFalse(fill.any { (c, r) -> ModoSprite.isWhite(c, r) })
        assertTrue(fill.contains(9 to 8))
        assertTrue(fill.contains(2 to 4)); assertTrue(fill.contains(16 to 2))
    }
}

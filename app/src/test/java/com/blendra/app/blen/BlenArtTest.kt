package com.blendra.app.blen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlenArtTest {
    @Test fun everyFormIsTheSameSizeAndUsesKnownCodes() {
        for (f in BlenForm.entries) {
            val rows = BlenArt.rows(f)
            assertEquals(f.name, BlenArt.ROWS, rows.size)
            for (line in rows) {
                assertEquals(f.name, BlenArt.COLUMNS, line.length)
                for (ch in line) assertTrue("$f '$ch'", ch == '.' || BlenArt.color(ch) != null)
            }
        }
    }

    @Test fun everyFormHasTwoThreeCellEyesAndFourLegs() {
        for (f in BlenForm.entries) {
            val eyes = BlenArt.cells(f, 'E')
            assertEquals(f.name, 6, eyes.size)
            assertEquals(f.name, setOf(8, 13), eyes.map { it.first }.toSet())
            // legs: the bottom row has four separate two-cell feet
            val bottom = BlenArt.rows(f)[BlenArt.ROWS - 2]
            assertEquals(f.name, 8, bottom.count { it == 'L' })
            assertEquals(f.name, 4, Regex("L+").findAll(bottom).count())
        }
    }

    @Test fun everyFormHasACreamTopAndABody() {
        for (f in BlenForm.entries) {
            assertTrue(f.name, BlenArt.cells(f, 'T').size >= 10)
            assertTrue(f.name, BlenArt.cells(f, 'B').size >= 40)
            // the cream top sits above the body
            assertTrue(f.name, BlenArt.cells(f, 'T').minOf { it.second } < BlenArt.cells(f, 'B').minOf { it.second })
            assertNotNull(BlenArt.color('T'))
        }
    }

    @Test fun eyesStayInsideTheBody() {
        for (f in BlenForm.entries) {
            val rows = BlenArt.rows(f)
            for ((c, r) in BlenArt.cells(f, 'E')) {
                assertTrue("$f eye at $c,$r has no body left of it", rows[r].substring(0, c).any { it != '.' && it != 'E' })
                assertTrue("$f eye at $c,$r has no body right of it", rows[r].substring(c + 1).any { it != '.' && it != 'E' })
            }
        }
    }
}

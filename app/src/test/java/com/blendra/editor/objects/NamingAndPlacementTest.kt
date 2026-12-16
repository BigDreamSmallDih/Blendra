package com.blendra.editor.objects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NamingAndPlacementTest {
    @Test fun namesAreBlenderStyleAndPerBase() {
        val g = NameGenerator()
        assertEquals("Cube", g.next("Cube"))
        assertEquals("Cube.001", g.next("Cube"))
        assertEquals("Sphere", g.next("Sphere"))
        assertEquals("Cube.002", g.next("Cube"))
    }

    @Test fun spawnPositionsAreDistinctAndOnGrid() {
        val seen = HashSet<Float>()
        for (i in 0 until 20) {
            val p = SpawnPlacement.positionFor(i)
            assertEquals(0.5f, p.y, 0f)
            assertEquals(0f, p.z, 0f)
            assertEquals("duplicate spawn x for index $i", true, seen.add(p.x))
        }
        assertEquals(0f, SpawnPlacement.positionFor(0).x, 0f)
        assertEquals(1.5f, SpawnPlacement.positionFor(1).x, 0f)
        assertEquals(-1.5f, SpawnPlacement.positionFor(2).x, 0f)
        assertNotEquals(SpawnPlacement.positionFor(3).x, SpawnPlacement.positionFor(4).x)
    }
}

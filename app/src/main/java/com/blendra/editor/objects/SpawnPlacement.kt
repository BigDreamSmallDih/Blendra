package com.blendra.editor.objects

import com.blendra.editor.transform.Vec3

/**
 * Where a new object is dropped so it does not overlap earlier ones:
 * the first at the origin, then alternating right/left along X, 1.5 units apart.
 * All primitives are 1 unit tall, so y = 0.5 rests them on the grid.
 */
object SpawnPlacement {
    const val SPACING = 1.5f

    fun positionFor(existingCount: Int): Vec3 {
        if (existingCount <= 0) return Vec3(0f, 0.5f, 0f)
        val slot = (existingCount + 1) / 2
        val side = if (existingCount % 2 == 1) 1f else -1f
        return Vec3(side * slot * SPACING, 0.5f, 0f)
    }
}

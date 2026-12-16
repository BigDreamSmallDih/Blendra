package com.blendra.app.render

import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.Scene as FilamentScene

/**
 * Ground grid on the XZ plane (y = 0): minor lines every unit, plus a red X
 * axis and a blue Z axis through the origin.
 */
class GroundGrid(engine: Engine, scene: FilamentScene, unlit: Material, halfSize: Int = 10) {

    private val meshes: List<LineMesh>

    init {
        val minor = ArrayList<Float>()
        val h = halfSize.toFloat()
        for (k in -halfSize..halfSize) {
            if (k == 0) continue
            val f = k.toFloat()
            minor += listOf(-h, 0f, f, h, 0f, f) // parallel to X
            minor += listOf(f, 0f, -h, f, 0f, h) // parallel to Z
        }
        val minorPositions = minor.toFloatArray()
        val minorIndices = ShortArray(minorPositions.size / 3) { it.toShort() }

        meshes = listOf(
            LineMesh(engine, scene, unlit, minorPositions, minorIndices, floatArrayOf(0.032f, 0.032f, 0.034f, 1f)),
            LineMesh(
                engine, scene, unlit,
                floatArrayOf(-h, 0f, 0f, h, 0f, 0f), shortArrayOf(0, 1),
                floatArrayOf(0.70f, 0.17f, 0.20f, 1f),
            ),
            LineMesh(
                engine, scene, unlit,
                floatArrayOf(0f, 0f, -h, 0f, 0f, h), shortArrayOf(0, 1),
                floatArrayOf(0.15f, 0.40f, 0.80f, 1f),
            ),
        )
    }

    var isVisible: Boolean = true
        set(value) {
            field = value
            meshes.forEach { it.isVisible = value }
        }

    fun destroy() = meshes.forEach { it.destroy() }
}

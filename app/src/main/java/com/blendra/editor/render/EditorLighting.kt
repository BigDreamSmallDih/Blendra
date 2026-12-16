package com.blendra.editor.render

import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Scene as FilamentScene
import kotlin.math.sqrt

/**
 * Editor lighting: a warm key light and a weak cool fill light (both
 * directional, no shadows) plus a constant ambient term supplied as a
 * 1-band spherical-harmonics [IndirectLight].
 *
 * Intensities are in lux for directional lights; Filament's default camera
 * exposure (f/16, 1/125 s, ISO 100) is assumed. They are starting values
 * that still need tuning on a real display.
 */
class EditorLighting(private val engine: Engine, private val scene: FilamentScene) {

    private val lights = IntArray(2)
    private val indirectLight: IndirectLight

    init {
        lights[0] = directional(
            color = floatArrayOf(1.0f, 0.96f, 0.90f), lux = 90_000f, direction = floatArrayOf(-0.45f, -1.0f, -0.60f),
        )
        lights[1] = directional(
            color = floatArrayOf(0.75f, 0.85f, 1.0f), lux = 20_000f, direction = floatArrayOf(0.60f, -0.35f, 0.70f),
        )
        indirectLight = IndirectLight.Builder()
            .irradiance(1, floatArrayOf(1f, 1f, 1f))
            .intensity(25_000f)
            .build(engine)
        scene.indirectLight = indirectLight
    }

    private fun directional(color: FloatArray, lux: Float, direction: FloatArray): Int {
        val len = sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2])
        val entity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(color[0], color[1], color[2])
            .intensity(lux)
            .direction(direction[0] / len, direction[1] / len, direction[2] / len)
            .castShadows(false)
            .build(engine, entity)
        scene.addEntity(entity)
        return entity
    }

    fun destroy() {
        scene.indirectLight = null
        engine.destroyIndirectLight(indirectLight)
        for (e in lights) {
            scene.removeEntity(e)
            engine.destroyEntity(e)
            EntityManager.get().destroy(e)
        }
    }
}

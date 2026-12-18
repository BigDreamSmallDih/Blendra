package com.blendra.app.render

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
    private val sky: SkyEnvironment?

    init {
        lights[0] = directional(
            color = floatArrayOf(1.0f, 0.96f, 0.90f), lux = 55_000f, direction = floatArrayOf(-0.45f, -1.0f, -0.60f),
            shadows = true,
        )
        lights[1] = directional(
            color = floatArrayOf(0.75f, 0.85f, 1.0f), lux = 14_000f, direction = floatArrayOf(0.60f, -0.35f, 0.70f),
        )
        // The procedural sky gives shading and metal reflections; fall back to flat ambient if it cannot be built.
        sky = SkyEnvironment.create(engine)
        indirectLight = sky?.light ?: IndirectLight.Builder()
            .irradiance(1, floatArrayOf(1f, 1f, 1f))
            .intensity(18_000f)
            .build(engine)
        scene.indirectLight = indirectLight
    }

    /** True when the procedural sky is active (false means the flat-ambient fallback). */
    val hasSky: Boolean get() = sky != null

    /** Soft shadows from the key light. Costs GPU time, so it can be turned off on weak devices. */
    var shadows: Boolean = true
        set(value) {
            field = value
            val lm = engine.lightManager
            lm.setShadowCaster(lm.getInstance(lights[0]), value)
        }

    private fun directional(color: FloatArray, lux: Float, direction: FloatArray, shadows: Boolean = false): Int {
        val len = sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2])
        val entity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(color[0], color[1], color[2])
            .intensity(lux)
            .direction(direction[0] / len, direction[1] / len, direction[2] / len)
            .castShadows(shadows)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 1024
                shadowCascades = 1
                shadowFar = 60f
            })
            .build(engine, entity)
        scene.addEntity(entity)
        return entity
    }

    fun destroy() {
        scene.indirectLight = null
        if (sky != null) sky.destroy() else engine.destroyIndirectLight(indirectLight)
        for (e in lights) {
            scene.removeEntity(e)
            engine.destroyEntity(e)
            EntityManager.get().destroy(e)
        }
    }
}

package com.blendra.app.render

import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Scene as FilamentScene
import kotlin.math.sqrt

/**
 * Editor lighting: a warm key light (soft shadows), a weak cool fill light and
 * an ambient term from the procedural sky (or a flat [IndirectLight] fallback).
 * Controlled through [LightingSettings] / [apply].
 *
 * Intensities are in lux for directional lights; Filament's default camera
 * exposure (f/16, 1/125 s, ISO 100) is assumed. They are starting values
 * that still need tuning on a real display.
 */
class EditorLighting(private val engine: Engine, private val scene: FilamentScene) {

    private val lights = IntArray(2)
    private val indirectLight: IndirectLight
    private val sky: SkyEnvironment?

    /** Ambient intensity at multiplier 1 (the sky's, or the flat fallback's). */
    private val baseAmbientLux: Float

    /** The settings currently applied; change them with [apply]. */
    var settings: LightingSettings = LightingSettings.DEFAULT
        private set

    init {
        val d = LightingSettings.DEFAULT_SUN_DIRECTION
        lights[0] = directional(
            color = floatArrayOf(1.0f, 0.96f, 0.90f), lux = KEY_LUX, direction = floatArrayOf(d.x, d.y, d.z),
            shadows = true,
        )
        lights[1] = directional(
            color = floatArrayOf(0.75f, 0.85f, 1.0f), lux = FILL_LUX, direction = floatArrayOf(0.60f, -0.35f, 0.70f),
        )
        // The procedural sky gives shading and metal reflections; fall back to flat ambient if it cannot be built.
        sky = SkyEnvironment.create(engine)
        baseAmbientLux = if (sky != null) SkyEnvironment.INTENSITY else FALLBACK_AMBIENT_LUX
        indirectLight = sky?.light ?: IndirectLight.Builder()
            .irradiance(1, floatArrayOf(1f, 1f, 1f))
            .intensity(FALLBACK_AMBIENT_LUX)
            .build(engine)
        scene.indirectLight = indirectLight
    }

    /** True when the procedural sky is active (false means the flat-ambient fallback). */
    val hasSky: Boolean get() = sky != null

    /**
     * Applies [newSettings]: the sun multiplier scales both directional lights,
     * the ambient multiplier scales the indirect (sky) light, and the sun
     * direction steers the key light (the fill stays put). Shadows cost GPU
     * time, so they can be turned off on weak devices.
     */
    fun apply(newSettings: LightingSettings) {
        settings = newSettings
        val lm = engine.lightManager
        val key = lm.getInstance(lights[0])
        val fill = lm.getInstance(lights[1])
        lm.setIntensity(key, KEY_LUX * newSettings.sunIntensity)
        lm.setIntensity(fill, FILL_LUX * newSettings.sunIntensity)
        val d = newSettings.sunDirection
        lm.setDirection(key, d.x, d.y, d.z)
        lm.setShadowCaster(key, newSettings.shadows)
        indirectLight.intensity = baseAmbientLux * newSettings.ambientIntensity
    }

    private companion object {
        const val KEY_LUX = 55_000f
        const val FILL_LUX = 14_000f
        const val FALLBACK_AMBIENT_LUX = 18_000f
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

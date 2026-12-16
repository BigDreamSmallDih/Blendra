package com.blendra.app.material

import com.google.android.filament.Engine
import com.google.android.filament.Material

/**
 * Owns the Filament materials used by the editor, created from precompiled
 * packages (see [MaterialCompiler] and docs/decisions/0003-runtime-materials.md).
 */
class MaterialLibrary(private val engine: Engine, binaries: MaterialBinaries) {

    /** Physically based lit material. Parameters: `baseColor` (float4), `roughness`, `metallic`. */
    val lit: Material = create(binaries.lit)

    /** Unlit single-colour material for lines (grid, axes, selection outline). Parameter: `color` (float4). */
    val unlit: Material = create(binaries.unlit)

    private fun create(payload: java.nio.ByteBuffer): Material {
        val buffer = payload.duplicate().also { it.rewind() }
        return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
    }

    /** Destroy every MaterialInstance created from these materials first. */
    fun destroy() {
        engine.destroyMaterial(lit)
        engine.destroyMaterial(unlit)
    }
}

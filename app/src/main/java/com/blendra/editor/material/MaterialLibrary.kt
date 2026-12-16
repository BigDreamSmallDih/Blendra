package com.blendra.editor.material

import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.filamat.MaterialBuilder

/**
 * Compiles and owns the Filament materials used by the editor.
 *
 * Materials are compiled at startup on the device with Filament's
 * `MaterialBuilder` (filamat-android) rather than precompiled with the `matc`
 * command-line tool, so the build needs no extra native tooling. See
 * docs/decisions/0003-runtime-materials.md for the trade-off.
 */
class MaterialLibrary(private val engine: Engine) {

    /** Physically based lit material. Parameters: `baseColor` (float4), `roughness`, `metallic`. */
    val lit: Material

    /** Unlit single-colour material for lines (grid, axes, selection outline). Parameter: `color` (float4). */
    val unlit: Material

    init {
        MaterialBuilder.init()
        try {
            lit = compile(
                MaterialBuilder()
                    .name("BlendraLit")
                    .shading(MaterialBuilder.Shading.LIT)
                    .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "baseColor")
                    .uniformParameter(MaterialBuilder.UniformType.FLOAT, "roughness")
                    .uniformParameter(MaterialBuilder.UniformType.FLOAT, "metallic")
                    .material(LIT_SHADER),
            )
            unlit = compile(
                MaterialBuilder()
                    .name("BlendraUnlit")
                    .shading(MaterialBuilder.Shading.UNLIT)
                    .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "color")
                    .material(UNLIT_SHADER),
            )
        } finally {
            MaterialBuilder.shutdown()
        }
    }

    private fun compile(builder: MaterialBuilder): Material {
        val pkg = builder
            .targetApi(MaterialBuilder.TargetApi.OPENGL)
            .platform(MaterialBuilder.Platform.MOBILE)
            .build(engine)
        check(pkg.isValid) { "Filament material failed to compile" }
        val buffer = pkg.buffer
        return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
    }

    /** Destroy every MaterialInstance created from these materials first. */
    fun destroy() {
        engine.destroyMaterial(lit)
        engine.destroyMaterial(unlit)
    }

    private companion object {
        const val LIT_SHADER = """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                material.baseColor = materialParams.baseColor;
                material.roughness = materialParams.roughness;
                material.metallic = materialParams.metallic;
            }
        """
        const val UNLIT_SHADER = """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                material.baseColor = materialParams.color;
            }
        """
    }
}

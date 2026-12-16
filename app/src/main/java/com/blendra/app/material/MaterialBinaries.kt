package com.blendra.app.material

import java.nio.ByteBuffer

/** Compiled Filament material packages (.filamat payloads), ready to be handed to `Material.Builder`. */
class MaterialBinaries(val lit: ByteBuffer, val unlit: ByteBuffer)

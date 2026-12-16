package com.blendra.editor.render

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Direct, native-order buffers: the only kind Filament accepts for vertex/index data. */
internal object BufferUtil {
    fun floats(data: FloatArray): ByteBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).also {
            it.asFloatBuffer().put(data)
        }

    fun shorts(data: ShortArray): ByteBuffer =
        ByteBuffer.allocateDirect(data.size * 2).order(ByteOrder.nativeOrder()).also {
            it.asShortBuffer().put(data)
        }
}

package com.blendra.app.material

import android.content.Context
import com.google.android.filament.filamat.MaterialBuilder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Produces the compiled material packages, from a disk cache when possible.
 *
 * Compiling shaders on the device is slow, so the result is cached in the app's
 * private files directory, keyed by a hash of shader + Filament version + options.
 * Only the first launch (or one after an update that changes a shader) compiles.
 *
 * [load] is blocking and independent of any Filament Engine (it uses the
 * builder without an engine), so call it from a background thread.
 */
object MaterialCompiler {

    /** [onProgress] receives 0..~66; the caller reports the remaining setup as 100. */
    fun load(context: Context, onProgress: (Int) -> Unit): MaterialBinaries {
        val dir = File(context.filesDir, "materials").apply { mkdirs() }
        val specs = listOf(MaterialSources.LIT, MaterialSources.UNLIT)
        val buffers = ArrayList<ByteBuffer>(specs.size)
        var initialized = false
        try {
            onProgress(0)
            specs.forEachIndexed { i, spec ->
                val file = File(dir, spec.cacheFileName())
                val buffer = readCache(file) ?: run {
                    if (!initialized) {
                        MaterialBuilder.init()
                        initialized = true
                    }
                    val bytes = compile(spec)
                    writeCache(file, bytes)
                    direct(bytes)
                }
                buffers += buffer
                onProgress((i + 1) * 100 / (specs.size + 1))
            }
        } finally {
            if (initialized) MaterialBuilder.shutdown()
        }
        deleteStale(dir, keep = specs.map { it.cacheFileName() }.toSet())
        return MaterialBinaries(buffers[0], buffers[1])
    }

    private fun compile(spec: MaterialSpec): ByteArray {
        val pkg = spec.newBuilder()
            .targetApi(MaterialBuilder.TargetApi.OPENGL)
            .platform(MaterialBuilder.Platform.MOBILE)
            // Skip the slow SPIR-V optimiser; the GPU driver optimises the GLSL anyway.
            .optimization(MaterialBuilder.Optimization.PREPROCESSOR)
            .build()
        check(pkg.isValid) { "Filament material '${spec.name}' failed to compile" }
        val src = pkg.buffer.duplicate()
        return ByteArray(src.remaining()).also { src.get(it) }
    }

    private fun readCache(file: File): ByteBuffer? = try {
        if (file.isFile && file.length() > 0) direct(file.readBytes()) else null
    } catch (e: java.io.IOException) {
        null
    }

    /** Writes via a temp file so an interrupted write never leaves a truncated cache entry. */
    private fun writeCache(file: File, bytes: ByteArray) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: java.io.IOException) {
            // A missing cache only costs time on the next launch.
        }
    }

    private fun deleteStale(dir: File, keep: Set<String>) {
        dir.listFiles()?.forEach { if (it.name !in keep) it.delete() }
    }

    private fun direct(bytes: ByteArray): ByteBuffer =
        ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).also {
            it.put(bytes)
            it.flip()
        }
}

package com.blendra.app.storage

import android.os.Handler
import android.os.Looper
import java.io.File

/**
 * Keeps a copy of the scene in the app's private storage so it survives the app being closed, killed by
 * Android or recreated. Changes are written 1.5 s after the last edit; [flush] writes immediately (call it
 * when the app goes to the background).
 */
class Autosave(private val file: File, private val snapshot: () -> String?) {
    private val handler = Handler(Looper.getMainLooper())
    private val write = Runnable { flush() }

    fun schedule() {
        handler.removeCallbacks(write)
        handler.postDelayed(write, DELAY_MS)
    }

    fun flush() {
        handler.removeCallbacks(write)
        val text = snapshot() ?: return
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }

    /** The last saved scene, or null when there is none (or it cannot be read). */
    fun read(): String? = runCatching {
        if (file.isFile && file.length() <= ProjectFile.MAX_BYTES) file.readText() else null
    }.getOrNull()

    fun cancel() = handler.removeCallbacks(write)

    private companion object {
        const val DELAY_MS = 1_500L
    }
}

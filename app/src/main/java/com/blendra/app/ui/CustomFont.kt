package com.blendra.app.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import java.io.File

/** The font the interface uses: the user's own imported font when there is one, else the built-in [AppFont]. */
object FontState {
    var custom: FontFamily? by mutableStateOf(null)
        private set

    fun set(family: FontFamily?) { custom = family }
}

/**
 * Lets people use a font they already own (for example Google Sans) without it being shipped in the app or the
 * repository: they pick the .ttf/.otf files, which are copied to the app's private storage.
 */
class FontStore(private val context: Context) {
    enum class Role(val weight: FontWeight) {
        REGULAR(FontWeight.Normal), MEDIUM(FontWeight.Medium), SEMIBOLD(FontWeight.SemiBold), BOLD(FontWeight.Bold)
    }

    private val dir get() = File(context.filesDir, "fonts")

    /** Copies the chosen files; returns how many were accepted. Files that are not fonts are skipped. */
    fun import(uris: List<Uri>): Int {
        dir.mkdirs()
        var accepted = 0
        for (uri in uris.take(8)) {
            val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment.orEmpty()
            val bytes = try {
                context.contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_BYTES) }
            } catch (e: java.io.IOException) { null } ?: continue
            if (!looksLikeFont(bytes)) continue
            File(dir, roleFor(name).name.lowercase() + ".ttf").writeBytes(bytes)
            accepted++
        }
        return accepted
    }

    fun load(): FontFamily? {
        val files = Role.entries.mapNotNull { r -> File(dir, r.name.lowercase() + ".ttf").takeIf { it.isFile && it.length() > 0 }?.let { r to it } }
        if (files.isEmpty()) return null
        return try {
            val fonts = files.map { (r, f) -> Font(f, r.weight) }.toMutableList()
            // With only a bold or medium file, still give the regular weight something to draw.
            if (files.none { it.first == Role.REGULAR }) fonts.add(Font(files.first().second, FontWeight.Normal))
            FontFamily(fonts)
        } catch (e: Exception) { null }
    }

    fun clear() { dir.deleteRecursively() }

    companion object {
        const val MAX_BYTES = 8 * 1024 * 1024

        /** Which weight a font file is for, judged from its file name. */
        fun roleFor(fileName: String): Role {
            val n = fileName.lowercase().replace("-", "").replace("_", "").replace(" ", "")
            return when {
                "semibold" in n -> Role.SEMIBOLD
                "bold" in n -> Role.BOLD
                "medium" in n -> Role.MEDIUM
                else -> Role.REGULAR
            }
        }

        /** TrueType (0x00010000 or "true") and OpenType/CFF ("OTTO") files only. */
        fun looksLikeFont(b: ByteArray): Boolean {
            if (b.size < 12 || b.size > MAX_BYTES) return false
            val tag = String(b, 0, 4, Charsets.ISO_8859_1)
            return tag == "OTTO" || tag == "true" || (b[0].toInt() == 0 && b[1].toInt() == 1 && b[2].toInt() == 0 && b[3].toInt() == 0)
        }

        private fun readLimited(input: java.io.InputStream, max: Int): ByteArray? {
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (out.size() + n > max) return null
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }
}

package com.blendra.app.storage

import java.io.File
import java.util.UUID

/**
 * The local project library behind Home > Recent: one entry per project the user created, opened or
 * edited, newest first, so work is never lost when a new project replaces the autosave.
 *
 * Each entry is two files in [dir] (the app's private `filesDir/projects`):
 * - `<id>.blendra.json` — the project itself, in the plain [ProjectFile] format, so it stays
 *   compatible with File > Open/Save and the autosave.
 * - `<id>.meta.json` — a small sidecar `{"name":...,"objects":n,"modified":millis}` so listing the
 *   library does not have to parse every project. If the sidecar is missing or corrupt the entry is
 *   still listed, with the object count decoded from the project and the file's modification time.
 *
 * At most [MAX_ENTRIES] entries are kept; creating a new one prunes the oldest. Ids are generated
 * here and validated against [isValidId] before any file is touched, so a crafted id can never
 * point outside [dir].
 *
 * Pure JVM (no Android types) so the logic is unit-testable: pass any directory, and optionally a
 * fake clock / id generator.
 */
class ProjectLibrary(
    private val dir: File,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { "p" + UUID.randomUUID().toString().replace("-", "").take(20) },
) {
    /** One Recent entry. [modified] is epoch millis of the last save. */
    data class Entry(val id: String, val name: String, val objects: Int, val modified: Long)

    /**
     * All entries, newest first, never throwing on bad files. Oversized projects and entries whose
     * project no longer decodes (and has no usable sidecar) are skipped; an entry with a valid
     * sidecar is listed even if its project is corrupt, so it can still be deleted from Home.
     */
    fun list(): List<Entry> {
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles() ?: return emptyList()
        return files.mapNotNull { f ->
            val id = entryIdOf(f) ?: return@mapNotNull null
            if (f.length() !in 1..ProjectFile.MAX_BYTES.toLong()) return@mapNotNull null
            readMeta(id) ?: decodeFallback(id, f)
        }.sortedWith(compareByDescending<Entry> { it.modified }.thenByDescending { it.id })
    }

    /** The project JSON of entry [id], or null when it is missing, oversized or the id is invalid. */
    fun read(id: String): String? {
        if (!isValidId(id)) return null
        val f = projectFile(id)
        return runCatching {
            if (f.isFile && f.length() <= ProjectFile.MAX_BYTES) f.readText() else null
        }.getOrNull()
    }

    /**
     * Saves [projectJson] as entry [id] when that entry still exists, otherwise as a new entry named
     * [name]. This is the editor's autosave path: one call covers create, update and "the entry was
     * deleted or pruned meanwhile". Returns the stored entry, or null when the JSON is not a valid
     * project or is larger than [ProjectFile.MAX_BYTES] (nothing is written then).
     */
    fun save(id: String?, name: String, projectJson: String): Entry? =
        if (id != null && isValidId(id) && projectFile(id).isFile) update(id, projectJson, name)
        else create(name, projectJson)

    /**
     * Stores [projectJson] as a new entry. When another entry already uses [name], a numeric suffix
     * is added ("Untitled project", "Untitled project 2", ...) so entries stay distinguishable.
     * Prunes the oldest entries beyond [MAX_ENTRIES], never the one just created.
     */
    fun create(name: String, projectJson: String): Entry? {
        val objects = validate(projectJson) ?: return null
        if (!ensureDir()) return null
        var id = newId()
        var attempts = 0
        while ((!isValidId(id) || projectFile(id).exists()) && attempts++ < 10) id = newId()
        if (!isValidId(id) || projectFile(id).exists()) return null
        val entry = Entry(id, uniqueName(sanitizeName(name)), objects, now())
        if (!writeEntry(entry, projectJson)) return null
        prune(keepId = id)
        return entry
    }

    /**
     * Overwrites entry [id] with [projectJson] and bumps its modification time, so it moves to the
     * top of Recent. A null or blank [name] keeps the stored name. Returns null when the entry does
     * not exist or the JSON is invalid/oversized (the stored entry is left untouched then).
     */
    fun update(id: String, projectJson: String, name: String? = null): Entry? {
        if (!isValidId(id) || !projectFile(id).isFile) return null
        val objects = validate(projectJson) ?: return null
        val kept = name?.takeIf { it.isNotBlank() }?.let { sanitizeName(it) }
            ?: readMeta(id)?.name ?: DEFAULT_NAME
        val entry = Entry(id, kept, objects, now())
        return if (writeEntry(entry, projectJson)) entry else null
    }

    /**
     * Removes entry [id] (project + sidecar). Only files directly inside the library directory can
     * be removed: the id must match [isValidId] and the resolved path is checked against [dir].
     * Returns true when something was actually removed.
     */
    fun delete(id: String): Boolean {
        if (!isValidId(id)) return false
        val project = projectFile(id)
        val parent = runCatching { project.canonicalFile.parentFile }.getOrNull()
        val root = runCatching { dir.canonicalFile }.getOrNull()
        if (parent == null || root == null || parent != root) return false
        var removed = runCatching { project.delete() }.getOrDefault(false)
        removed = runCatching { metaFile(id).delete() }.getOrDefault(false) || removed
        // Leftovers of an interrupted atomic write for this entry.
        runCatching { File(dir, project.name + ".tmp").delete() }
        runCatching { File(dir, metaFile(id).name + ".tmp").delete() }
        return removed
    }

    /** Deletes the oldest entries until at most [MAX_ENTRIES] remain, never deleting [keepId]. */
    private fun prune(keepId: String?) {
        if (!dir.isDirectory) return
        val files = (dir.listFiles() ?: return).mapNotNull { f ->
            val id = entryIdOf(f) ?: return@mapNotNull null
            id to (readMeta(id)?.modified ?: f.lastModified())
        }
        var excess = files.size - MAX_ENTRIES
        if (excess <= 0) return
        for ((id, _) in files.sortedWith(compareBy<Pair<String, Long>> { it.second }.thenBy { it.first })) {
            if (excess <= 0) break
            if (id == keepId) continue
            if (delete(id)) excess--
        }
    }

    /** Object count of a valid project within the size limit, or null when it must not be stored. */
    private fun validate(projectJson: String): Int? {
        if (projectJson.length > ProjectFile.MAX_BYTES) return null
        if (projectJson.toByteArray(Charsets.UTF_8).size > ProjectFile.MAX_BYTES) return null
        return runCatching { ProjectFile.decode(projectJson).size }.getOrNull()
    }

    private fun writeEntry(entry: Entry, projectJson: String): Boolean {
        if (!writeAtomically(projectFile(entry.id), projectJson.toByteArray(Charsets.UTF_8))) return false
        // The sidecar is best-effort: without it the entry still lists via the decode fallback.
        writeAtomically(metaFile(entry.id), encodeMeta(entry).toByteArray(Charsets.UTF_8))
        return true
    }

    private fun writeAtomically(file: File, bytes: ByteArray): Boolean = runCatching {
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        } else {
            true
        }
    }.getOrDefault(false)

    private fun ensureDir(): Boolean = dir.isDirectory || runCatching { dir.mkdirs() }.getOrDefault(false)

    private fun projectFile(id: String) = File(dir, id + PROJECT_SUFFIX)
    private fun metaFile(id: String) = File(dir, id + META_SUFFIX)

    /** The entry id of a project file in [dir], or null for sidecars, temp files and foreign files. */
    private fun entryIdOf(file: File): String? {
        if (!file.isFile || !file.name.endsWith(PROJECT_SUFFIX)) return null
        val id = file.name.removeSuffix(PROJECT_SUFFIX)
        return if (isValidId(id)) id else null
    }

    private fun uniqueName(base: String): String {
        val taken = list().mapTo(HashSet()) { it.name }
        if (base !in taken) return base
        var n = 2
        while ("$base $n" in taken) n++
        return "$base $n"
    }

    private fun encodeMeta(e: Entry): String =
        "{\"name\":${Json.quote(e.name)},\"objects\":${e.objects},\"modified\":${e.modified}}"

    private fun readMeta(id: String): Entry? {
        val f = metaFile(id)
        val text = runCatching {
            if (f.isFile && f.length() <= MAX_META_BYTES) f.readText() else null
        }.getOrNull() ?: return null
        val map = runCatching { Json.parse(text) as? Map<*, *> }.getOrNull() ?: return null
        val name = (map["name"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val objects = (map["objects"] as? Double)?.takeIf { it >= 0 && it == Math.floor(it) } ?: return null
        val modified = (map["modified"] as? Double)?.takeIf { it > 0 } ?: return null
        return Entry(id, sanitizeName(name), objects.toInt(), modified.toLong())
    }

    /** Listing fallback when the sidecar is gone: count objects from the project itself. */
    private fun decodeFallback(id: String, file: File): Entry? {
        val objects = runCatching { ProjectFile.decode(file.readText()).size }.getOrNull() ?: return null
        return Entry(id, DEFAULT_NAME, objects, file.lastModified())
    }

    companion object {
        /** Recent keeps at most this many projects; older ones are pruned on create. */
        const val MAX_ENTRIES = 30

        /** Name used when none was given (or the sidecar naming it was lost). */
        const val DEFAULT_NAME = "Untitled"

        private const val PROJECT_SUFFIX = ".blendra.json"
        private const val META_SUFFIX = ".meta.json"
        private const val MAX_META_BYTES = 16 * 1024
        private const val MAX_NAME_LENGTH = 80
        private val ID_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,63}")

        /** True for ids this library could have generated; rejects path separators and traversal. */
        fun isValidId(id: String): Boolean = ID_PATTERN.matches(id)

        /** Trims, strips control characters and caps the length; blank becomes [DEFAULT_NAME]. */
        fun sanitizeName(name: String): String {
            val clean = name.filter { !it.isISOControl() }.trim().take(MAX_NAME_LENGTH).trim()
            return clean.ifBlank { DEFAULT_NAME }
        }
    }
}

/**
 * Remembers which library entry the autosave ("Last session") belongs to, as a tiny two-line file
 * next to the autosave: entry id, then entry name. Continue uses it to keep editing the same Recent
 * entry instead of forking a duplicate, and Home uses it to avoid showing the same project twice
 * (once as "Last session", once as the top Recent entry).
 */
class CurrentProjectRef(private val file: File) {

    /** The (id, name) of the autosave's library entry, or null when there is none recorded. */
    fun read(): Pair<String, String>? = runCatching {
        if (!file.isFile || file.length() > MAX_BYTES) return null
        val lines = file.readText().lines()
        val id = lines.getOrNull(0)?.trim().orEmpty()
        if (!ProjectLibrary.isValidId(id)) return null
        id to ProjectLibrary.sanitizeName(lines.getOrNull(1).orEmpty())
    }.getOrNull()

    fun write(id: String, name: String) {
        if (!ProjectLibrary.isValidId(id)) return
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(id + "\n" + ProjectLibrary.sanitizeName(name) + "\n")
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
    }

    fun clear() {
        runCatching { file.delete() }
    }

    private companion object {
        const val MAX_BYTES = 4 * 1024
    }
}

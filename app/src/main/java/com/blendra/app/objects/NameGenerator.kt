package com.blendra.app.objects

/** Blender-style unique names: "Cube", "Cube.001", "Cube.002", ... */
class NameGenerator {
    private val counts = HashMap<String, Int>()

    fun next(base: String): String {
        val n = counts.getOrDefault(base, 0)
        counts[base] = n + 1
        return if (n == 0) base else "%s.%03d".format(base, n)
    }

    /** Makes sure later names do not collide with [name] (used when a project is loaded). */
    fun reserve(name: String) {
        val dot = name.lastIndexOf('.')
        val suffix = if (dot > 0) name.substring(dot + 1).takeIf { it.length == 3 }?.toIntOrNull() else null
        if (suffix != null) {
            val base = name.substring(0, dot)
            counts[base] = maxOf(counts.getOrDefault(base, 0), suffix + 1)
        } else {
            counts[name] = maxOf(counts.getOrDefault(name, 0), 1)
        }
    }

    fun clear() = counts.clear()
}

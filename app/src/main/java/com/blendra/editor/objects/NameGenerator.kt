package com.blendra.editor.objects

/** Blender-style unique names: "Cube", "Cube.001", "Cube.002", ... */
class NameGenerator {
    private val counts = HashMap<String, Int>()

    fun next(base: String): String {
        val n = counts.getOrDefault(base, 0)
        counts[base] = n + 1
        return if (n == 0) base else "%s.%03d".format(base, n)
    }
}

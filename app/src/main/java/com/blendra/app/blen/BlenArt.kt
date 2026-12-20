package com.blendra.app.blen

import kotlin.math.sqrt

/** The four bodies Blen can wear. [CUBE] is his normal look. */
enum class BlenForm { CUBE, SPHERE, CYLINDER, CONE }

/**
 * Blen, the Blendra mascot, as pixel art: a small solid shape with a cream top, two dark eyes and four legs.
 * Every form is drawn on the same [COLUMNS] x [ROWS] grid so he can swap bodies without jumping.
 * Cell codes: T cream top, B body, S shaded edge, E eye, D leg (dark top), L leg.
 */
object BlenArt {
    const val COLUMNS = 22
    const val ROWS = 24
    private const val BODY_BOTTOM = 18 // last row of the body; legs hang below and overlap it by one row

    private val legColumns = intArrayOf(3, 8, 13, 18)

    /** Grid of cell codes ('.' = empty) for a form. Built once per form. */
    fun rows(form: BlenForm): List<String> = cache.getOrPut(form) { build(form) }

    private val cache = HashMap<BlenForm, List<String>>()

    private fun build(form: BlenForm): List<String> {
        val g = Array(ROWS) { CharArray(COLUMNS) { '.' } }
        // legs first, so the body covers their top row
        for (lc in legColumns) for (r in BODY_BOTTOM until ROWS - 1) for (dc in 0..1) {
            g[r][lc + dc] = if (r < BODY_BOTTOM + 2) 'D' else 'L'
        }
        when (form) {
            BlenForm.CUBE -> box(g, 1, 20, 3, BODY_BOTTOM, capRows = 5, domed = true, edgeLeft = true)
            BlenForm.CYLINDER -> box(g, 2, 19, 2, BODY_BOTTOM, capRows = 5, domed = true, edgeLeft = false)
            BlenForm.SPHERE -> sphere(g)
            BlenForm.CONE -> cone(g)
        }
        // eyes: two bars, three cells high
        val eyeRow = when (form) { BlenForm.CONE -> 12; BlenForm.SPHERE -> 9; else -> 10 }
        for (ec in intArrayOf(8, 13)) for (r in eyeRow until eyeRow + 3) g[r][ec] = 'E'
        return g.map { String(it) }
    }

    private fun box(g: Array<CharArray>, left: Int, right: Int, top: Int, bottom: Int, capRows: Int, domed: Boolean, edgeLeft: Boolean) {
        for (r in top..bottom) for (c in left..right) {
            val cap = r < top + capRows
            val inset = if (domed && cap) (top + capRows - 1 - r).coerceAtMost(3) else 0
            if (c < left + inset || c > right - inset) continue
            val edge = (edgeLeft && c == left) || c == right
            g[r][c] = when {
                cap -> 'T'
                edge -> 'S'
                else -> 'B'
            }
        }
    }

    private fun sphere(g: Array<CharArray>) {
        val cx = (COLUMNS - 1) / 2f
        val cy = 10.5f
        val radius = 10f
        for (r in 0 until ROWS) for (c in 0 until COLUMNS) {
            val dx = c - cx; val dy = r - cy
            val d = sqrt(dx * dx + dy * dy)
            if (d > radius) continue
            val rim = d > radius - 1.8f
            g[r][c] = when {
                rim && dx + dy < -radius * 0.45f -> 'T'
                dy < -radius * 0.78f -> 'T'
                rim && dx + dy > radius * 0.2f -> 'S'
                else -> 'B'
            }
        }
    }

    private fun cone(g: Array<CharArray>) {
        val top = 1
        val bottom = BODY_BOTTOM
        for (r in top..bottom) {
            val half = 1 + (r - top) * 9.5f / (bottom - top)
            val from = Math.round((COLUMNS - 1) / 2f - half)
            val to = Math.round((COLUMNS - 1) / 2f + half)
            for (c in from..to) {
                g[r][c] = when {
                    r < top + 6 -> 'T'
                    c == to || c == to - 1 && r > top + 8 -> 'S'
                    else -> 'B'
                }
            }
        }
    }

    /** Cells of one code, as (column, row) pairs. */
    fun cells(form: BlenForm, code: Char): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        rows(form).forEachIndexed { r, line -> line.forEachIndexed { c, ch -> if (ch == code) out.add(c to r) } }
        return out
    }

    /** ARGB colour of a cell code, or null for an empty cell. */
    fun color(code: Char): Long? = when (code) {
        'T' -> 0xFFF4E7D3
        'B' -> 0xFFCB6A44
        'S' -> 0xFFE9A04E
        'E' -> 0xFF2B1D1A
        'D' -> 0xFFA24E34
        'L' -> 0xFFE9A04E
        else -> null
    }
}

package com.blendra.app.blen

/**
 * Blen, the Blendra mascot: a white blob drawn as pixel art (19 x 16 cells).
 * `#` = white outline, eyes and legs. The inside is filled by [fillCells] so the sprite stays readable on
 * top of the 3D view.
 */
object BlenSprite {
    val rows: List<String> = listOf(
        ".##############....",
        ".#............####.",
        ".#...............#.",
        "##...#......#....##",
        "#....#......#....##",
        "#....#......#.....#",
        "#....#......#.....#",
        "#.................#",
        "#.................#",
        "#.................#",
        "#.................#",
        ".#################.",
        ".#...#...#...#...#.",
        ".#...#...#...#...#.",
        ".#...#...#...#...#.",
        ".#...#...#...#...#.",
    )

    val columns: Int = rows[0].length
    val height: Int = rows.size

    fun isWhite(col: Int, row: Int): Boolean = rows.getOrNull(row)?.getOrNull(col) == '#'

    /** Cells that are inside the body outline (found by flood fill from the middle of the body). */
    val fillCells: Set<Pair<Int, Int>> by lazy {
        val seen = HashSet<Pair<Int, Int>>()
        val todo = ArrayDeque<Pair<Int, Int>>()
        todo.add(9 to 8)
        while (todo.isNotEmpty()) {
            val (c, r) = todo.removeLast()
            if (c !in 0 until columns || r !in 0 until height || isWhite(c, r) || !seen.add(c to r)) continue
            todo.add(c + 1 to r); todo.add(c - 1 to r); todo.add(c to r + 1); todo.add(c to r - 1)
        }
        seen
    }
}

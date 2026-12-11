package com.ken1dot.spartanlauncher

import kotlin.math.min

/**
 * Spartan's normalized dimensions for three Metro tile classes.
 *
 * Kvadrant owns tile rendering; this adapter keeps tile bounds aligned to the launcher's
 * six-unit home grid and size persistence.
 */
internal enum class TileClass(val columns: Int, val rows: Int) {
    Small(1, 1),
    Medium(2, 2),
    Wide(4, 2),
}

internal data class TileGridPlacement(
    val row: Int,
    val column: Int,
    val columns: Int,
    val rows: Int,
)

/** Deterministic first-fit packing; positions stay stable until the ordered sizes change. */
internal fun calculateTileGridPlacements(
    sizes: List<TileClass>,
    columns: Int = 6,
): List<TileGridPlacement> {
    require(columns > 0)
    require(sizes.all { it.columns <= columns })

    val occupied = mutableListOf<MutableList<Boolean>>()
    return sizes.map { tile ->
        var row = 0
        var column: Int
        while (true) {
            column = 0
            var found = false
            while (column + tile.columns <= columns) {
                while (occupied.size < row + tile.rows) {
                    occupied += MutableList(columns) { false }
                }
                val free = (row until row + tile.rows).all { r ->
                    (column until column + tile.columns).all { c -> !occupied[r][c] }
                }
                if (free) {
                    found = true
                    break
                }
                column++
            }
            if (found) break
            row++
        }
        for (r in row until row + tile.rows) {
            for (c in column until column + tile.columns) occupied[r][c] = true
        }
        TileGridPlacement(row, column, tile.columns, tile.rows)
    }
}

/** Cell width matching the six-column launcher grid with bounded gap use. */
internal fun tileGridCellWidth(availableWidth: Int, columns: Int = 6, gapPx: Int): Int {
    require(columns > 0)
    require(gapPx >= 0)
    val rawCell = (availableWidth - gapPx * (columns - 1)) / columns
    return min(rawCell, availableWidth / columns).coerceAtLeast(1)
}

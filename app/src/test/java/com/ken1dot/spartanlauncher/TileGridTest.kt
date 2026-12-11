package com.ken1dot.spartanlauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TileGridTest {
    @Test
    fun firstFitPackingKeepsSmallAndMediumTilesOnFirstAvailableCells() {
        val placements = calculateTileGridPlacements(
            listOf(TileClass.Medium, TileClass.Small, TileClass.Wide, TileClass.Small),
            columns = 6,
        )

        assertEquals(
            listOf(
                TileGridPlacement(row = 0, column = 0, columns = 2, rows = 2),
                TileGridPlacement(row = 0, column = 2, columns = 1, rows = 1),
                TileGridPlacement(row = 0, column = 3, columns = 4, rows = 2),
                TileGridPlacement(row = 1, column = 2, columns = 1, rows = 1),
            ),
            placements,
        )
    }

    @Test
    fun wideTilesFitInFourColumnKvadrantWidthGrid() {
        assertEquals(
            listOf(TileGridPlacement(row = 0, column = 0, columns = 4, rows = 2)),
            calculateTileGridPlacements(listOf(TileClass.Wide), columns = 4),
        )
    }

    @Test
    fun cellWidthAccountsForInterCellGaps() {
        assertEquals(58, tileGridCellWidth(380, columns = 6, gapPx = 4))
        assertTrue(calculateTileGridPlacements(
            listOf(TileClass.Medium, TileClass.Small, TileClass.Wide, TileClass.Small),
            columns = 6,
        ).all { placement ->
            placement.column >= 0 && placement.column + placement.columns <= 6 && placement.row >= 0
        })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTileWiderThanItsGrid() {
        calculateTileGridPlacements(listOf(TileClass.Wide), columns = 3)
    }
}

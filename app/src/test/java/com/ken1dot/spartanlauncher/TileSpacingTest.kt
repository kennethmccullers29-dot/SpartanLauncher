package com.ken1dot.spartanlauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TileSpacingTest {
    // SM-S926U: 1080 px wide at 2.625 px/dp.
    private fun cellFor(spacing: TileSpacing): Pair<Int, Int> {
        val density = 2.625f
        val available = 1080 - (2 * spacing.sideDp * density).toInt()
        val gap = (spacing.gapDp * density).toInt()
        return tileGridCellWidth(available, 6, gap) to available
    }

    @Test
    fun windows10MobileKeepsTheCurrentGrid() {
        val (cell, available) = cellFor(TileSpacing.Windows10Mobile)
        assertEquals(164, cell)
        assertTrue(cell * 6 + 10 * 5 <= available)
    }

    @Test
    fun windowsPhone81HasSmallerCellsThatStillFit() {
        val (cell, available) = cellFor(TileSpacing.WindowsPhone81)
        assertEquals(149, cell)
        assertTrue(cell * 6 + 18 * 5 <= available)
        assertTrue(cell < cellFor(TileSpacing.Windows10Mobile).first)
    }
}

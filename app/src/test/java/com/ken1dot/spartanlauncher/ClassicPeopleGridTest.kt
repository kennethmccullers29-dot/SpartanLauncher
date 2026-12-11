package com.ken1dot.spartanlauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class ClassicPeopleGridTest {
    @Test
    fun smallTileKeepsTwoByTwoMosaic() {
        assertEquals(2 to 2, classicPeopleGrid(52f, 52f))
    }

    @Test
    fun mediumTileKeepsThreeByThreeMosaic() {
        assertEquals(3 to 3, classicPeopleGrid(114f, 114f))
    }

    @Test
    fun wideTileKeepsSixByThreeMosaic() {
        assertEquals(6 to 3, classicPeopleGrid(240f, 114f))
    }

    @Test
    fun largeTileKeepsSixBySixMosaic() {
        assertEquals(6 to 6, classicPeopleGrid(240f, 240f))
    }
}

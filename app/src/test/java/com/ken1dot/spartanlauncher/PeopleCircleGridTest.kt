package com.ken1dot.spartanlauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleCircleGridTest {
    @Test
    fun smallTileIsOneCircle() {
        assertEquals(1 to 1, peopleCircleGrid(52f, 52f))
    }

    @Test
    fun mediumTileIsThreeByThree() {
        assertEquals(3 to 3, peopleCircleGrid(114f, 114f))
    }

    @Test
    fun wideTileIsThreeRowsOfFive() {
        // 15 faces on wide, per the W10 People tile guidance the helper follows.
        assertEquals(5 to 3, peopleCircleGrid(240f, 114f))
    }

    @Test
    fun largeTileIsFourRowsOfFive() {
        // 20 faces on large.
        assertEquals(5 to 4, peopleCircleGrid(240f, 240f))
    }

    @Test
    fun initialsUseFirstTwoWords() {
        assertEquals("MM", peopleInitials("Mom  Mendez Jr"))
        assertEquals("K", peopleInitials("kim"))
        assertEquals("", peopleInitials(" "))
    }
}

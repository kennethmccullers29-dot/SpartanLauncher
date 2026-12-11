package com.ken1dot.spartanlauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class AppListSnapshotTest {
    @Test
    fun roundTripsEntriesAndFlags() {
        val entries = listOf(
            AppSnapshotEntry("a.b", "a.b.Main", "Alpha", 10L, 20L, isSystemApp = true, canUninstall = false, isDefaultDialer = true),
            AppSnapshotEntry("c.d", "c.d.Main", "Beta", 0L, 5L, isSystemApp = false, canUninstall = true, isDefaultDialer = false)
        )
        assertEquals(entries, decodeAppSnapshot(encodeAppSnapshot(entries)))
    }

    @Test
    fun labelBreaksBecomeSpaces() {
        val e = AppSnapshotEntry("p", "p.A", "Two\tWords\nHere", 1L, 2L, false, false, false)
        assertEquals("Two Words Here", decodeAppSnapshot(encodeAppSnapshot(listOf(e))).single().label)
    }

    @Test
    fun malformedLinesAreSkipped() {
        assertEquals(1, decodeAppSnapshot("bad line\np\tp.A\tApp\t1\t2\t0\n\t\t\t\t\t").size)
    }
}

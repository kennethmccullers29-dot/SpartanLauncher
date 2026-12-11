package com.ken1dot.spartanlauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ClassicPeopleSchedulerTest {
    private fun scheduler(seed: Int, cols: Int = 6, rows: Int = 3, photos: Int = 20) =
        ClassicPeopleScheduler(cols, rows, photos, Random(seed))

    @Test
    fun blockIsFourSeparatelyTimedQuadrantsOfOnePhoto() {
        repeat(50) { seed ->
            val s = scheduler(seed)
            s.seedStatic()
            // run until a contacts batch creates a block
            var batch: ClassicPeopleBatch
            do batch = s.nextBatch() while (batch.items.none { it.face is PeopleFace.Quadrant })
            val quads = batch.items.filter { it.face is PeopleFace.Quadrant }
            assertEquals(4, quads.size)
            assertEquals(1, quads.map { (it.face as PeopleFace.Quadrant).photo }.distinct().size)
            assertEquals(setOf(0, 1, 2, 3), quads.map { (it.face as PeopleFace.Quadrant).quadrant }.toSet())
            val tl = quads.single { (it.face as PeopleFace.Quadrant).quadrant == 0 }.index
            assertEquals(setOf(tl, tl + 1, tl + 6, tl + 7), quads.map { it.index }.toSet())
            // never all at once: each quadrant starts at least minQuadrantGap after the previous one
            val offsets = quads.map { it.offset }.sorted()
            offsets.zipWithNext().forEach { (a, b) -> assertTrue(b - a >= s.minQuadrantGap) }
        }
    }

    @Test
    fun onlyOneBlockPerContactsPhase() {
        val s = scheduler(7)
        repeat(400) {
            s.nextBatch()
            val quadrantPhotos = s.faces.filterIsInstance<PeopleFace.Quadrant>().map { it.photo }.distinct()
            assertTrue("two blocks at once", quadrantPhotos.size <= 1)
        }
    }

    @Test
    fun cycleReturnsToColorsAndClearsEveryPhoto() {
        val s = scheduler(3)
        val phases = mutableListOf<ClassicPeoplePhase>()
        repeat(300) { phases += s.phase; s.nextBatch() }
        // Colors → Contacts → Clearing → Colors happened more than once
        val starts = phases.zipWithNext().count { (a, b) -> a == ClassicPeoplePhase.Clearing && b == ClassicPeoplePhase.Colors }
        assertTrue("clearing never finished", starts >= 2)
        // whenever Colors begins, no photo is left on the grid
        repeat(300) {
            if (s.phase == ClassicPeoplePhase.Colors) assertTrue(s.faces.all { it is PeopleFace.Shade })
            s.nextBatch()
        }
    }

    @Test
    fun offsetsAreCumulativeAndNextBatchWaitsForTheLastFlip() {
        val s = scheduler(11)
        repeat(30) {
            val b = s.nextBatch()
            if (b.items.isEmpty()) return@repeat
            val last = b.items.maxOf { it.offset }
            assertTrue(b.nextDelay >= last + s.duration)
            assertEquals(0L, b.items.minOf { it.offset })
        }
    }

    @Test
    fun noPhotosStillAnimatesColours() {
        val s = scheduler(5, photos = 0)
        repeat(50) { s.nextBatch() }
        assertTrue(s.faces.all { it is PeopleFace.Shade })
    }

    @Test
    fun smallTileStillWorks() {
        val s = scheduler(9, cols = 2, rows = 2, photos = 3)
        repeat(100) { s.nextBatch() }
    }
}

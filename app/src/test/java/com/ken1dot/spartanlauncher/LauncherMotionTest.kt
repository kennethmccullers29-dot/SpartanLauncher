package com.ken1dot.spartanlauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class LauncherMotionTest {
    @Test
    fun waitsForAppDiscoveryBeforeEntering() {
        assertEquals(
            LauncherMotionPhase.Waiting,
            nextLauncherMotionPhase(LauncherMotionPhase.Waiting, ready = false, exiting = false,
                homeEntryChanged = false, settingsReturnChanged = false, unlockChanged = false)
        )
    }

    @Test
    fun firstReadyFramePrepares() {
        assertEquals(
            LauncherMotionPhase.Preparing,
            nextLauncherMotionPhase(LauncherMotionPhase.Waiting, ready = true, exiting = false,
                homeEntryChanged = false, settingsReturnChanged = false, unlockChanged = false)
        )
    }

    @Test
    fun appLaunchExitsAndHomeReturns() {
        assertEquals(
            LauncherMotionPhase.Exiting,
            nextLauncherMotionPhase(LauncherMotionPhase.Resting, ready = true, exiting = true,
                homeEntryChanged = false, settingsReturnChanged = false, unlockChanged = false)
        )
        assertEquals(
            LauncherMotionPhase.Returning,
            nextLauncherMotionPhase(LauncherMotionPhase.Exiting, ready = true, exiting = false,
                homeEntryChanged = true, settingsReturnChanged = false, unlockChanged = false)
        )
    }

    @Test
    fun homeWhileAlreadyRestingDoesNotReplayEntrance() {
        assertEquals(
            LauncherMotionPhase.Resting,
            nextLauncherMotionPhase(LauncherMotionPhase.Resting, ready = true, exiting = false,
                homeEntryChanged = false, settingsReturnChanged = false, unlockChanged = false)
        )
    }

    @Test
    fun returningFromSettingsEntersAgain() {
        assertEquals(
            LauncherMotionPhase.Entering,
            nextLauncherMotionPhase(LauncherMotionPhase.Resting, ready = true, exiting = false,
                homeEntryChanged = false, settingsReturnChanged = true, unlockChanged = false)
        )
    }

    @Test
    fun unlockUsesSharedEntrancePhase() {
        assertEquals(
            LauncherMotionPhase.Unlocking,
            nextLauncherMotionPhase(LauncherMotionPhase.Resting, ready = true, exiting = false,
                homeEntryChanged = false, settingsReturnChanged = false, unlockChanged = true)
        )
    }
}


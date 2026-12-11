package com.ken1dot.spartanlauncher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal enum class LauncherMotionPhase { Waiting, Preparing, Entering, Resting, Exiting, Returning, Unlocking }

internal fun nextLauncherMotionPhase(
    current: LauncherMotionPhase,
    ready: Boolean,
    exiting: Boolean,
    homeEntryChanged: Boolean,
    settingsReturnChanged: Boolean,
    unlockChanged: Boolean
): LauncherMotionPhase = when {
    !ready -> LauncherMotionPhase.Waiting
    unlockChanged -> LauncherMotionPhase.Unlocking
    exiting -> LauncherMotionPhase.Exiting
    settingsReturnChanged -> LauncherMotionPhase.Entering
    homeEntryChanged || current == LauncherMotionPhase.Exiting -> LauncherMotionPhase.Returning
    current == LauncherMotionPhase.Waiting -> LauncherMotionPhase.Preparing
    else -> current
}

@Stable
internal class LauncherMotionState {
    var phase by mutableStateOf(LauncherMotionPhase.Waiting)
    val progress = Animatable(1f)
    var tappedKey by mutableStateOf<String?>(null)
    var tappedCenter by mutableStateOf(Offset.Zero)
    var pressing by mutableStateOf(false)
    var hasEntered by mutableStateOf(false)

    val animating: Boolean
        get() = phase == LauncherMotionPhase.Entering || phase == LauncherMotionPhase.Exiting ||
            phase == LauncherMotionPhase.Returning || phase == LauncherMotionPhase.Unlocking

    val frozen: Boolean
        get() = pressing || animating
}

@Composable
internal fun rememberLauncherMotion(
    ready: Boolean,
    exiting: Boolean,
    homeEntryCount: Int,
    settingsReturnCount: Int,
    unlockRequest: Int,
    classic: Boolean,
    enterDuration: Int,
    exitDuration: Int
): LauncherMotionState {
    val motion = remember { LauncherMotionState() }
    val view = LocalView.current
    var lastHomeEntry by remember { mutableStateOf(homeEntryCount) }
    var lastSettingsReturn by remember { mutableStateOf(settingsReturnCount) }
    var lastUnlockRequest by remember { mutableStateOf(unlockRequest) }
    val currentClassic = rememberUpdatedState(classic)
    val currentEnterDuration = rememberUpdatedState(enterDuration)
    val currentExitDuration = rememberUpdatedState(exitDuration)

    androidx.compose.runtime.LaunchedEffect(ready, exiting, homeEntryCount, settingsReturnCount, unlockRequest) {
        val homeEntryChanged = lastHomeEntry != homeEntryCount
        val settingsReturnChanged = lastSettingsReturn != settingsReturnCount
        val unlockChanged = lastUnlockRequest != unlockRequest
        val previous = motion.phase
        val next = nextLauncherMotionPhase(
            current = previous,
            ready = ready,
            exiting = exiting,
            homeEntryChanged = homeEntryChanged,
            settingsReturnChanged = settingsReturnChanged,
            unlockChanged = unlockChanged
        )
        if (!ready) {
            motion.phase = LauncherMotionPhase.Waiting
            motion.progress.snapTo(1f)
            return@LaunchedEffect
        }
        lastHomeEntry = homeEntryCount
        lastSettingsReturn = settingsReturnCount
        lastUnlockRequest = unlockRequest

        suspend fun awaitWindowFocus() {
            withTimeoutOrNull(900L) {
                while (!view.hasWindowFocus()) withFrameNanos { }
            }
        }

        suspend fun prepareFirstFrame(target: LauncherMotionPhase) {
            motion.phase = LauncherMotionPhase.Preparing
            motion.progress.snapTo(1f)
            awaitWindowFocus()
            // Let the settled tile tree draw once under the brief preparation overlay.
            withFrameNanos { }
            withFrameNanos { }
            motion.phase = target
            motion.progress.snapTo(0f)
            if (target == LauncherMotionPhase.Unlocking && !currentClassic.value) delay(80L)
            motion.progress.animateTo(
                1f,
                tween(
                    durationMillis = currentEnterDuration.value,
                    easing = if (currentClassic.value) LinearEasing else MetroEnterEasing
                )
            )
            motion.progress.snapTo(1f)
            motion.phase = LauncherMotionPhase.Resting
            motion.hasEntered = true
        }

        when {
            next == LauncherMotionPhase.Waiting -> {
                motion.phase = LauncherMotionPhase.Waiting
                motion.progress.snapTo(1f)
            }
            next == LauncherMotionPhase.Preparing ||
                (next == LauncherMotionPhase.Unlocking && previous == LauncherMotionPhase.Waiting) -> {
                prepareFirstFrame(if (unlockChanged) LauncherMotionPhase.Unlocking else LauncherMotionPhase.Entering)
            }
            next == LauncherMotionPhase.Entering || next == LauncherMotionPhase.Unlocking -> {
                motion.phase = next
                val returningIntoClassicStart = currentClassic.value && motion.hasEntered &&
                    next == LauncherMotionPhase.Unlocking
                val start = if (returningIntoClassicStart) 0.18f else 0f
                awaitWindowFocus()
                motion.progress.snapTo(start)
                if (next == LauncherMotionPhase.Unlocking && !currentClassic.value) delay(80L)
                val duration = (currentEnterDuration.value * (1f - start)).toInt()
                motion.progress.animateTo(
                    1f,
                    tween(
                        durationMillis = duration,
                        easing = if (currentClassic.value) LinearEasing else MetroEnterEasing
                    )
                )
                motion.progress.snapTo(1f)
                motion.phase = LauncherMotionPhase.Resting
                motion.hasEntered = true
            }
            next == LauncherMotionPhase.Exiting -> {
                motion.phase = LauncherMotionPhase.Exiting
                motion.progress.snapTo(0f)
                motion.progress.animateTo(
                    1f,
                    tween(currentExitDuration.value, easing = LinearEasing)
                )
                motion.progress.snapTo(1f)
            }
            next == LauncherMotionPhase.Returning -> {
                motion.phase = LauncherMotionPhase.Returning
                awaitWindowFocus()
                val start = if (currentClassic.value && motion.hasEntered) 0.18f else 0f
                motion.progress.snapTo(start)
                // Modern: linear, the per-tile fades carry their own easing.
                val duration = if (currentClassic.value) currentEnterDuration.value else METRO_RETURN_MILLIS
                motion.progress.animateTo(
                    1f,
                    tween(
                        durationMillis = (duration * (1f - start)).toInt(),
                        easing = LinearEasing
                    )
                )
                motion.progress.snapTo(1f)
                motion.phase = LauncherMotionPhase.Resting
                motion.hasEntered = true
            }
            next == LauncherMotionPhase.Resting -> {
                motion.phase = LauncherMotionPhase.Resting
                motion.progress.snapTo(1f)
            }
        }
    }
    return motion
}

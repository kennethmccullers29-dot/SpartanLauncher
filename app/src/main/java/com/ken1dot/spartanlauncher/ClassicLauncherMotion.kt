package com.ken1dot.spartanlauncher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import io.github.youndie.kvadrant.foundation.kvadrantCameraUnits
import io.github.youndie.kvadrant.theme.KvadrantEasing

internal const val CLASSIC_TURNSTILE_ENTER_ANGLE = -80f
internal const val CLASSIC_TURNSTILE_EXIT_ANGLE = 50f

// Start tile feather, timed from the reference video (frame by frame, 30 fps):
// tiles leave bottom row first, right to left, ~35 ms apart per row, each
// swinging around the screen's left edge in ~120 ms. The tapped tile holds
// flat until the rest are gone, then swings out on its own (130 ms, so the swing reads).
private const val TILE_EXIT_SPREAD_MILLIS = 220
private const val TILE_EXIT_MILLIS = 120
private const val TAPPED_EXIT_DELAY_MILLIS = 420
private const val TAPPED_EXIT_MILLIS = 130
// Negative: the right edge swings toward the viewer (tiles grow), as in the reference.
private const val TILE_EXIT_ANGLE = -50f
// Coming back: bottom row first again, ~170 ms first to last, each tile
// turning in from right-edge-far to flat in ~160 ms while it fades in.
private const val TILE_ENTER_SPREAD_MILLIS = 170
private const val TILE_ENTER_MILLIS = 160
internal const val CLASSIC_START_EXIT_MILLIS = TAPPED_EXIT_DELAY_MILLIS + TAPPED_EXIT_MILLIS
internal const val CLASSIC_START_ENTER_MILLIS = TILE_ENTER_SPREAD_MILLIS + TILE_ENTER_MILLIS

// WP8.1 live tile motion (WP Toolkit HubTile timing, which copies the OS tiles; checked
// against Lumia footage): a flip turns 0->90 deg in 185 ms and on to 180 by 375 ms at a
// steady rate. A slide (contact name panel, clock) glides with a hard exponential
// ease-out: most of the travel in the first ~350 ms, then it settles.
internal const val WP_FLIP_HALF_MILLIS = 185
internal const val WP_SLIDE_MILLIS = 850
internal val WpSlideEasing = KvadrantEasing.ExponentialOut6

/** One WP8.1 flip over the horizontal axis; [swap] changes the face when it is edge-on. */
internal suspend fun Animatable<Float, AnimationVector1D>.wpTileFlip(swap: () -> Unit) {
    animateTo(90f, tween(WP_FLIP_HALF_MILLIS, easing = LinearEasing))
    swap()
    snapTo(-90f)
    animateTo(0f, tween(375 - WP_FLIP_HALF_MILLIS, easing = LinearEasing))
}

internal fun GraphicsLayerScope.classicTurnstilePose(angle: Float, opacity: Float, pivotX: Float = 0f) {
    transformOrigin = TransformOrigin(pivotX, 0.5f)
    cameraDistance = kvadrantCameraUnits()
    rotationY = angle
    alpha = opacity
}

/**
 * One Start tile's part of the WP feathered turnstile.
 * [row] and [column] are the tile's top-left as a fraction of the screen;
 * [pivotX] puts the hinge on the screen's left edge, in tile widths.
 */
internal fun GraphicsLayerScope.classicTileTurnstile(
    progress: Float,
    row: Float,
    column: Float,
    tapped: Boolean,
    exiting: Boolean,
    pivotX: Float = 0f
) {
    // 0 for the bottom-right tile, 1 for the top-left one.
    val order = (1f - row) * 0.9f + (1f - column) * 0.1f
    if (exiting) {
        val elapsed = progress * CLASSIC_START_EXIT_MILLIS
        val delay = if (tapped) TAPPED_EXIT_DELAY_MILLIS.toFloat() else TILE_EXIT_SPREAD_MILLIS * order
        val duration = if (tapped) TAPPED_EXIT_MILLIS else TILE_EXIT_MILLIS
        val f = ((elapsed - delay) / duration).coerceIn(0f, 1f)
        // Accelerating swing, right edge toward the viewer; see-through only
        // in the last couple of frames, then gone.
        val opacity = if (f >= 1f) 0f else ((1f - f) / 0.2f).coerceAtMost(1f)
        classicTurnstilePose(TILE_EXIT_ANGLE * f, opacity, pivotX)
    } else {
        val elapsed = progress * CLASSIC_START_ENTER_MILLIS
        val f = ((elapsed - TILE_ENTER_SPREAD_MILLIS * order) / TILE_ENTER_MILLIS).coerceIn(0f, 1f)
        val opacity = if (f <= 0f) 0f else (f * 2f).coerceAtMost(1f)
        classicTurnstilePose(
            CLASSIC_TURNSTILE_ENTER_ANGLE * (1f - KvadrantEasing.ExponentialOut6.transform(f)),
            opacity, pivotX
        )
    }
}

/**
 * The Start tile feather for anything else on a Classic page (app list rows and headings,
 * the search button, Start's "All apps" link): each piece swings from its own spot on
 * screen, like a tile. [key] marks the tapped piece, which leaves last.
 */
internal fun Modifier.classicFeather(motion: LauncherMotionState, key: String? = null): Modifier = composed {
    // Window x, window y, width: written on layout, read when the layer draws (no recomposition).
    val spot = remember { FloatArray(3) }
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current.density
    val screenWidth = configuration.screenWidthDp * density
    val screenHeight = configuration.screenHeightDp * density
    onGloballyPositioned {
        val p = it.positionInWindow()
        spot[0] = p.x; spot[1] = p.y; spot[2] = it.size.width.toFloat()
    }.graphicsLayer {
        if (!motion.animating || screenWidth <= 0f || screenHeight <= 0f) return@graphicsLayer
        classicTileTurnstile(
            motion.progress.value,
            row = (spot[1] / screenHeight).coerceIn(0f, 1f),
            column = (spot[0] / screenWidth).coerceIn(0f, 1f),
            tapped = key != null && motion.tappedKey == key,
            exiting = motion.phase == LauncherMotionPhase.Exiting,
            // Hinge on the screen's left edge, as the tiles do.
            pivotX = if (spot[2] > 0f) -spot[0] / spot[2] else 0f
        )
    }
}

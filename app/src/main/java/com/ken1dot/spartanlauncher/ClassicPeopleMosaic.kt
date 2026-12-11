package com.ken1dot.spartanlauncher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private val FlipOut = CubicBezierEasing(0.6f, 0f, 1f, 1f)
private val FlipIn = CubicBezierEasing(0f, 0f, 0.2f, 1f)

/** WP8.1 People tile grid: medium 3x3, wide 6x3, large 6x6, small 2x2. */
internal fun classicPeopleGrid(w: Float, h: Float): Pair<Int, Int> = when {
    w < 90f && h < 90f -> 2 to 2
    w > h * 1.4f -> 6 to 3
    w > 160f && h > 160f -> 6 to 6
    else -> 3 to 3
}

/** What one cell shows: an accent shade (0.72..1 of the way from black to accent), a whole photo, or a quarter of one. */
internal sealed interface PeopleFace {
    data class Shade(val t: Float) : PeopleFace
    data class Single(val photo: Int) : PeopleFace
    /** quadrant: 0 top-left, 1 top-right, 2 bottom-left, 3 bottom-right. */
    data class Quadrant(val photo: Int, val quadrant: Int) : PeopleFace
}

internal enum class ClassicPeoplePhase { Colors, Contacts, Clearing }
internal data class ClassicPeopleItem(val index: Int, val face: PeopleFace, val offset: Long)
internal class ClassicPeopleBatch(val items: List<ClassicPeopleItem>, val nextDelay: Long)

/**
 * The tile's one batch clock (docs: people-live-tile-animation-spec.md). Each batch picks cells by phase, shuffles them and
 * gives each a cumulative random start; a 2x2 photo is four quadrant cells timed apart, so it assembles piece by piece.
 * [faces] holds where every cell ends up; the screen catches up as each flip runs.
 */
internal class ClassicPeopleScheduler(
    private val cols: Int,
    private val rows: Int,
    private val photoCount: Int,
    private val random: Random = Random.Default,
) {
    val chance = 0.45f
    val staggerMin = 200L
    val staggerMax = 1800L
    val duration = 950L
    val gap = 1500L
    val initialDelay = 800L
    val emptyRetry = 2500L
    val contactChance = 0.25f
    val contactHold = 2500L
    val minQuadrantGap = duration / 2
    private val target = minOf(12, photoCount)

    val faces: MutableList<PeopleFace> = MutableList(cols * rows) { shade() }
    private val locked = BooleanArray(cols * rows)
    private val shown = mutableSetOf<Int>()
    var phase = ClassicPeoplePhase.Colors
        private set

    private fun shade() = PeopleFace.Shade(0.72f + random.nextFloat() * 0.28f)
    private fun unseen(): Int? = (0 until photoCount).filter { it !in shown }.randomOrNull(random)?.also { shown += it }
    private fun block(anchor: Int) = listOf(anchor, anchor + 1, anchor + cols, anchor + cols + 1)

    /** A still grid for the first frame and for reduced motion: one 2x2 photo and some single photos, mid contacts phase. */
    fun seedStatic() {
        if (photoCount == 0) return
        if (cols >= 2 && rows >= 2) unseen()?.let { p -> block(0).forEachIndexed { q, i -> faces[i] = PeopleFace.Quadrant(p, q); locked[i] = true } }
        for (i in faces.indices) if (!locked[i] && random.nextFloat() < 0.35f) unseen()?.let { faces[i] = PeopleFace.Single(it) }
        phase = ClassicPeoplePhase.Contacts
    }

    fun nextBatch(): ClassicPeopleBatch {
        if (phase == ClassicPeoplePhase.Contacts && shown.size >= target) { phase = ClassicPeoplePhase.Clearing; locked.fill(false) }
        val current = phase
        val picks = mutableListOf<Pair<Int, PeopleFace>>()
        when (current) {
            ClassicPeoplePhase.Colors ->
                for (i in faces.indices) if (!locked[i] && random.nextFloat() < chance) picks += i to shade()
            ClassicPeoplePhase.Contacts -> {
                if (locked.none { it } && cols >= 2 && rows >= 2) {
                    val anchors = (0..rows - 2).flatMap { r -> (0..cols - 2).map { c -> r * cols + c } }
                    unseen()?.let { p -> block(anchors.random(random)).forEachIndexed { q, i -> locked[i] = true; picks += i to PeopleFace.Quadrant(p, q) } }
                }
                for (i in faces.indices) {
                    if (locked[i] || random.nextFloat() >= chance) continue
                    picks += i to (if (random.nextFloat() < contactChance) unseen()?.let { PeopleFace.Single(it) } ?: shade() else shade())
                }
            }
            ClassicPeoplePhase.Clearing -> {
                locked.fill(false)
                val clear = faces.indices.filter { faces[it] !is PeopleFace.Shade }.shuffled(random).take(1 + random.nextInt(2))
                picks += clear.map { it to shade() }
                for (i in faces.indices) if (i !in clear && random.nextFloat() < chance) picks += i to shade()
            }
        }
        picks.shuffle(random)
        if (picks.isEmpty()) {
            if (current == ClassicPeoplePhase.Clearing) phase = ClassicPeoplePhase.Colors
            return ClassicPeopleBatch(emptyList(), emptyRetry)
        }
        var offset = 0L
        var lastQuadrant = -1L
        val items = picks.mapIndexed { n, (i, face) ->
            if (n > 0) offset += staggerMin + random.nextLong(staggerMax - staggerMin + 1)
            var start = offset
            if (face is PeopleFace.Quadrant) {
                // Random sums can land two quarters together; keep them apart so the photo builds up visibly.
                if (lastQuadrant >= 0 && start < lastQuadrant + minQuadrantGap) start = lastQuadrant + minQuadrantGap
                lastQuadrant = start
            }
            faces[i] = face
            ClassicPeopleItem(i, face, start)
        }
        phase = when (current) {
            ClassicPeoplePhase.Colors -> { shown.clear(); ClassicPeoplePhase.Contacts }
            ClassicPeoplePhase.Contacts -> if (shown.size >= target) ClassicPeoplePhase.Clearing else ClassicPeoplePhase.Contacts
            ClassicPeoplePhase.Clearing -> if (faces.any { it !is PeopleFace.Shade }) ClassicPeoplePhase.Clearing else ClassicPeoplePhase.Colors
        }
        val quiet = if (current == ClassicPeoplePhase.Contacts) contactHold else gap
        return ClassicPeopleBatch(items, items.maxOf { it.offset } + duration + quiet)
    }
}

/** Draws the part of [image] this cell covers: the image is centre-cropped to a region [span] cells square, and the cell is quarter ([qx], [qy]) of it. */
private fun DrawScope.drawPhotoPart(image: ImageBitmap, span: Int, qx: Int, qy: Int) {
    val regionW = size.width * span; val regionH = size.height * span
    val scale = maxOf(regionW / image.width, regionH / image.height)
    val cropW = regionW / scale; val cropH = regionH / scale
    val srcW = (size.width / scale).toInt().coerceIn(1, image.width)
    val srcH = (size.height / scale).toInt().coerceIn(1, image.height)
    val left = ((image.width - cropW) / 2 + qx * cropW / span).toInt().coerceIn(0, image.width - srcW)
    val top = ((image.height - cropH) / 2 + qy * cropH / span).toInt().coerceIn(0, image.height - srcH)
    drawImage(image, IntOffset(left, top), IntSize(srcW, srcH), dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)))
}

/**
 * WP8.1 People tile: contact photos edge to edge, flipped in staggered batches by [ClassicPeopleScheduler] —
 * colours, then contacts (one 2x2 photo assembling quarter by quarter, plus single photos), then clearing.
 */
@Composable
internal fun ClassicPeopleMosaic(
    animationsActive: Boolean,
    photos: List<PeopleTileContact>,
    accentColor: Color,
    width: Dp,
    height: Dp,
    onWallpaper: Boolean = false
) {
    val (cols, rows) = classicPeopleGrid(width.value, height.value)
    val localDensity = androidx.compose.ui.platform.LocalDensity.current
    val tileWidthPx = with(localDensity) { width.roundToPx() }
    val tileHeightPx = with(localDensity) { height.roundToPx() }
    val pool = remember(photos) { photos.mapNotNull { it.photo } }
    val poolKey = photos.map { it.id to (it.photo != null) }
    val scheduler = remember(poolKey, cols, rows) { ClassicPeopleScheduler(cols, rows, pool.size).also { it.seedStatic() } }
    val shown = remember(scheduler) { scheduler.faces.toMutableStateList() }
    val rotations = remember(scheduler) { List(cols * rows) { Animatable(0f) } }
    LaunchedEffect(scheduler, animationsActive) {
        // Settle anything a pause cut off mid-flip, so nothing snaps on return.
        scheduler.faces.forEachIndexed { i, f -> shown[i] = f }
        rotations.forEach { it.snapTo(0f) }
        if (!animationsActive) return@LaunchedEffect
        val half = (scheduler.duration / 2).toInt()
        delay(scheduler.initialDelay)
        while (true) {
            val batch = scheduler.nextBatch()
            batch.items.forEach { item ->
                launch {
                    delay(item.offset)
                    val rot = rotations[item.index]
                    rot.animateTo(90f, tween(half, easing = FlipOut))
                    shown[item.index] = item.face
                    rot.snapTo(-90f)
                    rot.animateTo(0f, tween(half, easing = FlipIn))
                }
            }
            delay(batch.nextDelay)
        }
    }
    Box(Modifier.size(width, height).clipToBounds()) {
        for (i in 0 until cols * rows) {
            val r = i / cols; val c = i % cols
            val left = c * tileWidthPx / cols
            val right = (c + 1) * tileWidthPx / cols
            val top = r * tileHeightPx / rows
            val bottom = (r + 1) * tileHeightPx / rows
            val face = shown[i]
            Box(
                Modifier.offset(
                    x = with(localDensity) { left.toDp() },
                    y = with(localDensity) { top.toDp() }
                ).size(
                    width = with(localDensity) { (right - left).toDp() },
                    height = with(localDensity) { (bottom - top).toDp() }
                )
                    .graphicsLayer { rotationX = rotations[i].value; cameraDistance = 8f * density }
                    .drawBehind {
                        when (face) {
                            // With a background photo, colour cells are dark glass over it (lighter shade = clearer glass), as on WP8.1.
                            is PeopleFace.Shade -> drawRect(
                                if (onWallpaper) Color.Black.copy(alpha = 0.05f + (1f - face.t) / 0.28f * 0.67f)
                                else lerp(Color.Black, accentColor, face.t).copy(alpha = accentColor.alpha)
                            )
                            is PeopleFace.Single -> pool.getOrNull(face.photo)?.let { drawPhotoPart(it, 1, 0, 0) } ?: drawRect(accentColor)
                            is PeopleFace.Quadrant -> pool.getOrNull(face.photo)?.let { drawPhotoPart(it, 2, face.quadrant % 2, face.quadrant / 2) } ?: drawRect(accentColor)
                        }
                    }
            )
        }
    }
}

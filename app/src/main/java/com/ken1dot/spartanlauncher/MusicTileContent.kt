package com.ken1dot.spartanlauncher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val XboxGreen = Color(0xFF107C10)
private const val MUSIC_OVERLAY_ALPHA = 0.76f
private val MetroTileEasing = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f)
@Composable
internal fun MetroMusicGlyph(modifier: Modifier = Modifier, @Suppress("UNUSED_PARAMETER") classic: Boolean = false) {
    Canvas(modifier) {
        val s = size.minDimension
        val stroke = s * 0.085f
        drawArc(
            Color.White,
            startAngle = 206f,
            sweepAngle = 128f,
            useCenter = false,
            topLeft = Offset(s * 0.20f, s * 0.08f),
            size = Size(s * 0.60f, s * 0.56f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        val cup = Size(s * 0.16f, s * 0.34f)
        val radius = CornerRadius(s * 0.035f)
        drawRoundRect(Color.White, Offset(s * 0.16f, s * 0.46f), cup, radius)
        drawRoundRect(Color.White, Offset(s * 0.68f, s * 0.46f), cup, radius)
    }
}

@Composable
internal fun MusicTileContent(
    state: MusicTileState,
    tileLabel: String,
    appIcon: ImageBitmap?,
    modifier: Modifier = Modifier
) {
    val tileModifier = modifier.fillMaxSize().clipToBounds()
    Crossfade(targetState = state.playing, animationSpec = tween(450), label = "music-tile-playback-state") { playing ->
        if (playing) PlayingMusicTile(state, appIcon, tileModifier)
        else IdleMusicTile(tileLabel, appIcon, tileModifier)
    }
}

@Composable
private fun IdleMusicTile(label: String, appIcon: ImageBitmap?, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.background(XboxGreen)) {
        val wide = maxWidth > maxHeight * 1.4f
        val large = maxHeight >= 220.dp
        var showHeadphones by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(4_000)
                showHeadphones = !showHeadphones
            }
        }
        AnimatedContent(
            targetState = showHeadphones,
            transitionSpec = {
                if (targetState) {
                    (slideInHorizontally(tween(440, easing = MetroTileEasing)) { -it / 2 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(440, easing = MetroTileEasing)) { it / 2 } + fadeOut(tween(220)))
                } else {
                    (slideInHorizontally(tween(440, easing = MetroTileEasing)) { it / 2 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(440, easing = MetroTileEasing)) { -it / 2 } + fadeOut(tween(220)))
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "idle-music-tile-icons"
        ) { headphones ->
            Box(Modifier.fillMaxSize()) {
                if (headphones) MetroMusicGlyph(Modifier.align(Alignment.Center).size(48.dp))
                else AppTileIcon(appIcon, Modifier.align(Alignment.Center).size(48.dp))
            }
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth()
            .padding(horizontal = 10.dp).padding(bottom = 2.dp).height(32.dp),
            contentAlignment = Alignment.CenterStart) {
            Text(label, color = Color.White, fontFamily = MetroRegular,
                fontWeight = FontWeight.Normal,
                fontSize = if (large) 16.sp else if (wide) 14.sp else 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PlayingMusicTile(state: MusicTileState, appIcon: ImageBitmap?, modifier: Modifier = Modifier) {
    val artist = state.artist?.let(::primaryArtist).orEmpty()
    val artwork = remember(state.artwork) {
        state.artwork?.takeUnless { it.isRecycled }?.asImageBitmap()
    }
    val artMotion = rememberInfiniteTransition(label = "music-tile-art-motion")
    val artScale by artMotion.animateFloat(
        initialValue = 1f,
        targetValue = 1.35f, // Xbox Music visibly pans and zooms across the cover.
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "music-tile-art-scale"
    )
    var face by remember(artist) { mutableStateOf(2) }
    val textProgress = remember(artist) { Animatable(0f) }
    val rotatedTextProgress = remember(artist) { Animatable(0f) }
    val fastForwardTarget = (0.62f + (8f / artist.length.coerceAtLeast(1)).coerceIn(0.22f, 0.95f)).coerceAtMost(1f)
    val verticalFastForwardStart = 0.72f
    val verticalFastForwardTarget = 1f
    val artworkReveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        artworkReveal.animateTo(1f, tween(1_200, easing = MetroTileEasing))
    }
    BoxWithConstraints(modifier.clipToBounds().background(XboxGreen)) {
        LaunchedEffect(artist) {
            face = 2
            delay(500)
            while (true) {
                rotatedTextProgress.snapTo(0f)
                textProgress.snapTo(0f)
                face = 0
                textProgress.animateTo(0.22f, tween(1_600, easing = LinearEasing))
                textProgress.animateTo(0.62f, tween(1_800, easing = LinearEasing))
                face = 1
                coroutineScope {
                    launch {
                        textProgress.animateTo(
                            fastForwardTarget,
                            tween(700, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f))
                        )
                    }
                    launch {
                        rotatedTextProgress.animateTo(
                            0.12f,
                            tween(700, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f))
                        )
                    }
                }
                rotatedTextProgress.animateTo(verticalFastForwardStart, tween(4_200, easing = LinearEasing))
                rotatedTextProgress.animateTo(
                    verticalFastForwardTarget,
                    tween(900, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f))
                )
                face = 2
                delay(2_500)
            }
        }

        val cornerIconExit = ((rotatedTextProgress.value - 0.88f) / (verticalFastForwardTarget - 0.88f)).coerceIn(0f, 1f)
        Crossfade(targetState = artwork, animationSpec = tween(350), label = "music-tile-artwork") { currentArtwork ->
            if (currentArtwork == null) {
                Box(Modifier.fillMaxSize().background(XboxGreen))
            } else {
                Image(
                    bitmap = currentArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = artScale
                        scaleY = artScale
                        alpha = artworkReveal.value
                        translationX = size.width * (artScale - 1f) * 0.4f
                        translationY = size.height * (artScale - 1f) * -0.4f
                    }
                )
            }
        }
        AnimatedContent(
            targetState = face,
            transitionSpec = {
                if (initialState == 2 && targetState == 0) {
                    (slideInHorizontally(tween(700, easing = MetroTileEasing)) { it } + fadeIn(tween(400))) togetherWith
                        (slideOutHorizontally(tween(700, easing = MetroTileEasing)) { -it } + fadeOut(tween(400)))
                } else if (initialState == 1 && targetState == 2) {
                    (slideInVertically(tween(680, easing = MetroTileEasing)) { it } + fadeIn(tween(400))) togetherWith
                        (slideOutVertically(tween(640, easing = MetroTileEasing)) { -it / 3 } + fadeOut(tween(360)))
                } else if (targetState == 1) {
                    (fadeIn(tween(260)) + slideInVertically(tween(420, easing = MetroTileEasing)) { it / 5 }) togetherWith fadeOut(tween(240))
                } else {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "music-tile-zune-face"
        ) { currentFace ->
            if (currentFace == 0) {
                BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
                    ZuneArtistText(
                        artist = artist,
                        progress = textProgress.value,
                        tileWidth = maxWidth,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                }
            } else if (currentFace == 1) {
                BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
                    ZuneRotatedArtistText(
                        artist = artist,
                        progress = rotatedTextProgress.value,
                        tileHeight = maxHeight,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            } else {
                Box(Modifier.fillMaxSize()) {
                    MetroMusicGlyph(Modifier.align(Alignment.Center).size(40.dp).graphicsLayer { alpha = MUSIC_OVERLAY_ALPHA })
                }
            }
        }
        AnimatedVisibility(
            visible = face != 2,
            enter = slideInHorizontally(tween(700, easing = MetroTileEasing)) { it } + fadeIn(tween(400)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.TopStart).padding(5.dp).offset(y = -maxHeight * cornerIconExit).size(16.dp),
        ) {
            AppTileIcon(appIcon, Modifier.fillMaxSize().graphicsLayer { alpha = MUSIC_OVERLAY_ALPHA })
        }
        // Xbox Music reference: no label while playing; the artwork runs edge to edge.
    }
}

@Composable
private fun ZuneRotatedArtistText(
    artist: String,
    progress: Float,
    tileHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier
) {
    if (artist.isBlank()) return
    val density = androidx.compose.ui.platform.LocalDensity.current
    val style = TextStyle(
        color = Color.White.copy(alpha = MUSIC_OVERLAY_ALPHA),
        fontFamily = MetroRegular,
        fontWeight = FontWeight.Medium,
        fontSize = 48.sp
    )
    val text = "${artist.trim().uppercase()}     "
    val textMeasurer = rememberTextMeasurer()
    val textWidth = remember(text, style, textMeasurer) {
        textMeasurer.measure(AnnotatedString(text), style = style, softWrap = false, maxLines = 1).size.width
    }
    val tileHeightPx = with(density) { tileHeight.toPx() }
    Text(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier.requiredWidth(with(density) { textWidth.toDp() }).graphicsLayer {
            rotationZ = 90f
            translationY = (textWidth - tileHeightPx) / 2f - textWidth * progress
        }
    )
}

private fun primaryArtist(value: String): String = Regex(
    "\\s*\\(?\\s*(?:feat(?:uring)?\\.?|ft\\.?)\\s+.*$",
    RegexOption.IGNORE_CASE
).replace(value.trim(), "").trim().trimEnd(',', '&', '-', '–')

@Composable
private fun AppTileIcon(appIcon: ImageBitmap?, modifier: Modifier) {
    if (appIcon != null && appIcon.width > 1) {
        Image(appIcon, contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier)
    } else {
        MetroMusicGlyph(modifier)
    }
}

@Composable
private fun ZuneArtistText(artist: String, progress: Float, tileWidth: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    if (artist.isBlank()) return
    val displayArtist = artist.trim().uppercase()
    val style = TextStyle(
        color = Color.White.copy(alpha = MUSIC_OVERLAY_ALPHA),
        fontFamily = MetroRegular,
        fontWeight = FontWeight.Medium,
        fontSize = 48.sp,
        lineHeight = 52.sp
    )
    val textMeasurer = rememberTextMeasurer()
    val period = "$displayArtist     "
    val periodWidth = remember(period, style, textMeasurer) {
        textMeasurer.measure(AnnotatedString(period), style = style, softWrap = false, maxLines = 1).size.width.toFloat()
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val tileWidthPx = with(density) { tileWidth.toPx() }
    val marqueeText = remember(period, tileWidthPx, periodWidth) {
        period.repeat((tileWidthPx / periodWidth).toInt() + 4)
    }
    val textWidth = remember(marqueeText, style, textMeasurer) {
        textMeasurer.measure(AnnotatedString(marqueeText), style = style, softWrap = false, maxLines = 1).size.width
    }
    val textWidthDp = with(density) { textWidth.toDp() }
    val rowHeight = 56.dp

    Column(modifier.fillMaxWidth()) {
        repeat(2) { row ->
            val rowProgress = if (row == 0) progress else 0.42f - progress
            Box(Modifier.fillMaxWidth().height(rowHeight).clipToBounds()) {
                Text(
                    text = marqueeText,
                    style = style,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.requiredWidth(textWidthDp).graphicsLayer {
                        translationX = -periodWidth * rowProgress
                    }
                )
            }
        }
    }
}

@Preview(widthDp = 280, heightDp = 140)
@Composable
private fun WideMusicTilePreview() {
    MusicTileContent(
        MusicTileState("Don't You Want Me?", "The Human League", null, true),
        "Music", null, Modifier.fillMaxSize()
    )
}

@Preview(widthDp = 140, heightDp = 140)
@Composable
private fun MediumMusicTilePreview() {
    MusicTileContent(MusicTileState(null, null, null, false), "Music", null, Modifier.fillMaxSize())
}

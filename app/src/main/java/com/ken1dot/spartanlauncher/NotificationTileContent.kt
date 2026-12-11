package com.ken1dot.spartanlauncher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.delay

private const val MESSAGE_WORD_STAGGER_MS = 38L

@Composable
internal fun NotificationTileContent(
    preview: TileNotificationPreview,
    label: String,
    color: Color,
    count: Int,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.background(color)) {
        val wide = maxWidth > maxHeight * 1.4f
        val large = maxHeight >= 220.dp
        val fontScale = LocalDensity.current.fontScale
        val tileHeight = maxHeight.value
        preview.image?.let {
            // On see-through tiles the picture is a tint, not a solid slab over the wallpaper.
            val see = color.alpha < 1f
            Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (see) .45f else 1f)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (see) .3f else .6f)))
        }
        Column(Modifier.fillMaxSize().padding(if (wide || large) 12.dp else 8.dp)) {
            val title = preview.title?.takeIf { it.isNotBlank() }
            val titleSize = if (wide || large) 17 else 14
            val bodySize = if (large) 20 else if (wide) 16 else 13
            val footerSize = 11
            val reserved = (if (title != null) titleSize * 1.25f else 0f) + footerSize * 1.25f
            val bodyHeight = tileHeight - (if (wide || large) 24 else 16) - 8 - reserved * fontScale
            val lines = (bodyHeight / (bodySize * 1.25f * fontScale)).toInt().coerceIn(1, if (large) 6 else 3)
            if (title != null) {
                Text(title, color = Color.White, fontFamily = MetroRegular, fontSize = titleSize.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
            }
            // Weight constrains the preview to the space above the permanently visible footer.
            Box(Modifier.weight(1f)) {
                if (preview.text != title) Text(preview.text, color = Color.White.copy(alpha = .9f),
                    fontFamily = MetroRegular, fontSize = bodySize.sp, maxLines = lines,
                    overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(label, color = Color.White, fontFamily = MetroRegular, fontSize = footerSize.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (count > 0) Text(if (count > 99) "99+" else count.toString(), color = Color.White,
                    fontFamily = MetroRegular, fontSize = footerSize.sp, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun MessagingNotificationTileContent(
    preview: TileNotificationPreview?,
    label: String,
    showLabel: Boolean,
    color: Color,
    count: Int,
    appIcon: ImageBitmap? = null,
    active: Boolean = true,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.background(color)) {
        val wide = maxWidth > maxHeight * 1.4f
        val large = maxHeight >= 220.dp
        val small = maxHeight < 80.dp
        val history = remember(preview) {
            listOfNotNull(preview?.messages?.lastOrNull()
                ?: preview?.let { TilePreviewMessage(it.title, it.text) })
        }
        val showPreview = remember { mutableStateOf(false) }
        val introStage = remember { mutableStateOf(0) }
        val introCountRevealed = remember { mutableStateOf(false) }
        val returningToIdle = remember { mutableStateOf(false) }
        val displayedMessage = remember { mutableStateOf<Pair<TilePreviewMessage, Int>?>(null) }
        val retainedCount = remember { mutableStateOf(count) }
        LaunchedEffect(count, preview != null) {
            if (count > 0) retainedCount.value = count
            else if (preview == null) retainedCount.value = 0
        }
        val tileCount = if (count > 0) count else retainedCount.value
        val latestMessage = history.lastOrNull()
        LaunchedEffect(latestMessage, active, small, tileCount) {
            if (!active || small || latestMessage == null) {
                showPreview.value = false
                introStage.value = 0
                introCountRevealed.value = tileCount > 0
                returningToIdle.value = false
                if (latestMessage == null) displayedMessage.value = null
                return@LaunchedEffect
            }
            val previewWasVisible = showPreview.value
            val sequence = (displayedMessage.value?.second ?: 0) + 1
            displayedMessage.value = latestMessage to sequence
            if (!previewWasVisible) {
                showPreview.value = false
                introStage.value = 0
                introCountRevealed.value = false
                returningToIdle.value = false
                delay(160L)
                introStage.value = 1
                introCountRevealed.value = true
                delay(180L)
                introStage.value = 2
                delay(500L)
                showPreview.value = true
            }
            while (true) {
                delay(6_000L)
                returningToIdle.value = true
                showPreview.value = false
                introStage.value = 0
                delay(16L)
                returningToIdle.value = false
                delay(3_000L)
                showPreview.value = true
            }
        }
        AnimatedContent(
            targetState = showPreview.value,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                fadeIn(tween(220)) togetherWith fadeOut(tween(160))
            },
            label = "messaging-live-preview"
        ) { previewVisible ->
            if (!previewVisible) {
                val iconSize = when {
                    small && tileCount > 99 -> 24.dp
                    small && tileCount >= 10 -> 28.dp
                    small && tileCount > 0 -> if (appIcon == null) 38.dp else 32.dp
                    small -> if (appIcon == null) 44.dp else 36.dp
                    large -> 96.dp
                    wide -> if (appIcon == null) 76.dp else 64.dp
                    tileCount >= 10 -> if (appIcon == null) 50.dp else 44.dp
                    else -> if (appIcon == null) 68.dp else 56.dp
                }
                val countSize = when {
                    small -> if (tileCount > 99) 17.sp else 23.sp
                    large -> 48.sp
                    wide -> 40.sp
                    else -> 34.sp
                }
                val badgeOffset = animateDpAsState(
                    targetValue = if (introStage.value >= 2 || returningToIdle.value) -maxHeight else 0.dp,
                    animationSpec = tween(300, easing = FastOutSlowInEasing),
                    label = "messaging-badge-exit"
                )
                Box(Modifier.fillMaxSize().clipToBounds()) {
                    if (tileCount > 0) {
                        Row(Modifier.align(Alignment.Center).offset(y = badgeOffset.value),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (small) 3.dp else 6.dp)) {
                            NotificationTileIcon(appIcon, tileCount, Modifier.size(iconSize))
                            when {
                                introStage.value == 1 -> AnimatedVisibility(
                                    visible = true,
                                    enter = fadeIn(tween(160)) + expandHorizontally(
                                        expandFrom = Alignment.Start,
                                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                                    )
                                ) {
                                    Text(if (tileCount > 99) "99+" else tileCount.toString(), color = Color.White,
                                        fontFamily = MetroRegular, fontSize = countSize, maxLines = 1)
                                }
                                introCountRevealed.value -> Text(if (tileCount > 99) "99+" else tileCount.toString(),
                                    color = Color.White, fontFamily = MetroRegular, fontSize = countSize, maxLines = 1)
                            }
                        }
                    } else {
                        NotificationTileIcon(appIcon, tileCount, Modifier.size(iconSize).align(Alignment.Center))
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(if (wide || large) 12.dp else 8.dp)) {
                    AnimatedContent(
                        targetState = displayedMessage.value,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        transitionSpec = {
                            fadeIn(tween(140)) togetherWith fadeOut(tween(120))
                        },
                        label = "messaging-message-scroll"
                    ) { frame ->
                        val current = frame?.first
                        val title = current?.sender?.takeIf { it.isNotBlank() }
                        Column(Modifier.fillMaxSize()) {
                            if (title != null) {
                                StaggeredMessageText(
                                    text = title,
                                    sequence = frame.second,
                                    color = Color.White,
                                    fontSize = if (large) 20.sp else if (wide) 17.sp else 14.sp,
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            if (current != null && current.text.isNotBlank() && current.text != title) {
                                StaggeredMessageText(
                                    text = current.text,
                                    sequence = frame.second,
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = if (large) 20.sp else if (wide) 16.sp else 13.sp,
                                    maxLines = if (large) 4 else if (wide) 2 else 3,
                                    startDelayMillis = 90L
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
        val footerWidth = when {
            tileCount > 99 -> 72.dp
            tileCount >= 10 -> 60.dp
            tileCount > 0 -> 48.dp
            else -> 28.dp
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showLabel) {
                Text(label, color = Color.White, fontFamily = MetroRegular,
                    fontSize = if (large) 16.sp else if (wide) 14.sp else 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            } else Spacer(Modifier.weight(1f))
            Box(Modifier.width(footerWidth).height(32.dp), contentAlignment = Alignment.CenterEnd) {
                val footerProgress = animateFloatAsState(
                    targetValue = if (showPreview.value) 1f else 0f,
                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                    label = "messaging-footer-enter"
                )
                Row(
                    Modifier.graphicsLayer {
                        alpha = footerProgress.value
                        translationX = size.width * (1f - footerProgress.value)
                    },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                        NotificationTileIcon(appIcon, tileCount, Modifier.size(if (wide || large) 28.dp else 26.dp))
                        if (tileCount > 0) {
                            AnimatedContent(
                                targetState = tileCount,
                                transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
                                label = "messaging-preview-count"
                            ) { value ->
                                val rotation = transition.animateFloat(
                                    transitionSpec = { tween(260, easing = FastOutSlowInEasing) },
                                    label = "messaging-count-flip"
                                ) { state ->
                                    when (state) {
                                        EnterExitState.PreEnter -> 90f
                                        EnterExitState.Visible -> 0f
                                        EnterExitState.PostExit -> -90f
                                    }
                                }
                                Text(if (value > 99) "99+" else value.toString(), color = Color.White,
                                    fontFamily = MetroRegular, fontSize = 18.sp, maxLines = 1,
                                    modifier = Modifier.graphicsLayer {
                                        rotationX = rotation.value
                                        cameraDistance = 8f * density
                                    })
                            }
                        }
                }
            }
        }
    }
}

@Composable
private fun NotificationTileIcon(appIcon: ImageBitmap?, count: Int, modifier: Modifier) {
    if (appIcon == null) MessagingTileIcon(count, modifier)
    else Image(appIcon, null, modifier, contentScale = ContentScale.Fit)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun StaggeredMessageText(
    text: String,
    sequence: Int,
    color: Color,
    fontSize: TextUnit,
    maxLines: Int,
    startDelayMillis: Long = 0L
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        maxLines = maxLines
    ) {
        text.trim().split(Regex("\\s+")).forEachIndexed { index, word ->
            val visible = remember(sequence, index) { mutableStateOf(false) }
            LaunchedEffect(sequence, index, startDelayMillis) {
                delay(startDelayMillis + index * MESSAGE_WORD_STAGGER_MS)
                visible.value = true
            }
            val progress = animateFloatAsState(
                targetValue = if (visible.value) 1f else 0f,
                animationSpec = tween(190, easing = FastOutSlowInEasing),
                label = "message-word-rise"
            )
            Text(word, color = color, fontFamily = MetroRegular, fontSize = fontSize,
                maxLines = 1, overflow = TextOverflow.Clip,
                modifier = Modifier.graphicsLayer {
                    alpha = progress.value
                    translationY = size.height * (1f - progress.value) * 0.55f
                })
        }
    }
}

@Preview(widthDp = 112, heightDp = 112)
@Composable
private fun NotificationTilePreview() = NotificationTileContent(
    TileNotificationPreview("Alex", "Are we still meeting for lunch tomorrow?", null),
    "Messages", Color(0xFF0078D7), 3, Modifier.fillMaxSize()
)

@Preview(widthDp = 240, heightDp = 112)
@Composable
private fun WideNotificationTilePreview() = NotificationTilePreview()

package com.ken1dot.spartanlauncher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

internal enum class SocialNotificationTileStyle { Facebook, Messenger }

@Composable
internal fun SocialNotificationTileContent(
    preview: TileNotificationPreview,
    style: SocialNotificationTileStyle,
    appIcon: ImageBitmap,
    count: Int,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.background(if (style == SocialNotificationTileStyle.Messenger) MESSENGER_TILE_BLUE else FACEBOOK_TILE_BLUE)) {
        val wide = maxWidth > maxHeight * 1.4f
        val inset = if (wide) 12.dp else 8.dp
        if (style == SocialNotificationTileStyle.Facebook) {
            // Newest first; older ones come from other active Facebook notifications.
            val items = preview.messages.filter { it.text.isNotBlank() && it.text != "New notification" }
                .reversed().ifEmpty { listOf(TilePreviewMessage(preview.title, preview.text)) }
            var index by remember(items) { mutableIntStateOf(0) }
            if (items.size > 1) LaunchedEffect(items) {
                while (true) { delay(4_500); index = (index + 1) % items.size }
            }
            AnimatedContent(index, Modifier.fillMaxSize(), transitionSpec = {
                (slideInVertically { it / 3 } + fadeIn()) togetherWith (slideOutVertically { -it / 3 } + fadeOut())
            }, label = "facebookTileCycle") { shown ->
                val item = items[shown.coerceIn(items.indices)]
                val newest = shown == 0
                Box(Modifier.fillMaxSize()) {
                    if (newest) preview.image?.let {
                        Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
                    }
                    Row(Modifier.fillMaxWidth().padding(start = inset, top = inset, end = inset, bottom = 30.dp),
                        verticalAlignment = Alignment.Top) {
                        if (newest) preview.avatar?.let {
                            Image(it.asImageBitmap(), null, Modifier.size(if (wide) 40.dp else 32.dp), contentScale = ContentScale.Crop)
                            Spacer(Modifier.width(8.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            val sender = item.sender?.takeIf { it.isNotBlank() && it != item.text }
                            if (sender != null) Text(sender, color = Color.White, fontFamily = MetroRegular,
                                fontSize = if (wide) 16.sp else 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.text, color = Color.White.copy(alpha = 0.94f), fontFamily = MetroRegular,
                                fontSize = if (wide) 14.sp else 12.sp,
                                maxLines = if (sender != null) (if (wide) 3 else 4) else (if (wide) 4 else 5),
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        } else {
            val latest = preview.messages.lastOrNull()
            val sender = latest?.sender?.takeIf { it.isNotBlank() } ?: preview.title.orEmpty()
            val message = latest?.text?.takeIf { it.isNotBlank() } ?: preview.text
            Column(Modifier.fillMaxSize().padding(inset)) {
                if (sender.isNotBlank()) Text(sender, color = Color.White, fontFamily = MetroRegular,
                    fontSize = if (wide) 16.sp else 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (message.isNotBlank() && message != sender) {
                    Spacer(Modifier.height(4.dp))
                    Text(message, color = Color.White.copy(alpha = 0.94f), fontFamily = MetroRegular,
                        fontSize = if (wide) 14.sp else 12.sp, maxLines = if (wide) 4 else 5,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(end = inset, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Image(appIcon, null, Modifier.size(if (wide) 25.dp else 22.dp), contentScale = ContentScale.Fit)
            if (count > 0) Text(if (count > 99) "99+" else count.toString(), color = Color.White,
                fontFamily = MetroRegular, fontSize = if (wide) 18.sp else 16.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

internal val FACEBOOK_TILE_BLUE = Color(0xFF3B5998)
internal val MESSENGER_TILE_BLUE = Color(0xFF4267B2)

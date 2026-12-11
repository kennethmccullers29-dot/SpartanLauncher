package com.ken1dot.spartanlauncher

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val SPARTAN_TUBE_PACKAGE = "com.ken1dot.spartantub"
private val TUBE_TILE_URI = Uri.parse("content://$SPARTAN_TUBE_PACKAGE.tile/newest")

internal data class TubeVideo(val url: String, val title: String, val uploader: String, val thumbnail: ImageBitmap)

/** SpartanTube's newest subscription video, read again each time Start comes to rest; null when it has none. */
@Composable
internal fun rememberTubeVideo(active: Boolean): TubeVideo? {
    val context = LocalContext.current
    var video by remember { mutableStateOf<TubeVideo?>(null) }
    LaunchedEffect(active) {
        if (active) video = withContext(Dispatchers.IO) { loadTubeVideo(context, video) }
    }
    return video
}

private fun loadTubeVideo(context: Context, current: TubeVideo?): TubeVideo? = runCatching {
    val resolver = context.contentResolver
    resolver.query(TUBE_TILE_URI, null, null, null, null)?.use { c ->
        if (!c.moveToFirst()) return@use null
        val url = c.getString(c.getColumnIndexOrThrow("url"))
        if (url == current?.url) return@use current
        val thumbnail = resolver.openInputStream(TUBE_TILE_URI)?.use(BitmapFactory::decodeStream) ?: return@use null
        TubeVideo(url, c.getString(c.getColumnIndexOrThrow("title")), c.getString(c.getColumnIndexOrThrow("uploader")),
            thumbnail.asImageBitmap())
    }
}.getOrNull() // An older SpartanTube without the provider just keeps the logo.

/** The WP YouTube tile: nothing but the logo, large, on white. Small tiles only fit the red half. */
@Composable
internal fun TubeTileFront(small: Boolean, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.background(Color.White), contentAlignment = Alignment.Center) {
        val tile = maxWidth
        // Sized from the tile, not the font setting, so the logo always spans the same share of it.
        val size = with(LocalDensity.current) { (tile / if (small) 2f else 4.1f).toSp() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!small) LogoText("Spartan", Color(0xFF212121), size)
            LogoText("Tube", Color.White, size, Modifier.padding(start = tile * .008f)
                .background(Color(0xFFC81E1E), RoundedCornerShape(26))
                .padding(horizontal = tile * .022f, vertical = tile * .006f))
        }
    }
}

/** League Gothic: the free revival of Alternate Gothic, which the old YouTube logo was drawn from. */
private val TubeLogoFont = FontFamily(Font(R.font.league_gothic))

@Composable
private fun LogoText(text: String, color: Color, size: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) =
    Text(text, modifier, color = color, fontFamily = TubeLogoFont, fontSize = size, lineHeight = size * 1.1f, maxLines = 1, softWrap = false)

@Composable
internal fun TubeTileBack(video: TubeVideo, modifier: Modifier = Modifier) {
    Box(modifier) {
        Image(video.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, .4f to Color.Black.copy(alpha = .65f), 1f to Color.Black.copy(alpha = .85f)))
                .padding(start = 10.dp, end = 10.dp, top = 24.dp, bottom = 8.dp)
        ) {
            Text(video.title, color = Color.White, fontFamily = MetroRegular, fontSize = 14.sp, lineHeight = 17.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (video.uploader.isNotBlank()) Text(video.uploader, color = Color.White.copy(alpha = .75f),
                fontFamily = MetroRegular, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

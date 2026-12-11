package com.ken1dot.spartanlauncher

import android.content.Context
import android.graphics.BitmapFactory
import android.util.AtomicFile
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URI

/** WP8.1 "Show more Tiles": six small columns on Start when on, four (bigger tiles) when off. */
internal object StartGrid {
    var moreTiles by mutableStateOf(true)
        private set

    val columns get() = if (moreTiles) 6 else 4

    fun load(context: Context) {
        moreTiles = context.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean(KEY, true)
    }

    fun save(context: Context, value: Boolean) {
        moreTiles = value
        context.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }

    private const val KEY = "launcher_show_more_tiles"
}

/** The "Show more Tiles" block of start+theme: explanation, switch, and the phone drawing. */
@Composable
internal fun ClassicShowMoreTiles(accentColor: Color) {
    val context = LocalContext.current
    Text("You can change the size and number of Tiles available on your start screen.",
        Modifier.padding(top = 14.dp), color = Color.White, fontFamily = MetroRegular, fontSize = 17.sp, lineHeight = 22.sp)
    Text("Show more Tiles", Modifier.padding(top = 6.dp), color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
    MetroToggle(checked = StartGrid.moreTiles, onCheckedChange = { StartGrid.save(context, it) },
        modifier = Modifier.fillMaxWidth(), startPadding = 0.dp)
    MoreTilesPhone(StartGrid.columns, accentColor)
}

/** WP8.1's drawing: the top of a phone outline with a few Start tiles at the chosen density. */
@Composable
private fun MoreTilesPhone(columns: Int, accent: Color) {
    Canvas(Modifier.fillMaxWidth().height(190.dp).clipToBounds().semantics {
        contentDescription = "Start with $columns columns of small tiles"
    }) {
        val stroke = 2.dp.toPx()
        val outer = 12.dp.toPx()
        val inset = 9.dp.toPx()
        // Open-bottomed phone: draw tall rounded rects and let the canvas cut them off.
        clipRect {
            drawRoundRect(Color.White, Offset(stroke / 2, stroke / 2), Size(size.width - stroke, size.height * 2),
                CornerRadius(outer * 2), style = Stroke(stroke))
            drawRoundRect(Color.White, Offset(inset, inset), Size(size.width - inset * 2, size.height * 2),
                CornerRadius(outer * 1.4f), style = Stroke(stroke))
        }
        val speakerW = size.width * 0.22f
        drawLine(Color.White, Offset((size.width - speakerW) / 2, 33.dp.toPx()),
            Offset((size.width + speakerW) / 2, 33.dp.toPx()), 4.dp.toPx())
        val screenLeft = 24.dp.toPx()
        val screenTop = 52.dp.toPx()
        val screenWidth = size.width - screenLeft * 2
        drawRect(Color.White, Offset(screenLeft, screenTop), Size(screenWidth, size.height * 2), style = Stroke(stroke))
        val pad = 8.dp.toPx()
        val gap = 4.dp.toPx()
        val cell = (screenWidth - pad * 2 - gap * (columns - 1)) / columns
        fun tile(col: Int, row: Int, span: Int) {
            val x = screenLeft + pad + col * (cell + gap)
            val y = screenTop + pad + row * (cell + gap)
            val side = cell * span + gap * (span - 1)
            drawRect(accent, Offset(x, y), Size(side, side))
        }
        // Four small tiles and a medium, then whatever room more columns leave.
        tile(0, 0, 1); tile(1, 0, 1); tile(0, 1, 1); tile(1, 1, 1); tile(2, 0, 2)
        for (col in 4 until columns) { tile(col, 0, 1); tile(col, 1, 1) }
        for (col in 0 until columns step 2) tile(col, 2, 2)
    }
}

/** WP8.1's "CHOOSE PICTURE" albums page: your own photos, or the built-in backgrounds. */
@Composable
internal fun ClassicChoosePicture(backgroundCover: ImageBitmap?, onCameraRoll: () -> Unit, onBackgrounds: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 16.dp)) {
        PickerCaption("CHOOSE PICTURE")
        PickerTitle("albums")
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AlbumTile("Camera Roll", null, Modifier.weight(1f), onCameraRoll)
            AlbumTile("Backgrounds", backgroundCover, Modifier.weight(1f), onBackgrounds)
        }
    }
}

@Composable
private fun AlbumTile(label: String, cover: ImageBitmap?, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.aspectRatio(1f).background(Color(0xFF3A3A3A)).metroTilt(onClick = onClick)
        .semantics { contentDescription = label }) {
        cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Text(label, Modifier.align(Alignment.BottomStart).padding(8.dp), color = Color.White,
            fontFamily = MetroRegular, fontSize = 15.sp)
    }
}

@Composable
private fun PickerCaption(text: String) = Text(text, Modifier.padding(top = 13.dp), color = Color.White,
    fontFamily = MetroRegular, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun PickerTitle(text: String) = Text(text, color = Color.White, fontFamily = MetroRegular,
    fontWeight = FontWeight.Light, fontSize = 50.sp, lineHeight = 58.sp, maxLines = 1)

/** One Bing archive picture: a small portrait for the grid and the full phone-size image. */
internal data class StartBackground(val thumbUrl: String, val fullUrl: String, val title: String)

/** Bing's recent images, kept for the session so going back and forth doesn't refetch. */
internal object StartBackgrounds {
    var items by mutableStateOf<List<StartBackground>>(emptyList())
    val thumbs = mutableStateMapOf<String, ImageBitmap>()
    var error by mutableStateOf<String?>(null)

    suspend fun load() = withContext(Dispatchers.IO) {
        if (items.isNotEmpty()) return@withContext
        error = null
        // The archive serves at most 8 per request; two pages cover about the last two weeks.
        items = runCatching {
            listOf(0, 8).flatMap { idx ->
                val root = JSONObject(String(bingBytes(
                    "https://www.bing.com/HPImageArchive.aspx?format=js&idx=$idx&n=8&mkt=en-US", 256 * 1024), Charsets.UTF_8))
                val images = root.getJSONArray("images")
                (0 until images.length()).mapNotNull { i ->
                    val item = images.getJSONObject(i)
                    if (!item.optBoolean("wp", true)) return@mapNotNull null
                    val base = URI("https://www.bing.com").resolve(item.getString("urlbase"))
                    if (base.scheme != "https" || base.host != "www.bing.com" || base.userInfo != null) return@mapNotNull null
                    StartBackground("${base}_480x800.jpg", "${base}_1080x1920.jpg", item.optString("copyright"))
                }
            }.distinctBy { it.fullUrl }
        }.getOrElse { error = "Backgrounds aren't available right now. Check your connection."; emptyList() }
    }

    suspend fun thumb(item: StartBackground) = withContext(Dispatchers.IO) {
        if (item.thumbUrl in thumbs) return@withContext
        runCatching {
            val bytes = bingBytes(item.thumbUrl, 1024 * 1024)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 2 })
                ?.asImageBitmap()
        }.getOrNull()?.let { thumbs[item.thumbUrl] = it }
    }

    /** Saves the full image where the launcher keeps its own Start background. */
    suspend fun download(context: Context, item: StartBackground): File = withContext(Dispatchers.IO) {
        val bytes = bingBytes(item.fullUrl, 8 * 1024 * 1024)
        if (!looksLikeImage(bytes)) throw java.io.IOException("Not an image")
        val file = File(context.filesDir, "start-background.jpg")
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try { out.write(bytes); atomic.finishWrite(out) } catch (e: java.io.IOException) { atomic.failWrite(out); throw e }
        file
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }
}

/** WP8.1's "backgrounds" album: a grid of pictures framed in the accent colour; tap one to use it. */
@Composable
internal fun ClassicBackgrounds(accentColor: Color, onPicked: (File) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { StartBackgrounds.load() }
    Column(Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 16.dp)
        .verticalScroll(rememberScrollState())) {
        PickerCaption("CHOOSE PICTURE")
        PickerTitle("backgrounds")
        (status ?: StartBackgrounds.error ?: if (StartBackgrounds.items.isEmpty()) "Loading…" else null)?.let {
            Text(it, Modifier.padding(top = 8.dp), color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
        }
        Spacer(Modifier.height(16.dp))
        StartBackgrounds.items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { item ->
                    LaunchedEffect(item) { StartBackgrounds.thumb(item) }
                    Box(Modifier.weight(1f).aspectRatio(1f).border(2.dp, accentColor).padding(2.dp)
                        .background(Color(0xFF262626))
                        .semantics { contentDescription = item.title.ifBlank { "Background" } }
                        .metroTilt(enabled = !saving) {
                            saving = true
                            status = "Getting picture…"
                            scope.launch {
                                runCatching { StartBackgrounds.download(context, item) }
                                    .onSuccess { status = null; onPicked(it) }
                                    .onFailure { status = "Couldn't get that picture. Try again." }
                                saving = false
                            }
                        }) {
                        StartBackgrounds.thumbs[item.thumbUrl]?.let {
                            Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

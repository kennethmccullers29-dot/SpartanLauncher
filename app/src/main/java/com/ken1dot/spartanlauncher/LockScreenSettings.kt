package com.ken1dot.spartanlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import fluent.ui.system.icons.FluentIcons
import fluent.ui.system.icons.filled.Add
import fluent.ui.system.icons.filled.AppsList
import fluent.ui.system.icons.filled.Call
import fluent.ui.system.icons.filled.CalendarLtr
import fluent.ui.system.icons.filled.Chat
import fluent.ui.system.icons.filled.Mail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import io.github.youndie.kvadrant.components.KvadrantButton

internal const val LOCK_WALLPAPER_MODE = "lock_wallpaper_mode" // start | photo | bing
internal const val LOCK_WALLPAPER_FILE = "lock-wallpaper.jpg"

private fun lockFile(context: Context) = File(context.filesDir, LOCK_WALLPAPER_FILE)

private data class LockQuickStatusApp(val packageName: String, val label: String, val icon: ImageBitmap)

private fun quickStatusGlyph(packageName: String): ImageVector? = when {
    "phone" in packageName || "dialer" in packageName || "telecom" in packageName -> FluentIcons.Filled.Call
    "messag" in packageName || "sms" in packageName || "mms" in packageName -> FluentIcons.Filled.Chat
    "mail" in packageName || "outlook" in packageName || "gmail" in packageName -> FluentIcons.Filled.Mail
    "calendar" in packageName -> FluentIcons.Filled.CalendarLtr
    else -> null
}

@Composable
private fun QuickStatusAppOption(app: LockQuickStatusApp, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(40.dp).metroTilt(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart) {
        Text(app.label, color = Color.White, fontFamily = MetroRegular, fontSize = 18.sp, maxLines = 1)
    }
}

private fun loadPreview(context: Context, mode: String): ImageBitmap? = try {
    val file = when (mode) {
        "photo" -> lockFile(context)
        "bing" -> File(context.filesDir, "bing-wallpaper.jpg")
        else -> null
    }
    if (file != null && file.isFile) ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { d, info, _ ->
        d.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 600))
    }.asImageBitmap()
    else context.getSharedPreferences("launcher", 0).getString("launcher_wallpaper_uri", null)?.let { uri ->
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))) { d, info, _ ->
            d.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 600))
        }.asImageBitmap()
    }
} catch (_: Exception) { null }

@Composable
internal fun LockScreenSettings() {
    val context = LocalContext.current
    val classic = LocalClassicSettings.current
    val preferences = remember(context) { context.getSharedPreferences("launcher", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(preferences.getBoolean("lock_zune_text_enabled", false)) }
    var mode by remember { mutableStateOf(preferences.getString(LOCK_WALLPAPER_MODE, "start") ?: "start") }
    var quickStatusApps by remember { mutableStateOf(lockCall(context, "get")?.getStringArray("quickStatusApps")?.toList().orEmpty()) }
    var quickStatusPickerSlot by remember { mutableIntStateOf(-1) }
    var installedQuickApps by remember { mutableStateOf<List<LockQuickStatusApp>>(emptyList()) }
    var loadingQuickApps by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var cropping by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    fun apply(newMode: String) {
        mode = newMode
        preferences.edit().putString(LOCK_WALLPAPER_MODE, newMode).apply()
        context.contentResolver.notifyChange(AccentColorProvider.WALLPAPER_URI, null)
        context.contentResolver.notifyChange(AccentColorProvider.LOCK_SETTINGS_URI, null)
        revision++
    }
    fun saveQuickStatusApps(packages: List<String>) {
        val updated = packages.distinct().take(5)
        val result = lockCall(context, "setQuickStatusApps", extras = android.os.Bundle().apply {
            putStringArrayList("packages", ArrayList(updated))
        })
        if (result?.getBoolean("ok") == true) quickStatusApps = updated
        else status = "Couldn't update SpartanLock quick status apps"
    }
    fun openQuickStatusPicker(slot: Int) {
        quickStatusPickerSlot = slot
        if (installedQuickApps.isEmpty()) scope.launch {
            loadingQuickApps = true
            installedQuickApps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                pm.getInstalledApplications(0).asSequence()
                    .filter { it.packageName != context.packageName && it.packageName != "com.ken1dot.spartanlock" }
                    .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                    .mapNotNull { app -> runCatching {
                        LockQuickStatusApp(app.packageName, pm.getApplicationLabel(app).toString(),
                            pm.getApplicationIcon(app).toBitmap(72, 72).asImageBitmap())
                    }.getOrNull() }
                    .sortedBy { it.label.lowercase() }
                    .toList()
            }
            loadingQuickApps = false
        }
    }
    LaunchedEffect(mode, revision) {
        if (mode == "bing" && !File(context.filesDir, "bing-wallpaper.jpg").isFile) {
            status = "Getting today's Bing image…"
            status = runCatching { loadBingWallpaper(context, false); null }.getOrElse { "Bing is unavailable right now" }
        }
        preview = withContext(Dispatchers.IO) { loadPreview(context, mode) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            cropping = withContext(Dispatchers.IO) {
                runCatching {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        d.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 3000))
                    }
                }.getOrNull()
            }
            if (cropping == null) status = "Couldn't open that photo"
        }
    }

    @Composable
    fun NowPlaying() {
        if (classic) {
            LockLabel("Show artist when playing music")
            MetroToggle(checked = enabled, onCheckedChange = {
                enabled = it
                preferences.edit().putBoolean("lock_zune_text_enabled", it).apply()
                context.contentResolver.notifyChange(AccentColorProvider.LOCK_SETTINGS_URI, null)
            }, modifier = Modifier.fillMaxWidth(), startPadding = 0.dp)
            return
        }
        SettingsSectionHeading("Now playing", Modifier.padding(top = 12.dp))
        Column {
            Text("Zune animated text", color = if (classic) SettingsSecondary else Color.White,
                fontFamily = MetroRegular, fontSize = 16.sp)
            Text(if (classic) "Animate the artist and track name" else "Moving artist and song text in SpartanLock while music plays",
                color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
            MetroToggle(checked = enabled, onCheckedChange = {
                enabled = it
                preferences.edit().putBoolean("lock_zune_text_enabled", it).apply()
                context.contentResolver.notifyChange(AccentColorProvider.LOCK_SETTINGS_URI, null)
            }, modifier = if (classic) Modifier.fillMaxWidth() else Modifier, startPadding = 0.dp)
        }
    }

    @Composable
    fun QuickStatus() {
        if (classic) LockLabel("Choose apps to show quick status")
        else {
            SettingsSectionHeading("Quick status", Modifier.padding(top = 12.dp))
            Text("Choose apps to show quick status", color = Color.White, fontFamily = MetroRegular, fontSize = 15.sp)
        }
        Row(
            modifier = if (classic) Modifier.fillMaxWidth() else Modifier,
            horizontalArrangement = if (classic) Arrangement.SpaceBetween else Arrangement.spacedBy(6.dp)
        ) {
            repeat(5) { slot ->
                val packageName = quickStatusApps.getOrNull(slot)
                val app = installedQuickApps.firstOrNull { it.packageName == packageName }
                val glyph = packageName?.let(::quickStatusGlyph)
                val frame = if (classic) Modifier.border(2.dp, ClassicSettingsBorder)
                    else Modifier.background(Color(0xFF333333))
                Box(Modifier.size(48.dp).then(frame).metroTilt { openQuickStatusPicker(slot) },
                    contentAlignment = Alignment.Center) {
                    when {
                        glyph != null -> Icon(glyph, contentDescription = packageName, tint = Color.White, modifier = Modifier.size(23.dp))
                        app != null -> Image(app.icon, app.label, Modifier.size(25.dp))
                        packageName != null -> Icon(FluentIcons.Filled.AppsList, contentDescription = packageName, tint = Color.White, modifier = Modifier.size(23.dp))
                        else -> Icon(FluentIcons.Filled.Add, contentDescription = "Add quick status app", tint = Color.White, modifier = Modifier.size(25.dp))
                    }
                }
            }
        }
        Text(if (classic) "Leave all slots empty for recent alerts."
            else "Leave the slots empty to show the latest notification apps automatically.",
            color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 13.sp)
    }

    val backgrounds = listOf("start", "photo", "bing")
    fun pickBackground(index: Int) {
        val key = backgrounds[index]
        if (key == "photo" && !lockFile(context).isFile) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
            apply(key)
        }
    }
    if (classic) {
        // WP8.1 order: background picker, then the photo with "change photo", then the status apps.
        LockLabel("Background", top = 0.dp)
        SettingsPicker(listOf("Same as Start", "Photo", "Bing"), backgrounds.indexOf(mode), "Same as Start", onSelect = ::pickBackground)
        Row(Modifier.padding(top = 6.dp)) {
            Box(Modifier.size(width = 84.dp, height = 150.dp).background(Color(0xFF3A3A3A))) {
                preview?.let { Image(it, "Lock screen background preview", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Text(java.text.SimpleDateFormat("h:mm", java.util.Locale.getDefault()).format(java.util.Date()),
                    Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 8.dp),
                    color = Color.White, fontFamily = MetroRegular, fontSize = 20.sp)
            }
            if (mode == "photo") ClassicSettingsButton("change photo", Modifier.padding(start = 14.dp).align(Alignment.Bottom)) {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        status?.let { Text(it, color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 13.sp) }
        QuickStatus()
        NowPlaying()
    } else {
    SettingsSectionHeading("Background")
    Box(Modifier.wallpaperPreviewFrame()) {
        preview?.let { Image(it, "Lock screen background preview", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 12.dp)) {
            Text(java.text.SimpleDateFormat("h:mm", java.util.Locale.getDefault()).format(java.util.Date()),
                color = Color.White, fontFamily = MetroRegular, fontSize = 21.sp)
            Text(java.text.SimpleDateFormat("EEEE, MMMM d", java.util.Locale.getDefault()).format(java.util.Date()),
                color = Color.White, fontFamily = MetroRegular, fontSize = 9.sp)
        }
    }
    SettingsPicker(listOf("Same as Start", "Photo", "Bing"), backgrounds.indexOf(mode), "Same as Start", onSelect = ::pickBackground)
    Text(when (mode) {
        "photo" -> "Use your chosen photo as the lock screen background."
        "bing" -> "Use today's Bing image as the lock screen background."
        else -> "Use the same wallpaper as Start."
    }, color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 13.sp)
    if (mode == "photo") {
        Box(Modifier.background(Color(0xFF333333)).metroTilt {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.padding(horizontal = 18.dp, vertical = 8.dp)) { Text("Browse", color = Color.White, fontFamily = MetroRegular, fontSize = 15.sp) }
    }
    status?.let { Text(it, color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 13.sp) }

    QuickStatus()
    NowPlaying()
    }

    cropping?.let { source ->
        LockCropDialog(source, onCancel = { cropping = null }) { cropped ->
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val tmp = File(context.filesDir, "$LOCK_WALLPAPER_FILE.tmp")
                        tmp.outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                        require(tmp.renameTo(lockFile(context)))
                    }.isSuccess
                }
                cropping = null
                if (ok) { status = null; apply("photo") } else status = "Couldn't save the photo"
            }
        }
    }

    if (quickStatusPickerSlot >= 0) {
        Dialog(onDismissRequest = { quickStatusPickerSlot = -1 }, properties = DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false
        )) {
            if (loadingQuickApps) {
                Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                    Text("Loading apps…", color = Color.White, fontFamily = MetroRegular, fontSize = 16.sp)
                }
            } else {
                Column(Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, top = 62.dp, bottom = 30.dp)) {
                    fun selectApp(app: LockQuickStatusApp) {
                        val updated = quickStatusApps.toMutableList()
                        val priorIndex = updated.indexOf(app.packageName)
                        if (priorIndex >= 0) updated.removeAt(priorIndex)
                        val target = (quickStatusPickerSlot - if (priorIndex in 0 until quickStatusPickerSlot) 1 else 0)
                            .coerceIn(0, updated.size)
                        updated.add(target, app.packageName)
                        saveQuickStatusApps(updated)
                        quickStatusPickerSlot = -1
                    }
                    Box(
                        Modifier.fillMaxWidth().height(40.dp)
                            .metroTilt {
                                saveQuickStatusApps(quickStatusApps.filterIndexed { index, _ -> index != quickStatusPickerSlot })
                                quickStatusPickerSlot = -1
                            }.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text("none", color = Color.White, fontFamily = MetroRegular, fontSize = 18.sp)
                    }
                    installedQuickApps.forEach { app -> QuickStatusAppOption(app) { selectApp(app) } }
                }
            }
        }
    }
}

/** W10M "crop" page: drag and pinch the photo inside the phone frame, then accept or cancel. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LockCropDialog(source: Bitmap, onCancel: () -> Unit, onDone: (Bitmap) -> Unit) {
    val image = remember(source) { source.asImageBitmap() }
    var frame by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Adjust photo", color = Color.White, fontFamily = MetroRegular, fontSize = 18.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Box(Modifier.metroTilt {
                    scale = 1f
                    offset = androidx.compose.ui.geometry.Offset.Zero
                }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text("Reset", color = Color.White, fontFamily = MetroRegular, fontSize = 14.sp)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                .onSizeChanged { frame = it }.clipToBounds().border(1.dp, Color(0xFF555555))
                .pointerInput(source) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f); offset += pan
                    }
                }) {
                // Base fill: the photo covers the frame (Crop), then user scale/offset on top.
                val base = if (frame.width == 0) 1f else maxOf(frame.width.toFloat() / source.width, frame.height.toFloat() / source.height)
                val maxX = ((source.width * base * scale) - frame.width) / 2f
                val maxY = ((source.height * base * scale) - frame.height) / 2f
                val ox = offset.x.coerceIn(-maxX.coerceAtLeast(0f), maxX.coerceAtLeast(0f))
                val oy = offset.y.coerceIn(-maxY.coerceAtLeast(0f), maxY.coerceAtLeast(0f))
                Image(image, "Photo to crop", Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = ox; translationY = oy },
                    contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.Transparent, 0.62f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f))))
                Column(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 24.dp)) {
                    Text("12:00", color = Color.White.copy(alpha = .9f), fontFamily = MetroRegular,
                        fontSize = 64.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Light)
                    Text(java.text.SimpleDateFormat("EEEE, MMMM d", java.util.Locale.getDefault()).format(java.util.Date()),
                        color = Color.White.copy(alpha = .9f), fontFamily = MetroRegular, fontSize = 16.sp)
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).background(Color(0xFF1A1A1A))
                .padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Drag to position · Pinch to zoom", Modifier.weight(1f), color = SettingsSecondary,
                    fontFamily = MetroRegular, fontSize = 12.sp)
                AppBarButton("×", "Cancel", onCancel)
                AppBarButton("✓", "Use photo") {
                    if (frame.width > 0) {
                        // Map the visible frame back into source pixels.
                        val base = maxOf(frame.width.toFloat() / source.width, frame.height.toFloat() / source.height)
                        val s = base * scale
                        val maxX = ((source.width * s) - frame.width) / 2f
                        val maxY = ((source.height * s) - frame.height) / 2f
                        val ox = offset.x.coerceIn(-maxX.coerceAtLeast(0f), maxX.coerceAtLeast(0f))
                        val oy = offset.y.coerceIn(-maxY.coerceAtLeast(0f), maxY.coerceAtLeast(0f))
                        val visW = frame.width / s; val visH = frame.height / s
                        val cx = source.width / 2f - ox / s; val cy = source.height / 2f - oy / s
                        val left = (cx - visW / 2).toInt().coerceIn(0, source.width - 1)
                        val top = (cy - visH / 2).toInt().coerceIn(0, source.height - 1)
                        val w = visW.toInt().coerceAtMost(source.width - left).coerceAtLeast(1)
                        val h = visH.toInt().coerceAtMost(source.height - top).coerceAtLeast(1)
                        val crop = Bitmap.createBitmap(source, left, top, w, h)
                        val out = if (crop.height > 2400) Bitmap.createScaledBitmap(crop, crop.width * 2400 / crop.height, 2400, true) else crop
                        onDone(out)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppBarButton(glyph: String, label: String, onClick: () -> Unit) {
    Column(Modifier.metroTilt(onClick = onClick).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(40.dp).border(2.dp, Color.White, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            Text(glyph, color = Color.White, fontSize = 18.sp)
        }
        Text(label, color = Color.White, fontFamily = MetroRegular, fontSize = 11.sp)
    }
}
// LOCKWALL1

private val LOCK_SETTINGS = android.net.Uri.parse("content://com.ken1dot.spartanlock.settings")
private fun lockCall(context: Context, method: String, arg: String? = null, extras: android.os.Bundle? = null): android.os.Bundle? =
    runCatching { context.contentResolver.call(LOCK_SETTINGS, method, arg, extras) }.getOrNull()

/** SpartanLock's own settings (theme, Glance, TrueSight name, PIN), via SpartanLock's provider. */
@Composable
internal fun SpartanLockSettings(onOpenTrueSight: () -> Unit = {}) {
    val context = LocalContext.current
    var info by remember { mutableStateOf(lockCall(context, "get")) }
    if (info == null) {
        Text("Install or update SpartanLock to change these settings.", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
        return
    }
    val data = info!!
    val ids = data.getStringArray("themeIds").orEmpty()
    val titles = data.getStringArray("themeTitles").orEmpty()
    val classic = LocalClassicSettings.current
    LockLabel("Clock style")
    SettingsPicker(ids.mapIndexed { index, id -> titles.getOrElse(index) { id } },
        ids.indexOf(data.getString("theme")).coerceAtLeast(0), "Minimal") { index ->
        info = lockCall(context, "setTheme", ids[index])
    }
    LockLabel("Glance screen")
    Column {
        if (!classic) Text("Show the time and notifications on a dim black screen after the screen turns off",
            color = Color.White, fontFamily = MetroRegular, fontSize = 15.sp)
        MetroToggle(checked = data.getBoolean("glance"),
            onCheckedChange = { info = lockCall(context, "setGlance", it.toString()) },
            modifier = if (classic) Modifier.fillMaxWidth() else Modifier, startPadding = 0.dp)
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).metroTilt { onOpenTrueSight() }) {
        Column { Text(if (classic) "truesight" else "TrueSight", color = if (classic) Color.White else LocalSettingsAccent.current,
            fontFamily = MetroRegular, fontSize = if (classic) 28.sp else 16.sp)
            Text("Greeting name, PIN, face unlock", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp) }
    }
    val openAccessibility = {
        runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        Unit
    }
    if (classic) {
        LockLabel("SpartanLock needs its accessibility service on to show over the lock screen.")
        ClassicSettingsButton("accessibility settings", Modifier.padding(top = 4.dp), openAccessibility)
        return
    }
    SettingsSectionHeading("Accessibility", Modifier.padding(top = 12.dp))
    Text("SpartanLock needs its accessibility service on to show over the lock screen.", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
    Box(Modifier.padding(top = 4.dp)) { MetroBlockButton("Accessibility settings", onClick = openAccessibility) }
}

/** WP8.1 settings label: small grey text above its control. W10M keeps its section headings. */
@Composable
private fun LockLabel(text: String, top: androidx.compose.ui.unit.Dp = 12.dp) {
    if (LocalClassicSettings.current) Text(L(text), Modifier.padding(top = top), color = SettingsSecondary,
        fontFamily = MetroRegular, fontSize = 14.sp, lineHeight = 18.sp)
    else SettingsSectionHeading(text, Modifier.padding(top = top))
}

/** TrueSight's own page (W10M-style settings category): greeting name and PIN. */
@Composable
internal fun TrueSightSettings() {
    val context = LocalContext.current
    var info by remember { mutableStateOf(lockCall(context, "get")) }
    if (info == null) {
        Text("Install or update SpartanLock to change these settings.", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
        return
    }
    val data = info!!
    Text("TrueSight uses your phone's fingerprint or face unlock. The face on the lock screen looks for you, smiles when it recognizes you, and you can tap it to use your PIN.", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
    Text("Greeting name", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
    var name by remember { mutableStateOf(data.getString("name").orEmpty()) }
    MetroTextBox(name, { name = it.take(40); lockCall(context, "setName", name) }, password = false)

    SettingsSectionHeading(if (data.getBoolean("hasPin")) "PIN" else "PIN (not set)", Modifier.padding(top = 8.dp))
    Text("Asked when you swipe up or tap the TrueSight face.", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    if (data.getBoolean("hasPin")) {
        Text("Current PIN", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
        MetroTextBox(old, { old = it.filter(Char::isDigit).take(16) }, password = true)
    }
    Text("New PIN (4+ digits)", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
    MetroTextBox(new, { new = it.filter(Char::isDigit).take(16) }, password = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetroBlockButton(if (data.getBoolean("hasPin")) "Change" else "Set PIN") {
            val r = lockCall(context, "setPin", extras = android.os.Bundle().apply { putString("pin", new); putString("old", old) })
            msg = if (r?.getBoolean("ok") == true) "PIN saved" else "Check the current PIN and use 4 or more digits"
            if (r != null) info = r; old = ""; new = ""
        }
        if (data.getBoolean("hasPin")) MetroBlockButton("Remove") {
            val r = lockCall(context, "clearPin", extras = android.os.Bundle().apply { putString("old", old) })
            msg = if (r?.getBoolean("ok") == true) "PIN removed" else "That PIN is incorrect"
            if (r != null) info = r; old = ""; new = ""
        }
    }
    msg?.let { Text(it, color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 13.sp) }
}

@Composable
internal fun MetroBlockButton(label: String, onClick: () -> Unit) {
    if (LocalClassicSettings.current) {
        KvadrantButton(L(label), onClick)
        return
    }
    Box(Modifier.background(Color(0xFF333333)).metroTilt(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp)) {
        Text(label, color = Color.White, fontFamily = MetroRegular, fontSize = 15.sp)
    }
}

@Composable
private fun MetroTextBox(value: String, onChange: (String) -> Unit, password: Boolean) {
    androidx.compose.foundation.text.BasicTextField(value, onChange, singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(color = Color.Black, fontFamily = MetroRegular, fontSize = 17.sp),
        visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType =
            if (password) androidx.compose.ui.text.input.KeyboardType.NumberPassword else androidx.compose.ui.text.input.KeyboardType.Text),
        modifier = Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 8.dp, vertical = 8.dp))
}

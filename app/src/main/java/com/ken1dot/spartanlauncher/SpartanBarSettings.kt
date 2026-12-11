package com.ken1dot.spartanlauncher

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal const val SPARTAN_BAR_MODE_KEY = "spartan_bar_auto_connect"
private const val SPARTAN_BAR_BATTERY_PERCENTAGE_KEY = "spartan_bar_battery_percentage"
private const val SPARTAN_BAR_TRANSPARENT_KEY = "spartan_bar_transparent_background"
internal const val SPARTAN_BAR_NAV_ACCENT_KEY = "spartan_bar_navigation_accent"
private const val SPARTAN_BAR_PACKAGE = "com.ken1dot.spartanbar"
private val BAR_STATE_URI = Uri.parse("content://com.ken1dot.spartanbar.state/overlay")

internal object SpartanBarAccess {
    var autoConnect by mutableStateOf(true)
    var showBatteryPercentage by mutableStateOf(true)
    var transparentBackground by mutableStateOf(false)
    var navigationBarAccent by mutableStateOf(false)
    var enabled by mutableStateOf(false)
    /** Bottom of SpartanBar's top overlays in px (bar, plus call/live strip); 0 = unknown. */
    var insetPx by mutableStateOf(0)
}

/** Observe the actual overlay, rather than hiding system icons merely because the app is installed. */
@Composable
internal fun SpartanBarConnection(active: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(active, SpartanBarAccess.autoConnect) {
        if (!active || !SpartanBarAccess.autoConnect) {
            SpartanBarAccess.enabled = false
            return@LaunchedEffect
        }
        val updates = Channel<Unit>(Channel.CONFLATED)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { updates.trySend(Unit) }
        }
        var observing = false
        try {
            try {
                context.contentResolver.registerContentObserver(BAR_STATE_URI, false, observer)
                observing = true
            } catch (_: SecurityException) { }
            while (isActive) {
                val state = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.query(BAR_STATE_URI, null, null, null, null)?.use {
                            if (!it.moveToFirst()) null else {
                                val inset = it.getColumnIndex("inset")
                                (it.getInt(it.getColumnIndexOrThrow("active")) == 1) to
                                    (if (inset >= 0) it.getInt(inset) else 0)
                            }
                        }
                    } catch (_: RuntimeException) { null }
                }
                SpartanBarAccess.enabled = state?.first ?: false
                SpartanBarAccess.insetPx = state?.second ?: 0
                // Also recover if the companion process stops without sending a notification.
                withTimeoutOrNull(5_000) { updates.receive() }
            }
        } finally {
            if (observing) context.contentResolver.unregisterContentObserver(observer)
            updates.close()
        }
    }
}

internal fun sendSpartanBarAppearance(context: Context, color: Int) {
    context.sendBroadcast(Intent("com.ken1dot.spartanbar.SET_APPEARANCE")
        .setComponent(android.content.ComponentName(SPARTAN_BAR_PACKAGE,
            "$SPARTAN_BAR_PACKAGE.StatusBarAppearanceReceiver"))
        .putExtra("source_package", context.packageName)
        .putExtra("color", color)
        .putExtra("dark_icons", false)
        .putExtra("show_battery_percentage", SpartanBarAccess.showBatteryPercentage)
        .putExtra("navigation_bar_accent", SpartanBarAccess.navigationBarAccent)
        .putExtra("transparent_background", SpartanBarAccess.transparentBackground))
}

private fun sendBarTransparency(context: Context, enabled: Boolean) {
    SpartanBarAccess.transparentBackground = enabled
    context.sendBroadcast(Intent("com.ken1dot.spartanbar.SET_APPEARANCE")
        .setComponent(android.content.ComponentName(SPARTAN_BAR_PACKAGE,
            "$SPARTAN_BAR_PACKAGE.StatusBarAppearanceReceiver"))
        .putExtra("source_package", context.packageName)
        .putExtra("color", android.graphics.Color.BLACK)
        .putExtra("transparent_background", enabled))
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun Modifier.launcherSystemPadding(scrollBehindStatusBar: Boolean = false): Modifier {
    val safe = WindowInsets.safeDrawing
    if (!SpartanBarAccess.enabled) return windowInsetsPadding(safe)
    if (scrollBehindStatusBar) {
        return windowInsetsPadding(safe.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
    }
    val statusBars = WindowInsets.statusBarsIgnoringVisibility
    // Older SpartanBar builds do not report the live activity strip's height.
    val overlayTop = SpartanBarAccess.insetPx.takeIf { it > 0 } ?: with(LocalDensity.current) {
        statusBars.getTop(this) + 26.dp.roundToPx()
    }
    return windowInsetsPadding(safe.union(statusBars).union(WindowInsets(top = overlayTop)))
}

/** Start's top clearance belongs inside the scrollable content, so it scrolls away. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun launcherStartTopSpacing(): Dp = if (SpartanBarAccess.enabled) {
    with(LocalDensity.current) {
        maxOf(
            WindowInsets.safeDrawing.getTop(this),
            WindowInsets.statusBarsIgnoringVisibility.getTop(this)
        ).toDp()
    }
} else 0.dp

@Composable
internal fun SpartanBarSettings(accentColor: Color) {
    val context = LocalContext.current
    val classic = LocalClassicSettings.current
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Accent on navigation bar", color = Color.White, fontFamily = MetroRegular, fontSize = 18.sp)
                Text(if (classic) "Tint the bottom buttons’ background" else "Use the Launcher accent behind the bottom buttons",
                    color = SettingsSecondary,
                    fontFamily = MetroRegular, fontSize = 14.sp)
            }
            MetroToggle(checked = SpartanBarAccess.navigationBarAccent, onCheckedChange = { enabled ->
                context.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
                    .putBoolean(SPARTAN_BAR_NAV_ACCENT_KEY, enabled).apply()
                SpartanBarAccess.navigationBarAccent = enabled
            })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Transparent status bar", color = Color.White, fontFamily = MetroRegular, fontSize = 18.sp)
                Text(if (classic) "Show the app behind the bar" else "Show the app behind SpartanBar’s status bar",
                    color = SettingsSecondary,
                    fontFamily = MetroRegular, fontSize = 14.sp)
            }
            MetroToggle(
                checked = SpartanBarAccess.transparentBackground,
                onCheckedChange = { enabled ->
                    context.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
                        .putBoolean(SPARTAN_BAR_TRANSPARENT_KEY, enabled).apply()
                    sendBarTransparency(context, enabled)
                },
                colors = SwitchDefaults.colors(checkedTrackColor = accentColor, checkedThumbColor = Color.White)
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Show battery percentage", color = Color.White, fontFamily = MetroRegular, fontSize = 18.sp)
                Text("In SpartanBar’s status bar", color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
            }
            MetroToggle(
                checked = SpartanBarAccess.showBatteryPercentage,
                onCheckedChange = {
                    context.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
                        .putBoolean(SPARTAN_BAR_BATTERY_PERCENTAGE_KEY, it).apply()
                    SpartanBarAccess.showBatteryPercentage = it
                },
                colors = SwitchDefaults.colors(checkedTrackColor = accentColor, checkedThumbColor = Color.White)
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Connect to SpartanBar", color = Color.White, fontFamily = MetroRegular, fontSize = 20.sp)
                Text(if (SpartanBarAccess.enabled) "Connected · transparent on Start"
                    else if (classic) "Android status bar is visible"
                    else "Android’s status bar stays visible until SpartanBar is running.",
                    color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 14.sp)
            }
            MetroToggle(
                checked = SpartanBarAccess.autoConnect,
                onCheckedChange = {
                    context.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
                        .putBoolean(SPARTAN_BAR_MODE_KEY, it).apply()
                    SpartanBarAccess.autoConnect = it
                },
                colors = SwitchDefaults.colors(checkedTrackColor = accentColor, checkedThumbColor = Color.White)
            )
        }
        TextButton(onClick = {
            context.packageManager.getLaunchIntentForPackage(SPARTAN_BAR_PACKAGE)?.let(context::startActivity)
        }) { Text("Open SpartanBar", color = accentColor, fontFamily = MetroRegular) }
    }
}

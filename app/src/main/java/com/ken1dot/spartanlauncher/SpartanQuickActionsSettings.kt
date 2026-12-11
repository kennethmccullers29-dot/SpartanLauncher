package com.ken1dot.spartanlauncher

import android.net.Uri
import android.os.Bundle
import android.content.ComponentName
import android.content.Intent
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

private data class QuickActionOption(val id: String, val title: String, val icon: Int)
private data class QuickSettingsTileOption(val component: String, val title: String, val packageName: String)

private val quickActionOptions = listOf(
    QuickActionOption("airplane", "Airplane mode", R.drawable.ic_quick_action_airplane),
    QuickActionOption("cellular", "Cellular", R.drawable.ic_quick_action_cellular),
    QuickActionOption("wifi", "Wi-Fi", R.drawable.ic_quick_action_wifi),
    QuickActionOption("quiet", "Quiet hours", R.drawable.ic_quick_action_quiet),
    QuickActionOption("vibrate", "Vibrate", R.drawable.ic_quick_action_vibrate),
    QuickActionOption("hotspot", "Mobile hotspot", R.drawable.ic_quick_action_hotspot),
    QuickActionOption("rotation", "Rotation lock", R.drawable.ic_quick_action_rotation),
    QuickActionOption("bluetooth", "Bluetooth", R.drawable.ic_quick_action_bluetooth),
    QuickActionOption("location", "Location", R.drawable.ic_quick_action_location),
    QuickActionOption("brightness", "Brightness", R.drawable.ic_quick_action_brightness),
    QuickActionOption("battery_saver", "Battery saver", R.drawable.ic_quick_action_battery_saver),
    QuickActionOption("flashlight", "Flashlight", R.drawable.ic_quick_action_flashlight),
    QuickActionOption("camera", "Camera", R.drawable.ic_quick_action_camera),
    QuickActionOption("connect", "Connect", R.drawable.ic_quick_action_connect),
    QuickActionOption("project", "Project", R.drawable.ic_quick_action_project),
    QuickActionOption("third_party_tile", "Third-party tile", R.drawable.ic_quick_action_settings),
    QuickActionOption("settings", "All settings", R.drawable.ic_quick_action_settings)
)

private val defaultQuickActionIds = quickActionOptions.map { it.id }
private val defaultQuickActionOrder = listOf(
    "connect", "battery_saver", "flashlight", "project", "location",
    "airplane", "cellular", "hotspot", "quiet", "brightness",
    "camera", "wifi", "bluetooth", "rotation", "settings", "vibrate", "third_party_tile"
)
private val defaultEnabledQuickActions = defaultQuickActionOrder.dropLast(1)
private val quickActionsUri = Uri.parse("content://com.ken1dot.spartanbar.state/overlay")

@Composable
internal fun SpartanQuickActionsSettings(
    accentColor: Color,
    notificationAccessEnabled: Boolean,
    onOpenNotificationSettings: () -> Unit
) {
    val context = LocalContext.current
    val order = remember { mutableStateListOf(*defaultQuickActionOrder.toTypedArray()) }
    val enabled = remember { mutableStateListOf(*defaultEnabledQuickActions.toTypedArray()) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragTopLeft by remember { mutableStateOf(Offset.Zero) }
    var connected by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var quickTileLabel by remember { mutableStateOf("Not selected") }
    var quickTileComponent by remember { mutableStateOf("") }
    var quickTileOptions by remember { mutableStateOf<List<QuickSettingsTileOption>?>(null) }
    val optionsById = remember { quickActionOptions.associateBy { it.id } }

    fun save() {
        val result = runCatching {
            context.contentResolver.call(quickActionsUri, "set_quick_actions", null,
                Bundle().apply {
                    putString("order", order.joinToString(","))
                    putString("enabled", enabled.joinToString(","))
                })
        }.getOrNull()
        status = if (result?.getBoolean("saved") == true) null
            else "Couldn't save. Check that SpartanBar is installed and up to date."
    }

    @Suppress("DEPRECATION")
    fun chooseQuickTile() {
        val manager = context.packageManager
        quickTileOptions = manager.queryIntentServices(
            Intent("android.service.quicksettings.action.QS_TILE"), 0
        ).mapNotNull { service ->
            val info = service.serviceInfo
            if (info.permission != "android.permission.BIND_QUICK_SETTINGS_TILE") return@mapNotNull null
            QuickSettingsTileOption(
                ComponentName(info.packageName, info.name).flattenToString(),
                service.loadLabel(manager).toString(),
                info.packageName
            )
        }.distinctBy { it.component }.sortedBy { it.title.lowercase() }
    }

    fun saveQuickTile(tile: QuickSettingsTileOption?): Boolean {
        val component = tile?.component.orEmpty()
        val label = tile?.let { "${it.title} (${it.packageName})" }.orEmpty()
        val result = runCatching {
            context.contentResolver.call(quickActionsUri, "set_quick_tile", null,
                Bundle().apply {
                    putString("component", component)
                    putString("label", label)
                })
        }.getOrNull()
        if (result?.getBoolean("saved") != true) return false
        quickTileComponent = component
        quickTileLabel = label.ifEmpty { "Not selected" }
        quickTileOptions = null
        return true
    }

    LaunchedEffect(Unit) {
        val config = runCatching {
            context.contentResolver.call(quickActionsUri, "get_quick_actions", null, null)
        }.getOrNull()
        if (config != null) {
            if (config.getBoolean("configured", true)) {
                val ids = defaultQuickActionIds.toSet()
                val savedOrder = config.getString("order").orEmpty().split(',')
                if (savedOrder.size == ids.size && savedOrder.toSet() == ids) {
                    order.clear()
                    order.addAll(savedOrder)
                }
                enabled.clear()
                enabled.addAll(config.getString("enabled").orEmpty().split(',').filter { it in ids })
            }
            connected = true
            quickTileComponent = config.getString("quick_tile_component").orEmpty()
            quickTileLabel = config.getString("quick_tile_label").orEmpty().ifEmpty { "Not selected" }
        }
    }

    quickTileOptions?.let { options ->
        var saveFailed by remember { mutableStateOf(false) }
        Dialog(
            onDismissRequest = { quickTileOptions = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 420.dp).fillMaxWidth()
                .background(SettingsBackground).border(1.dp, Color(0xFF454545))
                .padding(16.dp)) {
                Text("Choose a Quick Settings tile", color = Color.White,
                    fontFamily = MetroRegular, fontSize = 23.sp,
                    modifier = Modifier.padding(bottom = 12.dp))
                if (options.isEmpty()) {
                    Text("No third-party Quick Settings tiles found.", color = SettingsSecondary,
                        fontFamily = MetroRegular, fontSize = 15.sp)
                } else {
                    LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().selectableGroup()) {
                        items(options, key = { it.component }) { tile ->
                            val selected = tile.component == quickTileComponent
                            Row(Modifier.fillMaxWidth()
                                .background(if (selected) Color(0xFF252525) else Color.Transparent)
                                .selectable(selected = selected, onClick = { saveFailed = !saveQuickTile(tile) })
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(tile.title, color = if (selected) accentColor else Color.White,
                                        fontFamily = MetroRegular, fontSize = 17.sp)
                                    Text(tile.packageName, color = SettingsSecondary,
                                        fontFamily = MetroRegular, fontSize = 12.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (selected) Text("✓", color = accentColor, fontSize = 18.sp,
                                    modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
                if (saveFailed) Text("Couldn't save the tile. Check that SpartanBar is installed and up to date.",
                    color = Color(0xFFFF6B6B), fontFamily = MetroRegular, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    if (quickTileComponent.isNotEmpty()) {
                        MetroBlockButton("Remove tile") { saveFailed = !saveQuickTile(null) }
                    }
                    MetroBlockButton("Cancel") { quickTileOptions = null }
                }
            }
        }
    }

    val classic = LocalClassicSettings.current
    SettingsSectionHeading("Quick actions", Modifier.padding(bottom = if (classic) 4.dp else 16.dp))
    Text(if (classic) "Hold and drag to reorder Action Center tiles."
        else "Press and hold quick actions, then drag to rearrange them. These quick actions appear in Action Center.",
        color = Color(0xFFE5E5E5), fontFamily = MetroRegular, fontSize = 15.sp,
        lineHeight = 20.sp, modifier = Modifier.padding(bottom = if (classic) 8.dp else 12.dp))

    if (connected) {
        fun visibleIds() = if (editing) order.toList() else order.filter { it in enabled }
        fun move(id: String, targetId: String): Boolean {
            val from = order.indexOf(id)
            val to = order.indexOf(targetId)
            if (from < 0 || to < 0 || from == to) return false
            order.add(to, order.removeAt(from))
            return true
        }
        val shownIds = visibleIds()
        val rowHeight = 62.dp
        if (shownIds.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth().background(Color(0xFF202020)).padding(2.dp)) {
                val columnWidth = maxWidth / 5
                val (columnPx, rowPx) = with(LocalDensity.current) {
                    columnWidth.toPx() to rowHeight.toPx()
                }
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                fun column(index: Int) = if (rtl) 4 - index else index
                fun slotOffset(index: Int) = Offset(column(index % 5) * columnPx, index / 5 * rowPx)
                fun slotAt(point: Offset, count: Int, allowEmpty: Boolean = false): Int? {
                    if (point.x < 0 || point.x >= columnPx * 5 || point.y < 0 || rowPx <= 0) return null
                    val firstInRow = (point.y / rowPx).toInt() * 5
                    if (firstInRow >= count) return null
                    val index = firstInRow + column((point.x / columnPx).toInt())
                    return if (allowEmpty) index.coerceAtMost(count - 1) else index.takeIf { it < count }
                }
                Box(Modifier.fillMaxWidth().height(rowHeight * ((shownIds.size + 4) / 5))
                    .pointerInput(editing, columnPx, rowPx, rtl) {
                        var originalOrder: List<String>? = null
                        var pointer = Offset.Zero
                        var grabOffset = Offset.Zero
                        detectDragGesturesAfterLongPress(
                            onDragStart = { start ->
                                val ids = visibleIds()
                                val index = slotAt(start, ids.size)
                                if (index != null) {
                                    originalOrder = order.toList()
                                    pointer = start
                                    dragTopLeft = slotOffset(index)
                                    grabOffset = start - dragTopLeft
                                    draggingId = ids[index]
                                }
                            },
                            onDragEnd = {
                                originalOrder = null
                                draggingId = null
                            },
                            onDragCancel = {
                                val before = originalOrder
                                if (before != null && before != order) {
                                    order.clear()
                                    order.addAll(before)
                                    save()
                                }
                                originalOrder = null
                                draggingId = null
                            },
                            onDrag = { _, delta ->
                                val id = draggingId ?: return@detectDragGesturesAfterLongPress
                                pointer += delta
                                dragTopLeft = pointer - grabOffset
                                val ids = visibleIds()
                                slotAt(pointer, ids.size, allowEmpty = true)?.let {
                                    if (move(id, ids[it])) save()
                                }
                            }
                        )
                    }, contentAlignment = AbsoluteAlignment.TopLeft) {
                    shownIds.forEachIndexed { index, id ->
                        key(id) {
                            val action = optionsById.getValue(id)
                            val selected = id in enabled
                            val lifted = draggingId == id
                            val position = if (lifted) dragTopLeft else slotOffset(index)
                            val offset by animateIntOffsetAsState(
                                targetValue = IntOffset(position.x.roundToInt(), position.y.roundToInt()),
                                animationSpec = if (lifted) snap() else tween(150),
                                label = "Quick action position"
                            )
                            Box(
                                Modifier.zIndex(if (lifted) 1f else 0f)
                                    .absoluteOffset { offset }.width(columnWidth).height(rowHeight)
                                    .padding(2.dp)
                                    .graphicsLayer {
                                        alpha = if (lifted) 0.86f else 1f
                                        scaleX = if (lifted) 1.04f else 1f
                                        scaleY = scaleX
                                    }
                                    .background(Color(0xFF424242))
                                    .semantics(mergeDescendants = true) {
                                        customActions = listOfNotNull(
                                            shownIds.getOrNull(index - 1)?.let { target ->
                                                CustomAccessibilityAction("Move earlier") {
                                                    (draggingId == null && move(id, target)).also { if (it) save() }
                                                }
                                            },
                                            shownIds.getOrNull(index + 1)?.let { target ->
                                                CustomAccessibilityAction("Move later") {
                                                    (draggingId == null && move(id, target)).also { if (it) save() }
                                                }
                                            }
                                        )
                                    }
                            ) {
                                Image(painterResource(action.icon), contentDescription = null,
                                    modifier = Modifier.align(Alignment.TopStart)
                                        .padding(start = 4.dp, top = 4.dp).size(22.dp).scale(1.45f))
                                Text(action.title, color = Color.White, fontFamily = MetroRegular,
                                    fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    lineHeight = 14.sp,
                                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                        .padding(start = 4.dp, end = 3.dp, bottom = 4.dp))
                                if (editing) {
                                    Text(if (selected) "✓" else "+", color = accentColor, fontSize = 17.sp,
                                        modifier = Modifier.align(Alignment.TopEnd).padding(end = 3.dp)
                                            .semantics {
                                                contentDescription = if (selected) "Remove ${action.title}" else "Add ${action.title}"
                                            }
                                            .clickable {
                                                if (selected) enabled.remove(id) else enabled.add(id)
                                                save()
                                            })
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(if (editing) "Done" else "Add or remove quick actions", color = accentColor, fontFamily = MetroRegular,
            fontSize = 16.sp, modifier = Modifier.clickable {
                editing = !editing
            }.padding(top = 12.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().clickable { chooseQuickTile() }.padding(vertical = 8.dp)) {
            Text("Third-party Quick Settings tile", color = accentColor,
                fontFamily = MetroRegular, fontSize = 16.sp)
            Text(quickTileLabel, color = SettingsSecondary,
                fontFamily = MetroRegular, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    } else {
        Text("Connect SpartanBar to manage Action Center quick actions.", color = SettingsSecondary,
            fontFamily = MetroRegular, fontSize = 14.sp)
    }
    Spacer(Modifier.height(if (classic) 18.dp else 32.dp))
    SettingsSectionHeading("Notifications", Modifier.padding(bottom = if (classic) 4.dp else 18.dp))
    Text("Show notifications in Action Center", color = Color(0xFFE5E5E5),
        fontFamily = MetroRegular, fontSize = 15.sp)
    MetroToggle(notificationAccessEnabled, { onOpenNotificationSettings() },
        modifier = Modifier.semantics { contentDescription = "SpartanBar notification access" },
        startPadding = 0.dp)
    status?.let { Text(it, color = Color(0xFFFF6B6B), fontFamily = MetroRegular, fontSize = 13.sp) }
}


package com.ken1dot.spartanlauncher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.youndie.kvadrant.components.KvadrantPivotHeaders
import io.github.youndie.kvadrant.components.rememberKvadrantPivotState
import io.github.youndie.kvadrant.theme.KvadrantTheme

internal val SettingsBackground = Color(0xFF171717)
internal val SettingsSecondary = Color(0xFF9A9A9A)
// WP8.1 dark theme is pure black.
internal val ClassicSettingsBackground = Color.Black

internal enum class MetroSettingsCategory(val title: String, val subtitle: String) {
    System("System", "Display, notifications, battery"),
    Devices("Devices", "Bluetooth, camera"),
    Network("Network & wireless", "Wi-Fi, airplane mode, cellular"),
    Personalization("Personalization", "Start, colors, sounds, lock screen, themes"),
    Weather("Extras", "Weather, calendar live tile"),
    Accounts("Accounts", "Your accounts, email, sync"),
    Language("Time & language", "Speech, region, keyboard"),
    Accessibility("Ease of Access", "Text size, narrator, high contrast"),
    Privacy("Privacy", "Location, camera, permissions"),
    Security("Update & security", "Updates, security, backup")
}

/** WP8.1 names: lowercase, with "+" joining words ("notifications+actions", "start+theme"). */
internal fun classicSettingsName(title: String) = title.lowercase().replace(" & ", "+")

internal data class SettingsMenuAction(
    val title: String,
    val description: String,
    val inApplicationsTab: Boolean = false,
    val onClick: () -> Unit
)

@Composable
internal fun ClassicSettingsMenu(actions: List<SettingsMenuAction>) {
    val (applications, system) = actions.partition { it.inApplicationsTab }
    val titles = listOf(L("System").lowercase(), L("Applications").lowercase())
    val caption = L("Settings").uppercase()
    val colors = KvadrantTheme.colors
    val typography = KvadrantTheme.typography
    val metrics = KvadrantTheme.metrics
    val headerStyle = typography.pivotHeader.copy(fontSize = 50.sp)
    val textMeasurer = rememberTextMeasurer()
    val titleWidth = remember(titles, headerStyle, textMeasurer) {
        titles.sumOf { textMeasurer.measure(it, style = headerStyle, maxLines = 1).size.width }
    }
    val pager = rememberKvadrantPivotState(titles.size)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val inset = 16.dp
        val headerOffset = inset - 9.dp - metrics.pivotHeaderGap
        // Keep the headings wider than their viewport so Kvadrant moves them with the pager.
        val stripWidth = minOf(
            maxWidth - headerOffset,
            with(LocalDensity.current) { titleWidth.toDp() } + metrics.pivotHeaderGap + 8.dp
        )
        KvadrantTheme(
            colors = colors.copy(subtle = Color(0xFF818188)),
            typography = typography.copy(pivotHeader = headerStyle),
            metrics = metrics
        ) {
            Column(Modifier.fillMaxSize().clipToBounds()) {
                androidx.compose.material3.Text(
                    caption, Modifier.padding(start = inset, top = 13.dp),
                    color = Color.White, fontFamily = MetroRegular, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                KvadrantPivotHeaders(
                    titles, pager,
                    modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                        .width(stripWidth).offset(x = headerOffset).padding(top = 4.dp)
                )
                HorizontalPager(pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(start = 8.dp, end = 8.dp, top = 22.dp, bottom = 20.dp)
                    ) {
                        val options = if (page % titles.size == 0) system else applications
                        options.forEach { option ->
                            Column(
                                Modifier.fillMaxWidth()
                                    .clickable(role = Role.Button, onClick = option.onClick)
                                    .heightIn(min = 64.dp)
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                // WP8.1 sizes: a large item name over a small grey value line.
                                Text(classicSettingsName(option.title), color = Color.White, fontFamily = MetroRegular,
                                    fontSize = 28.sp, lineHeight = 32.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(option.description.replaceFirstChar { it.lowercase() }, color = SettingsSecondary,
                                    fontFamily = MetroRegular, fontSize = 14.sp, lineHeight = 17.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MetroSettingsMenu(
    query: String,
    onQueryChange: (String) -> Unit,
    accentColor: Color,
    actions: Map<MetroSettingsCategory, List<SettingsMenuAction>>,
    category: MetroSettingsCategory?,
    onCategory: (MetroSettingsCategory) -> Unit
) {
    val term = query.trim()
    val matches = actions.mapValues { (group, options) ->
        val matchingOptions = options.filter { option ->
            L(option.title).contains(term, ignoreCase = true) ||
                L(option.description).contains(term, ignoreCase = true)
        }
        if (matchingOptions.isEmpty() &&
            (L(group.title).contains(term, ignoreCase = true) ||
                L(group.subtitle).contains(term, ignoreCase = true))) options else matchingOptions
    }
    val menuStates = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize().background(SettingsBackground).imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsGlyph(null, Modifier.size(24.dp), accentColor)
            Spacer(Modifier.width(12.dp))
            Text("Settings", color = Color.White, fontFamily = MetroRegular,
                fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        SettingsSearchField(query, onQueryChange, accentColor)
        Spacer(Modifier.height(16.dp))
        AnimatedContent(
            targetState = category,
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            transitionSpec = {
                val direction = if (targetState == null) -1 else 1
                (slideInHorizontally(tween(240, easing = MetroEnterEasing)) { direction * it / 10 } +
                    fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(180, easing = MetroExitEasing)) { -direction * it / 10 } +
                        fadeOut(tween(150)))
            },
            label = "settings-menu-page"
        ) { page ->
            menuStates.SaveableStateProvider(page?.name ?: "home") {
                val listState = rememberLazyListState()
                val categories = matches.keys.filter { matches.getValue(it).isNotEmpty() }
                val options = matches[page].orEmpty()
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 20.dp)) {
                        if (page == null) {
                            items(categories, key = { it.name }) { group ->
                                Row(
                                    Modifier.fillMaxWidth().metroTilt(enabled = page == category) { onCategory(group) }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SettingsGlyph(group, Modifier.size(34.dp), accentColor)
                                    Spacer(Modifier.width(16.dp))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(group.title, color = Color.White, fontFamily = MetroRegular,
                                            fontSize = 20.sp)
                                        Text(group.subtitle, color = SettingsSecondary, fontFamily = MetroRegular,
                                            fontSize = 13.sp, lineHeight = 17.sp)
                                    }
                                }
                            }
                        } else {
                            item {
                                Text(page.title, color = SettingsSecondary, fontFamily = MetroRegular,
                                    fontSize = 16.sp,
                                    modifier = Modifier.padding(start = 14.dp, top = 8.dp, end = 14.dp, bottom = 10.dp))
                            }
                            items(options, key = { it.title }) { option ->
                                Row(
                                    Modifier.fillMaxWidth().metroTilt(enabled = page == category, onClick = option.onClick)
                                        .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SettingsActionGlyph(option.title, Modifier.size(18.dp), SettingsSecondary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(option.title, color = Color.White, fontFamily = MetroRegular, fontSize = 20.sp)
                                }
                            }
                        }
                        if (if (page == null) categories.isEmpty() else options.isEmpty()) item {
                            Text("No settings found", color = SettingsSecondary, fontFamily = MetroRegular,
                                fontSize = 18.sp, modifier = Modifier.padding(24.dp))
                        }
                    }
                    Canvas(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(3.dp)) {
                        val info = listState.layoutInfo
                        if (info.totalItemsCount > info.visibleItemsInfo.size && info.visibleItemsInfo.isNotEmpty()) {
                            val fraction = info.visibleItemsInfo.size.toFloat() / info.totalItemsCount
                            val first = info.visibleItemsInfo.first()
                            val position = (first.index + (-first.offset).coerceAtLeast(0).toFloat() / first.size.coerceAtLeast(1)) / info.totalItemsCount
                            drawRect(Color(0xFF555555), Offset(0f, size.height * position),
                                Size(size.width, size.height * fraction))
                        }
                    }
                }
            }
        }
    }
}

/** Fluent MDL2 icon for a settings category; [category] null is the Settings gear. */
private fun mdl2SettingsIcon(category: MetroSettingsCategory?): Int = when (category) {
    null -> R.drawable.ic_mdl2_settings
    MetroSettingsCategory.System -> R.drawable.ic_mdl2_cell_phone
    MetroSettingsCategory.Devices -> R.drawable.ic_mdl2_devices_2
    MetroSettingsCategory.Network -> R.drawable.ic_mdl2_globe
    MetroSettingsCategory.Personalization -> R.drawable.ic_mdl2_personalize
    MetroSettingsCategory.Weather -> R.drawable.ic_mdl2_sunny
    MetroSettingsCategory.Accounts -> R.drawable.ic_mdl2_contact
    MetroSettingsCategory.Language -> R.drawable.ic_mdl2_locale_language
    MetroSettingsCategory.Accessibility -> R.drawable.ic_mdl2_wheelchair
    MetroSettingsCategory.Privacy -> R.drawable.ic_mdl2_lock
    MetroSettingsCategory.Security -> R.drawable.ic_mdl2_sync
}

@Composable
internal fun SettingsGlyph(category: MetroSettingsCategory?, modifier: Modifier = Modifier, color: Color = Color(0xFF0078D7)) {
    Icon(painterResource(mdl2SettingsIcon(category)), contentDescription = null,
        modifier = modifier, tint = color)
}

@Composable
private fun SettingsSearchField(query: String, onQueryChange: (String) -> Unit, accentColor: Color) {
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth().heightIn(min = 36.dp)
            .background(Color.White).border(2.dp, accentColor)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            query, onQueryChange, singleLine = true,
            textStyle = TextStyle(color = Color.Black, fontFamily = MetroRegular, fontSize = 16.sp),
            cursorBrush = SolidColor(accentColor),
            modifier = Modifier.weight(1f),
            decorationBox = { field ->
                Box {
                    if (query.isEmpty()) Text("Find a setting", color = Color(0xFF767676),
                        fontFamily = MetroRegular, fontSize = 16.sp)
                    field()
                }
            }
        )
        Icon(painterResource(R.drawable.ic_mdl2_search), contentDescription = null,
            modifier = Modifier.size(16.dp), tint = Color(0xFF767676))
    }
}

internal fun settingsPageCategory(title: String) = when (title) {
    "Display", "Phone", "Messaging", "Notifications & actions", "Spartan Bar", "Battery",
    "Storage", "Device encryption", "Driving mode", "Offline maps" -> MetroSettingsCategory.System
    "Lock screen", "TrueSight", "Location", "App permissions" -> MetroSettingsCategory.Privacy
    "Start", "Colors", "Themes", "Icon pack", "Choose a photo", "Remove wallpaper" -> MetroSettingsCategory.Personalization
    "Sounds" -> MetroSettingsCategory.Devices
    "Extras", "Weather", "Calendar live tile" -> MetroSettingsCategory.Weather
    "Date & time", "Language", "Region", "Keyboard", "Speech" -> MetroSettingsCategory.Language
    "Wi-Fi", "Airplane mode & cellular" -> MetroSettingsCategory.Network
    "Bluetooth", "Camera permissions" -> MetroSettingsCategory.Devices
    "Accessibility" -> MetroSettingsCategory.Accessibility
    "Security", "About your phone", "Phone update", "Backup", "Find My Phone", "For developers" -> MetroSettingsCategory.Security
    "Your accounts" -> MetroSettingsCategory.Accounts
    else -> MetroSettingsCategory.entries.firstOrNull { it.title == title } ?: MetroSettingsCategory.System
}

@Composable
internal fun SettingsActionGlyph(title: String, modifier: Modifier = Modifier, color: Color = Color.White) {
    val icon = when (title) {
        "Display", "Phone" -> R.drawable.ic_mdl2_cell_phone
        "Notifications & actions", "Messaging" -> R.drawable.ic_mdl2_message
        "Spartan Bar" -> R.drawable.ic_mdl2_settings
        "Battery" -> R.drawable.ic_mdl2_battery
        "Bluetooth" -> R.drawable.ic_quick_action_bluetooth
        "Wi-Fi" -> R.drawable.ic_quick_action_wifi
        "Airplane mode & cellular" -> R.drawable.ic_quick_action_airplane
        "Weather" -> R.drawable.ic_mdl2_sunny
        "Lock screen", "Device encryption", "TrueSight" -> R.drawable.ic_mdl2_lock
        "Location" -> R.drawable.ic_quick_action_location
        "Phone update", "Backup", "Find My Phone" -> R.drawable.ic_mdl2_sync
        "Date & time" -> R.drawable.ic_mdl2_clock
        "Language", "Region", "Speech" -> R.drawable.ic_mdl2_locale_language
        "Keyboard" -> R.drawable.ic_mdl2_devices_2
        "Your accounts" -> R.drawable.ic_mdl2_contact
        "Accessibility" -> R.drawable.ic_mdl2_wheelchair
        "Camera permissions" -> R.drawable.ic_quick_action_camera
        else -> mdl2SettingsIcon(settingsPageCategory(title))
    }
    // Quick action assets draw their glyph in the middle half of the tile.
    val glyphModifier = when (icon) {
        R.drawable.ic_quick_action_bluetooth, R.drawable.ic_quick_action_wifi,
        R.drawable.ic_quick_action_airplane, R.drawable.ic_quick_action_location,
        R.drawable.ic_quick_action_camera -> modifier.scale(2f)
        else -> modifier
    }
    Icon(painterResource(icon), contentDescription = null, modifier = glyphModifier, tint = color)
}

@Composable
private fun SettingsDetailHeader(title: String, accentColor: Color) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(SettingsBackground).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val icon = if (title == "Notifications & actions") null else settingsPageCategory(title)
        SettingsGlyph(icon, Modifier.size(24.dp), accentColor)
        Spacer(Modifier.width(10.dp))
        Text(title, color = Color.White, fontFamily = MetroRegular,
            fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)
    }
}

@Composable
internal fun SettingsSectionHeading(title: String, modifier: Modifier = Modifier) {
    if (LocalClassicSettings.current) {
        androidx.compose.material3.Text(
            L(title).lowercase(), modifier.semantics { heading() },
            color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 21.sp, lineHeight = 25.sp
        )
        return
    }
    Text(title, color = Color.White, fontFamily = MetroRegular,
        fontWeight = FontWeight.Light, fontSize = 25.sp, lineHeight = 30.sp,
        modifier = modifier.semantics { heading() })
}

@Composable
internal fun MetroSettingsPage(
    category: String,
    accentColor: Color,
    classic: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    if (classic) {
        val colors = KvadrantTheme.colors
        KvadrantTheme(
            colors = colors.copy(background = ClassicSettingsBackground, border = ClassicSettingsBorder),
            metrics = KvadrantTheme.metrics
        ) {
            CompositionLocalProvider(LocalClassicSettings provides true) {
                Column(Modifier.fillMaxSize().background(ClassicSettingsBackground)
                    .imePadding().verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 20.dp)) {
                    BasicText(
                        L("Settings").uppercase(),
                        style = TextStyle(color = Color.White, fontFamily = MetroRegular,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    )
                    BasicText(
                        classicSettingsName(L(category)),
                        modifier = Modifier.fillMaxWidth().semantics { heading() },
                        style = TextStyle(color = Color.White, fontFamily = MetroRegular, fontWeight = FontWeight.Light),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 26.sp, maxFontSize = 44.sp, stepSize = 1.sp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        content = content
                    )
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(Color.Black).imePadding()) {
        SettingsDetailHeader(category, accentColor)
        Column(
            Modifier.weight(1f).fillMaxWidth()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Preview(widthDp = 400, heightDp = 680, showBackground = true)
@Composable
private fun MetroSettingsPagePreview() {
    val accent = Color(0xFF8764B8)
    MetroSettingsPage("System", accent) {
        listOf("Display" to "Brightness, screen timeout, text size",
            "Battery" to "Battery use and power saving",
            "Live tile notifications" to "Notification access is enabled").forEach { (title, subtitle) ->
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = accent, fontFamily = MetroRegular, fontSize = 20.sp)
                Text(subtitle, color = SettingsSecondary, fontFamily = MetroRegular, fontSize = 16.sp)
            }
        }
    }
}

@Preview(widthDp = 400, heightDp = 680, showBackground = true)
@Composable
private fun MetroSettingsHomePreview() {
    MetroSettingsMenu("", {}, Color(0xFF0078D7),
        mapOf(MetroSettingsCategory.System to listOf(SettingsMenuAction("Display", "Brightness") {})),
        MetroSettingsCategory.System, {})
}


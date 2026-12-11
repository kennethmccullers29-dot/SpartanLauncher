package com.ken1dot.spartanlauncher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Windows Phone 8.1 style calendar tile, on the accent colour.
 *
 * - No upcoming event: the short day name and a big date number sit in the bottom-right corner,
 *   with the tile label ("Calendar") at the bottom-left on the wide size.
 * - Upcoming event: the event title, location and time fill the top in large text; the date stays
 *   in the corner. With several upcoming events the tile flips to the next one every 7 seconds.
 * - Small: just the date number.
 */
@Composable
internal fun CalendarTileContent(date: LocalDate, tileLabel: String, modifier: Modifier = Modifier, active: Boolean = true) {
    val context = LocalContext.current
    val revision = CalendarAccess.revision
    var providerRevision by remember { mutableIntStateOf(0) }
    val allowed = context.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED
    DisposableEffect(active, allowed) {
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { providerRevision++ }
        }
        if (active && allowed) try {
            context.contentResolver.registerContentObserver(android.provider.CalendarContract.CONTENT_URI, true, observer)
        } catch (_: SecurityException) { /* Permission may have been revoked. */ }
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    val appointments by produceState(emptyList<CalendarAppointment>(), active, revision, providerRevision) {
        if (!active || !allowed) { value = emptyList(); return@produceState }
        while (true) {
            value = try { loadUpcomingAppointments(context, limit = CALENDAR_TILE_EVENTS) }
                catch (_: SecurityException) { emptyList() }
                catch (_: IllegalArgumentException) { emptyList() }
                catch (_: android.database.sqlite.SQLiteException) { emptyList() }
            delay(60_000L)
        }
    }
    CalendarTileFace(date, tileLabel, appointments, modifier, active)
}

/** How many upcoming events the tile flips through. */
private const val CALENDAR_TILE_EVENTS = 3

@Composable
internal fun CalendarTileFace(
    date: LocalDate,
    tileLabel: String,
    appointments: List<CalendarAppointment>,
    modifier: Modifier = Modifier,
    active: Boolean = false
) {
    val events = appointments.take(CALENDAR_TILE_EVENTS)
    var index by remember(events) { mutableIntStateOf(0) }
    LaunchedEffect(events, active) {
        if (!active || events.size < 2) {
            index = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(7_000L)
            index = (index + 1) % events.size
        }
    }
    val event = events.getOrNull(index)
    BoxWithConstraints(modifier.clearAndSetSemantics {
        contentDescription = "$tileLabel, " + date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) +
            event?.let { e -> ", ${e.title}, ${calendarAppointmentTime(e)}" +
                e.location.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty() }.orEmpty()
    }) {
        val wide = maxWidth > maxHeight * 1.4f
        val small = !wide && maxHeight < 100.dp
        if (small) {
            CalendarSmallFace(date)
            return@BoxWithConstraints
        }
        Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = event,
                transitionSpec = {
                    (slideInVertically(tween(420)) { it / 3 } + fadeIn(tween(420))) togetherWith
                        (slideOutVertically(tween(420)) { -it / 3 } + fadeOut(tween(280)))
                },
                label = "calendar-event",
                modifier = Modifier.fillMaxSize()
            ) { shown ->
                if (shown != null) CalendarEventLines(shown, wide)
            }
            if (wide) Text(tileLabel, Modifier.align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 6.dp).fillMaxWidth(.5f),
                color = Color.White, fontFamily = MetroRegular, fontSize = 12.sp, lineHeight = 14.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            CalendarDateCorner(date, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 2.dp))
        }
    }
}

/** Title, location and time, in large text across the top of the tile. */
@Composable
private fun CalendarEventLines(event: CalendarAppointment, wide: Boolean) {
    val size = if (wide) 17 else 15
    Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 8.dp, top = 6.dp)) {
        Text(event.title, color = Color.White, fontFamily = MetroRegular, fontWeight = FontWeight.SemiBold,
            fontSize = size.sp, lineHeight = (size + 3).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (event.location.isNotBlank()) Text(event.location, color = Color.White, fontFamily = MetroRegular,
            fontSize = size.sp, lineHeight = (size + 3).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(calendarAppointmentTime(event), color = Color.White, fontFamily = MetroRegular,
            fontSize = size.sp, lineHeight = (size + 3).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "Mon 4" in the bottom-right corner, as on the WP 8.1 tile. */
@Composable
private fun CalendarDateCorner(date: LocalDate, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(date.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())),
            Modifier.padding(end = 6.dp, bottom = 6.dp), color = Color.White, fontFamily = MetroRegular,
            fontSize = 14.sp, lineHeight = 16.sp, maxLines = 1, softWrap = false)
        Text(date.dayOfMonth.toString(), color = Color.White, fontFamily = MetroRegular,
            fontSize = 40.sp, lineHeight = 44.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun CalendarSmallFace(date: LocalDate) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(date.dayOfMonth.toString(), color = Color.White, fontFamily = MetroRegular,
            fontSize = 30.sp, lineHeight = 32.sp, maxLines = 1, softWrap = false)
    }
}

/** "3:00 PM", "All day", or "Tue 3:00 PM" when the event isn't today. */
internal fun calendarAppointmentTime(event: CalendarAppointment): String {
    val zone = if (event.allDay) java.time.ZoneOffset.UTC else java.time.ZoneId.systemDefault()
    val start = java.time.Instant.ofEpochMilli(event.start).atZone(zone)
    val prefix = if (start.toLocalDate() == LocalDate.now()) "" else
        start.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())) + " "
    return prefix + if (event.allDay) "All day" else
        start.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
}

private val PreviewAccent = Color(0xFF1BA1E2)

private fun previewEvent() = CalendarAppointment("Lunch with Alex", System.currentTimeMillis() + 3_600_000,
    System.currentTimeMillis() + 7_200_000, false, "Downtown café")

@Preview(widthDp = 240, heightDp = 116)
@Composable
private fun WideCalendarTilePreview() {
    Box(Modifier.fillMaxSize().background(PreviewAccent)) {
        CalendarTileFace(LocalDate.of(2026, 8, 4), "Calendar", emptyList(), Modifier.fillMaxSize())
    }
}

@Preview(widthDp = 240, heightDp = 116)
@Composable
private fun WideCalendarEventTilePreview() {
    Box(Modifier.fillMaxSize().background(PreviewAccent)) {
        CalendarTileFace(LocalDate.now(), "Calendar", listOf(previewEvent()), Modifier.fillMaxSize())
    }
}

@Preview(widthDp = 116, heightDp = 116)
@Composable
private fun MediumCalendarTilePreview() {
    Box(Modifier.fillMaxSize().background(PreviewAccent)) {
        CalendarTileFace(LocalDate.of(2026, 8, 1), "Calendar", emptyList(), Modifier.fillMaxSize())
    }
}

@Preview(widthDp = 116, heightDp = 116)
@Composable
private fun MediumCalendarEventTilePreview() {
    Box(Modifier.fillMaxSize().background(PreviewAccent)) {
        CalendarTileFace(LocalDate.now(), "Calendar", listOf(previewEvent()), Modifier.fillMaxSize())
    }
}

@Preview(widthDp = 56, heightDp = 56)
@Composable
private fun SmallCalendarTilePreview() {
    Box(Modifier.fillMaxSize().background(PreviewAccent)) {
        CalendarTileFace(LocalDate.of(2026, 8, 4), "Calendar", emptyList(), Modifier.fillMaxSize())
    }
}

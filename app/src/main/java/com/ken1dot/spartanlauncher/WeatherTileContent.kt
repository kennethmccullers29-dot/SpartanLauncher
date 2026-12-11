package com.ken1dot.spartanlauncher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import java.util.Locale
import kotlinx.coroutines.delay
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Windows Phone 8.1 style weather tile.
 *
 * - Wide: front shows city, condition, big temperature with high over low, and "Weather";
 *   back shows a 5-day forecast (day, icon, high / divider / low) with the location at the bottom.
 * - Medium: same front, with a 3-day forecast on the back.
 * - Small: city and temperature.
 * The optional painted sky backdrop sits behind the front faces only; the forecast face stays on
 * the tile's accent colour, as on Windows Phone.
 */
@Composable
internal fun WeatherTileContent(
    state: WeatherTileState,
    modifier: Modifier = Modifier,
    animationsActive: Boolean = false
) {
    BoxWithConstraints(modifier) {
        val wide = maxWidth > maxHeight * 1.4f
        val small = !wide && maxHeight < 100.dp
        val forecastDays = if (wide) 5 else 3
        val canFlip = !small && state.temperature != null && state.forecast.size >= forecastDays
        var face by remember(state.locationName, state.forecast.size) { mutableIntStateOf(0) }
        LaunchedEffect(animationsActive, canFlip) {
            if (!animationsActive || !canFlip) {
                face = 0
                return@LaunchedEffect
            }
            while (true) {
                delay(7_000L)
                face = 1 - face
            }
        }
        when {
            state.temperature == null -> WeatherPlaceholder(state, small)
            small -> WeatherSmallFace(state, animationsActive)
            canFlip -> AnimatedContent(
                targetState = face,
                transitionSpec = {
                    (slideInVertically(tween(420)) { it / 3 } + fadeIn(tween(420))) togetherWith
                        (slideOutVertically(tween(420)) { -it / 3 } + fadeOut(tween(280)))
                },
                label = "weather-face"
            ) { shown ->
                if (shown == 1) WeatherForecastFace(state, forecastDays, wide)
                else WeatherCurrentFace(state, wide, animationsActive)
            }
            else -> WeatherCurrentFace(state, wide, animationsActive)
        }
    }
}

private fun degrees(value: Int?) = value?.let { "$it°" } ?: "--°"

private fun unitLabel(state: WeatherTileState) =
    if (state.units == WeatherUnits.Fahrenheit) "°F" else "°C"

/** Optional sky backdrop with a light scrim so white text stays readable. */
@Composable
private fun WeatherPhoto(state: WeatherTileState, animate: Boolean) {
    if (!state.showBackground) return
    WeatherBackdrop(state, Modifier.fillMaxSize(), animate)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(Color.Black.copy(alpha = .15f), Color.Black.copy(alpha = .05f), Color.Black.copy(alpha = .35f)))))
}

@Composable
private fun WeatherPlaceholder(state: WeatherTileState, small: Boolean) {
    Box(Modifier.fillMaxSize().padding(horizontal = if (small) 6.dp else 10.dp, vertical = 6.dp)) {
        Text(if (state.loading) "Updating weather" else state.error ?: "Tap to set up weather",
            Modifier.align(Alignment.TopStart), color = Color.White, fontFamily = MetroRegular,
            fontSize = if (small) 11.sp else 15.sp, lineHeight = if (small) 13.sp else 18.sp,
            maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (!small) Text("Weather", Modifier.align(Alignment.BottomStart), color = Color.White,
            fontFamily = MetroRegular, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun WeatherCurrentFace(state: WeatherTileState, wide: Boolean, animate: Boolean) {
    val tempSize = if (wide) 46 else 40
    Box(Modifier.fillMaxSize()) {
        WeatherPhoto(state, animate)
        Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
            Text(weatherCityLabel(state.locationName), color = Color.White,
                fontFamily = MetroRegular, fontSize = if (wide) 15.sp else 14.sp,
                lineHeight = if (wide) 17.sp else 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(state.condition.orEmpty(), color = Color.White,
                fontFamily = MetroRegular, fontSize = if (wide) 14.sp else 13.sp,
                lineHeight = if (wide) 16.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TemperatureReading(state, tempSize, unitSize = if (wide) 15 else 13)
                HighLow(state, Modifier.padding(start = if (wide) 12.dp else 8.dp),
                    fontSize = if (wide) 13 else 12)
            }
            Spacer(Modifier.weight(1f))
            Text("Weather", color = Color.White, fontFamily = MetroRegular,
                fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1)
        }
    }
}

@Composable
private fun WeatherSmallFace(state: WeatherTileState, animate: Boolean) {
    Box(Modifier.fillMaxSize()) {
        WeatherPhoto(state, animate)
        Column(Modifier.fillMaxSize().padding(start = 5.dp, end = 3.dp, top = 3.dp, bottom = 2.dp)) {
            Text(weatherCityLabel(state.locationName), color = Color.White, fontFamily = MetroRegular,
                fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            TemperatureReading(state, 26, unitSize = 10)
        }
    }
}

/** Big light-weight number with a raised "°F" / "°C", as on the WP 8.1 tile. */
@Composable
private fun TemperatureReading(state: WeatherTileState, size: Int, unitSize: Int) {
    Row(verticalAlignment = Alignment.Top) {
        Text("${state.temperature}", color = Color.White, fontFamily = MetroRegular,
            fontWeight = FontWeight.Light, fontSize = size.sp, lineHeight = (size + 2).sp,
            maxLines = 1, softWrap = false)
        Text(unitLabel(state), Modifier.padding(start = 1.dp, top = (size / 6).dp),
            color = Color.White, fontFamily = MetroRegular, fontSize = unitSize.sp,
            lineHeight = (unitSize + 2).sp, maxLines = 1, softWrap = false)
    }
}

/** High over low, split by a thin rule. */
@Composable
private fun HighLow(
    high: Int?,
    low: Int?,
    modifier: Modifier = Modifier,
    fontSize: Int = 13,
    lowAlpha: Float = 1f
) {
    Column(modifier.width(IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(degrees(high), color = Color.White, fontFamily = MetroRegular,
            fontSize = fontSize.sp, lineHeight = (fontSize + 2).sp, maxLines = 1, softWrap = false)
        Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.dp)
            .background(Color.White.copy(alpha = .8f)))
        Text(degrees(low), color = Color.White.copy(alpha = lowAlpha), fontFamily = MetroRegular,
            fontSize = fontSize.sp, lineHeight = (fontSize + 2).sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun HighLow(state: WeatherTileState, modifier: Modifier = Modifier, fontSize: Int = 13) =
    HighLow(state.high, state.low, modifier, fontSize)

@Composable
private fun WeatherForecastFace(state: WeatherTileState, days: Int, wide: Boolean) {
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(start = 4.dp, end = 4.dp, top = 5.dp, bottom = 22.dp)) {
            state.forecast.take(days).forEach { day ->
                Column(Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly) {
                    Text(day.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()),
                        color = Color.White, fontFamily = MetroRegular, fontSize = 13.sp,
                        lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    WeatherForecastGlyph(day.weatherCode, Modifier.size(if (wide) 24.dp else 26.dp))
                    HighLow(day.high, day.low, fontSize = 12, lowAlpha = .9f)
                }
            }
        }
        Text(weatherCityLabel(state.locationName), Modifier.align(Alignment.BottomStart)
            .padding(start = 10.dp, end = 8.dp, bottom = 5.dp), color = Color.White,
            fontFamily = MetroRegular, fontSize = 13.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val WeatherSunColor = Color(0xFFFFD23F)

@Composable
private fun WeatherForecastGlyph(code: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        val sun = code == 0 || code == 1 || code == 2
        val cloud = code != 0
        val rain = code in 51..67 || code in 80..82 || code >= 95
        val snow = code in 71..77 || code in 85..86
        if (sun) {
            val center = if (cloud) Offset(9f, 9f) else Offset(12f, 12f)
            drawCircle(WeatherSunColor.copy(alpha = .35f), (if (cloud) 6f else 8f) * unit, center * unit)
            drawCircle(WeatherSunColor, (if (cloud) 4.5f else 6f) * unit, center * unit)
        }
        if (cloud) {
            val color = Color.White
            drawCircle(color, 5f * unit, Offset(10f, 14f) * unit)
            drawCircle(color, 6f * unit, Offset(15f, 12f) * unit)
            drawCircle(color, 4f * unit, Offset(19f, 15f) * unit)
            drawRect(color, Offset(8f, 14f) * unit, Size(13f * unit, 5f * unit))
        }
        when {
            rain -> repeat(3) { index ->
                val x = (10f + index * 5f) * unit
                drawLine(Color.White, Offset(x, 19f * unit), Offset(x - 1.5f * unit, 22f * unit),
                    1.4f * unit, cap = StrokeCap.Round)
            }
            snow -> repeat(3) { index ->
                drawCircle(Color.White, 1f * unit, Offset((10f + index * 5f) * unit, 20f * unit))
            }
        }
    }
}

@Composable
private fun WeatherBackdrop(state: WeatherTileState, modifier: Modifier, animate: Boolean) {
    if (animate) {
        val transition = rememberInfiniteTransition(label = "weather-background")
        val cloudDrift by transition.animateFloat(0f, 1f,
            infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "weather-cloud-drift")
        val precipitationDrift by transition.animateFloat(0f, 1f,
            infiniteRepeatable(tween(if (state.weatherCode in 71..77 || state.weatherCode in 85..86) 5_000 else 1_500,
                easing = LinearEasing), RepeatMode.Restart), label = "weather-precipitation")
        val skyPulse by transition.animateFloat(.96f, 1.04f,
            infiniteRepeatable(tween(5_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "weather-sky-pulse")
        val lightning by transition.animateFloat(0f, 0f, infiniteRepeatable(
            keyframes {
                durationMillis = 9_000
                0f at 0
                0f at 4_000
                .75f at 4_100
                0f at 4_240
                .4f at 4_440
                0f at 4_580
            }, RepeatMode.Restart), label = "weather-lightning")
        WeatherBackdropCanvas(state, modifier, cloudDrift, precipitationDrift, skyPulse, lightning)
    } else WeatherBackdropCanvas(state, modifier, 0f, 0f, 1f, 0f)
}

@Composable
private fun WeatherBackdropCanvas(
    state: WeatherTileState,
    modifier: Modifier,
    cloudDrift: Float,
    precipitationDrift: Float,
    skyPulse: Float,
    lightning: Float
) {
    Canvas(modifier) {
        val code = state.weatherCode
        val rain = code in 51..67 || code in 80..82 || code >= 95
        val snow = code in 71..77 || code in 85..86
        val fog = code == 45 || code == 48
        val thunder = code >= 95
        val overcast = code == 3 || rain || snow || fog
        val night = !state.isDay
        val w = size.width
        val h = size.height
        val sky = when {
            night -> listOf(Color(0xFF09182C), Color(0xFF193451), Color(0xFF395671))
            rain || thunder -> listOf(Color(0xFF294257), Color(0xFF506C82), Color(0xFF8397A5))
            overcast -> listOf(Color(0xFF41617A), Color(0xFF7897AC), Color(0xFFB3C5D0))
            code in 1..2 -> listOf(Color(0xFF2376B1), Color(0xFF64A8D4), Color(0xFFB5DBEA))
            else -> listOf(Color(0xFF1769AA), Color(0xFF4B9BD0), Color(0xFFB5E2F3))
        }
        drawRect(Brush.verticalGradient(sky))
        val light = Offset(w * .82f, h * .16f)
        if (!overcast) {
            val glow = if (night) Color(0xFFD6E7F8) else Color(0xFFFFF1CA)
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = .55f),
                glow.copy(alpha = .15f), Color.Transparent), light, h * .7f * skyPulse),
                h * .7f * skyPulse, light)
            drawCircle(Brush.radialGradient(listOf(glow, glow.copy(alpha = .8f),
                Color.Transparent), light, h * .085f * skyPulse), h * .085f * skyPulse, light)
        }
        if (night && !overcast) repeat(24) { i ->
            drawCircle(Color.White.copy(alpha = .2f + (i % 4) * .1f + (skyPulse - 1f) * .8f),
                (.4f + i % 3 * .2f).dp.toPx(),
                Offset(w * (i * 37 % 101) / 101f, h * (i * 23 % 71) / 100f))
        }
        if (code != 0 || rain || snow || fog) repeat(if (overcast) 7 else 3) { i ->
            val x = ((i * .34f + cloudDrift * .25f) % 1.3f - .15f) * w
            val center = Offset(x, h * (.25f + (i % 3) * .2f))
            val radius = h * (.15f + (i % 2) * .045f)
            val shade = if (night || thunder) Color(0xFF263B50) else Color(0xFFF0F6F9)
            val alpha = if (night || thunder) .42f else if (rain || snow || fog || code == 3) .38f else .24f
            withTransform({ scale(2.1f, .65f, center) }) {
                drawCircle(Brush.radialGradient(listOf(shade.copy(alpha = alpha),
                    shade.copy(alpha = alpha * .55f), Color.Transparent), center, radius), radius, center)
            }
        }
        if (rain) repeat(36) { i ->
            val x = w * (i * 29 % 101) / 100f
            val y = h * ((i * .23f + precipitationDrift) % 1f)
            drawLine(Color(0xFFE8F5FC).copy(alpha = .36f + i % 3 * .07f),
                Offset(x, y), Offset(x - h * .025f, y + h * .08f), 1.dp.toPx())
        }
        if (snow) repeat(30) { i ->
            val x = w * ((i * 29 % 101) / 100f) +
                kotlin.math.sin((precipitationDrift + i) * 6.28f) * 3.dp.toPx()
            val y = h * ((i * .19f + precipitationDrift) % 1f)
            drawCircle(Color.White.copy(alpha = .5f + i % 3 * .12f),
                (1f + i % 2).dp.toPx(), Offset(x, y))
        }
        if (fog) drawRect(Brush.verticalGradient(listOf(Color.Transparent,
            Color(0xFFCBD4DA).copy(alpha = .4f), Color(0xFFACBBC7).copy(alpha = .65f))))
        if (thunder && lightning > 0f) drawRect(Color.White.copy(alpha = lightning * .32f))
    }
}


@Preview(widthDp = 240, heightDp = 116)
@Composable
private fun WeatherTilePreview() {
    WeatherTileContent(WeatherTileState(temperature = 46, high = 66, low = 36,
        condition = "Clear", weatherCode = 0, locationName = "Winter Park Resort",
        units = WeatherUnits.Fahrenheit), Modifier.fillMaxSize())
}

@Preview(widthDp = 116, heightDp = 116)
@Composable
private fun WeatherMediumTilePreview() {
    WeatherTileContent(WeatherTileState(temperature = 82, high = 82, low = 64,
        condition = "Mostly Clear", weatherCode = 1, locationName = "New York",
        units = WeatherUnits.Fahrenheit), Modifier.fillMaxSize())
}

@Preview(widthDp = 56, heightDp = 56)
@Composable
private fun WeatherSmallTilePreview() {
    WeatherTileContent(WeatherTileState(temperature = 55, high = 60, low = 48,
        condition = "Cloudy", weatherCode = 3, locationName = "Seattle",
        units = WeatherUnits.Fahrenheit), Modifier.fillMaxSize())
}

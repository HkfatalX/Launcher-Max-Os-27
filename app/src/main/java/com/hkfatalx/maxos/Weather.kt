package com.hkfatalx.maxos

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class Weather(val now: Int, val max: Int, val min: Int, val code: Int)

/** Weather data by Open-Meteo.com. Only the typed city is sent; no GPS. Blocking. */
fun Context.findCity(name: String): Boolean {
    val url = "https://geocoding-api.open-meteo.com/v1/search?count=1&language=" +
        Locale.getDefault().language + "&name=" + URLEncoder.encode(name.trim(), "UTF-8")
    val first = JSONObject(httpText(url)).optJSONArray("results")?.optJSONObject(0) ?: return false
    Store(this).setCity(first.getString("name"), "${first.getDouble("latitude")},${first.getDouble("longitude")}")
    return true
}

private fun Context.loadWeather(): Weather? = runCatching {
    val (lat, lon) = Store(this).coordinates.split(',')
    val fahrenheit = Locale.getDefault().country == "US"
    val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
        "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=auto" +
        if (fahrenheit) "&temperature_unit=fahrenheit" else ""
    val json = JSONObject(httpText(url))
    val current = json.getJSONObject("current")
    val daily = json.getJSONObject("daily")
    Weather(
        current.getDouble("temperature_2m").roundToInt(),
        daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
        daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
        current.getInt("weather_code"),
    )
}.getOrNull()

private fun symbol(code: Int) = when (code) {
    0 -> "☀️"
    1, 2 -> "⛅"
    3, 45, 48 -> "☁️"
    in 71..77, 85, 86 -> "❄️"
    in 95..99 -> "⛈️"
    else -> "🌧️"
}

// Shared by every weather widget so swiping pages does not download again.
private var cached: Pair<String, Weather>? by mutableStateOf(null)
private var cachedAt = 0L

@Composable
fun WeatherWidget(modifier: Modifier) {
    val context = LocalContext.current
    val store = remember { Store(context) }
    val city = store.city
    val key = store.coordinates
    LaunchedEffect(key) {
        if (key.isEmpty()) return@LaunchedEffect
        if (cached?.first == key && System.currentTimeMillis() - cachedAt < 30 * 60_000) return@LaunchedEffect
        val weather = withContext(Dispatchers.IO) { context.loadWeather() } ?: return@LaunchedEffect
        cached = key to weather
        cachedAt = System.currentTimeMillis()
    }
    Column(
        modifier.clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2B5BB5), Color(0xFF4C9BEA))))
            .clickable {
                context.open(Intent(context, SetupActivity::class.java).putExtra("page", "look"))
            }
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        val weather = cached?.takeIf { it.first == key }?.second
        if (key.isEmpty()) {
            Text("⛅", fontSize = 34.sp)
            Text(stringResource(R.string.weather_pick), color = Color.White, fontSize = 15.sp)
        } else {
            Text(city, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(weather?.let { "${it.now}°" } ?: "…", color = Color.White, fontSize = 46.sp)
            Text(
                weather?.let { "${symbol(it.code)}  ↑${it.max}°  ↓${it.min}°" } ?: "",
                color = Color.White, fontSize = 14.sp, maxLines = 1,
            )
        }
    }
}

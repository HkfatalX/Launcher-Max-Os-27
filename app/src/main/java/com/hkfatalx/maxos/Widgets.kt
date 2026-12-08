package com.hkfatalx.maxos

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

val Ink: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xE6101320) else Color(0xECF6F7FC)
val Fg: Color
    @Composable get() = if (isSystemInDarkTheme()) Color.White else Color(0xFF14172A)
val Accent = Color(0xFFFF5A5F)

@Composable
private fun Card(modifier: Modifier, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(26.dp)).background(Ink).clickable(onClick = onClick).padding(14.dp),
        content = content,
    )
}

@Composable
fun ClockWidget(modifier: Modifier) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
    }
    val fg = Fg
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Card(modifier, { context.open(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }) {
        Canvas(Modifier.fillMaxSize()) {
            val time = Calendar.getInstance().apply { timeInMillis = now }
            val radius = size.minDimension / 2
            fun hand(degrees: Float, length: Float, width: Float, color: Color) = rotate(degrees) {
                drawLine(color, center, Offset(center.x, center.y - radius * length), width, StrokeCap.Round)
            }
            paint.color = fg.toArgb()
            paint.textSize = radius * 0.2f
            paint.textAlign = android.graphics.Paint.Align.CENTER
            for (number in 1..12) {
                val angle = Math.toRadians(number * 30.0 - 90)
                drawContext.canvas.nativeCanvas.drawText(
                    String.format(Locale.getDefault(), "%d", number),
                    center.x + (radius * 0.84f * kotlin.math.cos(angle)).toFloat(),
                    center.y + (radius * 0.84f * kotlin.math.sin(angle)).toFloat() + paint.textSize * 0.35f,
                    paint,
                )
            }
            val minute = time.get(Calendar.MINUTE)
            hand((time.get(Calendar.HOUR) + minute / 60f) * 30f, 0.45f, 5.dp.toPx(), fg)
            hand(minute * 6f, 0.65f, 3.dp.toPx(), fg)
            hand(time.get(Calendar.SECOND) * 6f, 0.68f, 1.5.dp.toPx(), Accent)
            drawCircle(Accent, 3.dp.toPx())
        }
    }
}

@Composable
fun BatteryWidget(modifier: Modifier) {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                level = raw * 100 / scale
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }
    val fg = Fg
    Card(modifier, { context.open(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }) {
        Canvas(Modifier.size(52.dp)) {
            val stroke = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(fg.copy(alpha = 0.2f), style = stroke)
            val color = if (level <= 20) Accent else Color(0xFF5BD67A)
            drawArc(color, -90f, level * 3.6f, false, style = stroke)
        }
        Column(Modifier.align(Alignment.BottomStart)) {
            Text("$level%", color = Fg, fontSize = 34.sp)
            Text(stringResource(R.string.battery), color = Fg.copy(alpha = 0.7f), fontSize = 13.sp)
        }
    }
}

@Composable
fun CalendarWidget(modifier: Modifier) {
    val context = LocalContext.current
    // Re-read the date once a minute so it rolls over at midnight.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000)
        }
    }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val first = (today.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
    val offset = (first.get(Calendar.DAY_OF_WEEK) - today.firstDayOfWeek + 7) % 7
    val days = today.getActualMaximum(Calendar.DAY_OF_MONTH)
    val names = java.text.DateFormatSymbols.getInstance().shortWeekdays
    val open = {
        context.open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
        Unit
    }
    Card(modifier, open) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Text(
                SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)),
                color = Fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
            Row {
                repeat(7) {
                    val day = (today.firstDayOfWeek - 1 + it) % 7 + 1
                    Day(names[day].take(1).uppercase(), Fg.copy(alpha = 0.6f))
                }
            }
            repeat((offset + days + 6) / 7) { week ->
                Row {
                    repeat(7) { column ->
                        val day = week * 7 + column - offset + 1
                        Day(
                            if (day in 1..days) "$day" else "",
                            Fg,
                            day == today.get(Calendar.DAY_OF_MONTH),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Day(text: String, color: Color, selected: Boolean = false) {
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
        if (selected) Box(Modifier.size(19.dp).background(Accent, CircleShape))
        Text(text, color = if (selected) Color.White else color, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun DateWidget(modifier: Modifier) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000)
        }
    }
    val open = {
        context.open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
        Unit
    }
    Card(modifier, open) {
        Column {
            Text(SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(now)), color = Accent, fontSize = 15.sp, maxLines = 1)
            Text(SimpleDateFormat("d", Locale.getDefault()).format(Date(now)), color = Fg, fontSize = 52.sp)
            Text(SimpleDateFormat("MMMM", Locale.getDefault()).format(Date(now)), color = Fg, fontSize = 15.sp, maxLines = 1)
        }
    }
}

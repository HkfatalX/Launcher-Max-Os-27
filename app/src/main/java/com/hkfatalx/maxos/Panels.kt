package com.hkfatalx.maxos

import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Kept outside the panel so it survives closing and reopening it.
private var torch by mutableStateOf(false)

@Composable
fun Sheet(close: () -> Unit, top: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) { detectTapGestures { close() } }
            .systemBarsPadding().padding(12.dp),
        contentAlignment = if (top) Alignment.TopCenter else Alignment.BottomCenter,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Ink)
                .pointerInput(Unit) { detectTapGestures { } }
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
fun Title(text: String) =
    Text(text, color = Fg, fontSize = 19.sp, fontWeight = FontWeight.Bold)

@Composable
fun MenuButton(text: String, modifier: Modifier = Modifier, active: Boolean = false, action: () -> Unit) {
    Box(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(18.dp))
            .background(if (active) Color(0xFF4C6FFF) else Fg.copy(alpha = 0.10f))
            .clickable(onClick = action).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, color = if (active) Color.White else Fg, fontSize = 15.sp) }
}

@Composable
fun ControlCenter(openRocket: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }

    @Composable
    fun RowScope.tile(text: Int, active: Boolean = false, action: () -> Unit) =
        MenuButton(stringResource(text), Modifier.weight(1f), active, action)

    Title(stringResource(R.string.control))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        tile(R.string.internet) { context.open(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        tile(R.string.bluetooth) { context.open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        tile(R.string.flashlight, torch) { if (context.setTorch(!torch)) torch = !torch }
        tile(R.string.display) { context.open(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        tile(R.string.rocket) { openRocket() }
        tile(R.string.settings) { context.open(Intent(Settings.ACTION_SETTINGS)) }
    }
    Text(stringResource(R.string.volume), color = Fg, fontSize = 13.sp)
    Slider(
        volume,
        {
            volume = it
            // Do Not Disturb can forbid volume changes; ignore instead of crashing.
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0) }
        },
        valueRange = 0f..max.toFloat(),
    )
    MenuButton(stringResource(R.string.launcher_settings)) {
        context.open(Intent(context, SetupActivity::class.java))
    }
}

@Composable
fun ColumnScope.Rocket(apps: List<AppEntry>, start: (List<String>) -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(emptySet<String>()) }
    val packages = remember(apps) { apps.distinctBy { it.component.packageName } }

    Title("🚀 " + stringResource(R.string.rocket))
    Text(remember { context.memoryText() }, color = Fg)
    Text(remember { context.storageText() }, color = Fg)
    MenuButton(stringResource(R.string.clean)) { context.openStorageCleaner() }
    Title(stringResource(R.string.stop_title))
    Text(stringResource(R.string.stop_help), color = Fg.copy(alpha = 0.75f), fontSize = 13.sp)
    LazyColumn(Modifier.height(260.dp)) {
        items(packages, key = { it.key }) { app ->
            val name = app.component.packageName
            val toggle = { selected = if (name in selected) selected - name else selected + name }
            Row(
                Modifier.fillMaxWidth().clickable { toggle() }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(app.icon, null, Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)))
                Text(app.label, color = Fg, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                Checkbox(name in selected, { toggle() })
            }
        }
    }
    MenuButton(stringResource(R.string.stop_start, selected.size), active = selected.isNotEmpty()) {
        if (selected.isNotEmpty()) start(selected.toList())
    }
}

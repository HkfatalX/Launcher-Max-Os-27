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

private enum class Panel { NONE, CONTROL, ROCKET }

// Kept outside the panel so it survives closing and reopening it.
private var torch by mutableStateOf(false)

/** Translucent "glass": cheap on weak phones, no live blur. */
private fun Modifier.glass(opacity: Float, radius: Int = 28): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return clip(shape)
        .background(Color(0xFF1B2038).copy(alpha = opacity))
        .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
}

@Composable
fun LauncherScreen(
    apps: List<AppEntry>,
    store: Store,
    homePresses: Int,
    forceStop: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val byKey = remember(apps) { apps.associateBy { it.key } }
    var dock by remember { mutableStateOf(store.list("dock") ?: emptyList()) }
    var home by remember { mutableStateOf(store.list("home") ?: emptyList()) }
    var glass by remember { mutableFloatStateOf(store.glass) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }

    // First run: fill the dock and the first page so the screen is never empty.
    LaunchedEffect(apps) {
        if (apps.isEmpty() || store.list("dock") != null) return@LaunchedEffect
        dock = apps.take(4).map { it.key }
        home = apps.drop(4).take(8).map { it.key }
        store.save("dock", dock)
        store.save("home", home)
    }

    fun setDock(keys: List<String>) { dock = keys; store.save("dock", keys) }
    fun setHome(keys: List<String>) { home = keys; store.save("home", keys) }

    val homeApps = home.mapNotNull { byKey[it] }
    // Page 0: widgets + 8 apps. Next pages: 20 apps each. Last page: library.
    val extra = homeApps.drop(8).chunked(20)
    val pages = 1 + extra.size + 1
    val pager = rememberPagerState { pages }

    LaunchedEffect(homePresses) {
        if (homePresses > 0) {
            panel = Panel.NONE
            menuFor = null
            pager.animateScrollToPage(0)
        }
    }
    BackHandler {
        when {
            menuFor != null -> menuFor = null
            panel != Panel.NONE -> panel = Panel.NONE
        }
    }

    val open: (AppEntry) -> Unit = { context.launch(it) }
    val hold: (AppEntry) -> Unit = { menuFor = it }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                when {
                    page == pages - 1 -> Library(apps, glass, open, hold)
                    else -> Column(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                var total = 0f
                                detectVerticalDragGestures(
                                    onDragStart = { total = 0f },
                                    onDragEnd = { if (total > 120f) panel = Panel.CONTROL },
                                ) { _, amount -> total += amount }
                            }
                            .pointerInput(Unit) { detectTapGestures(onLongPress = { panel = Panel.CONTROL }) }
                            .verticalScroll(rememberScrollState(), enabled = false)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (page == 0) {
                            Row(Modifier.height(150.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                ClockWidget(Modifier.weight(1f).fillMaxHeight())
                                BatteryWidget(Modifier.weight(1f).fillMaxHeight())
                            }
                            CalendarWidget(Modifier.fillMaxWidth().height(180.dp))
                            AppRows(homeApps.take(8), true, open, hold)
                        } else {
                            AppRows(extra.getOrElse(page - 1) { emptyList() }, true, open, hold)
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                repeat(pages) {
                    Box(
                        Modifier.padding(3.dp).size(7.dp)
                            .background(Color.White.copy(alpha = if (it == pager.currentPage) 1f else 0.4f), CircleShape)
                    )
                }
            }
            Row(
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                    .fillMaxWidth().glass(glass, 32).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dock.mapNotNull { byKey[it] }.forEach {
                    AppIcon(it, false, Modifier.weight(1f), open, hold)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(60.dp).clip(RoundedCornerShape(15.dp)).background(Ink)
                            .clickable { panel = Panel.ROCKET },
                        contentAlignment = Alignment.Center,
                    ) { Text("🚀", fontSize = 30.sp) }
                }
            }
        }

        when (panel) {
            Panel.CONTROL -> Sheet({ panel = Panel.NONE }, top = true) {
                ControlCenter(glass, { glass = it; store.glass = it }) { panel = Panel.ROCKET }
            }
            Panel.ROCKET -> Sheet({ panel = Panel.NONE }, top = false) {
                Rocket(apps) { panel = Panel.NONE; forceStop(it) }
            }
            Panel.NONE -> {}
        }

        menuFor?.let { app ->
            Sheet({ menuFor = null }, top = false) {
                Title(app.label)
                @Composable
                fun item(text: Int, action: () -> Unit) = MenuButton(stringResource(text)) {
                    menuFor = null
                    action()
                }
                if (app.key in home) {
                    item(R.string.remove_home) { setHome(home - app.key) }
                    item(R.string.move_left) { setHome(home.moved(app.key, -1)) }
                    item(R.string.move_right) { setHome(home.moved(app.key, 1)) }
                } else {
                    item(R.string.add_home) { setHome(home + app.key) }
                }
                if (app.key in dock) {
                    item(R.string.remove_dock) { setDock(dock - app.key) }
                } else {
                    item(R.string.add_dock) {
                        // Count only installed apps; uninstalled keys are dropped here.
                        val installed = dock.filter { it in byKey }
                        if (installed.size < 4) setDock(installed + app.key) else context.toast(R.string.dock_full)
                    }
                }
                item(R.string.app_info) { context.open(detailsIntent(app.component.packageName)) }
                item(R.string.uninstall) { context.open(uninstallIntent(app.component.packageName)) }
            }
        }
    }
}

private fun List<String>.moved(key: String, step: Int): List<String> {
    val from = indexOf(key)
    val to = from + step
    if (from < 0 || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

@Composable
private fun AppRows(
    apps: List<AppEntry>,
    labels: Boolean,
    open: (AppEntry) -> Unit,
    hold: (AppEntry) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        apps.chunked(4).forEach { row ->
            Row {
                row.forEach { AppIcon(it, labels, Modifier.weight(1f), open, hold) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppIcon(
    app: AppEntry,
    label: Boolean,
    modifier: Modifier,
    open: (AppEntry) -> Unit,
    hold: (AppEntry) -> Unit,
) {
    Column(
        modifier.combinedClickable(onClick = { open(app) }, onLongClick = { hold(app) }),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(app.icon, app.label, Modifier.size(60.dp).clip(RoundedCornerShape(15.dp)))
        if (label) Text(
            app.label, color = Color.White, fontSize = 12.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f)),
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
        )
    }
}

@Composable
private fun Library(
    apps: List<AppEntry>,
    glass: Float,
    open: (AppEntry) -> Unit,
    hold: (AppEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val found = remember(apps, query) { apps.filter { it.label.contains(query.trim(), ignoreCase = true) } }
    val groups = remember(apps) { apps.groupBy { categoryName(it.category) } }
    var openGroup by remember { mutableStateOf<Int?>(null) }
    BackHandler(openGroup != null || query.isNotEmpty()) { openGroup = null; query = "" }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Box(Modifier.fillMaxWidth().glass(glass, 24).padding(horizontal = 18.dp, vertical = 13.dp)) {
            if (query.isEmpty()) Text(stringResource(R.string.search), color = Color.White.copy(alpha = 0.7f))
            BasicTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                cursorBrush = SolidColor(Color.White),
            )
        }
        Spacer(Modifier.height(14.dp))
        val group = openGroup
        if (query.isNotBlank() || group != null) {
            val list = if (query.isNotBlank()) found else groups[group].orEmpty()
            LazyVerticalGrid(
                GridCells.Fixed(4),
                Modifier.fillMaxSize().glass(glass),
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (query.isBlank() && group != null) item(span = { GridItemSpan(maxLineSpan) }) {
                    MenuButton("‹  " + stringResource(group)) { openGroup = null }
                }
                items(list, key = { it.key }) { AppIcon(it, true, Modifier, open, hold) }
            }
        } else {
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(groups.keys.toList(), key = { it }) { name ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(
                            Modifier.fillMaxWidth().aspectRatio(1f).glass(glass)
                                .clickable { openGroup = name }.padding(12.dp),
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            val preview = groups[name].orEmpty().take(4)
                            repeat(2) { row ->
                                Row {
                                    repeat(2) { column ->
                                        val app = preview.getOrNull(row * 2 + column)
                                        if (app == null) Spacer(Modifier.weight(1f))
                                        else AppIcon(app, false, Modifier.weight(1f), open, hold)
                                    }
                                }
                            }
                        }
                        Text(stringResource(name), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun Sheet(close: () -> Unit, top: Boolean, content: @Composable ColumnScope.() -> Unit) {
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
private fun Title(text: String) =
    Text(text, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)

@Composable
private fun MenuButton(text: String, modifier: Modifier = Modifier, active: Boolean = false, action: () -> Unit) {
    Box(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(18.dp))
            .background(if (active) Color(0xFF4C6FFF) else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = action).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, color = Color.White, fontSize = 15.sp) }
}

@Composable
private fun ControlCenter(glass: Float, setGlass: (Float) -> Unit, openRocket: () -> Unit) {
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
    Text(stringResource(R.string.volume), color = Color.White, fontSize = 13.sp)
    Slider(
        volume,
        {
            volume = it
            // Do Not Disturb can forbid volume changes; ignore instead of crashing.
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0) }
        },
        valueRange = 0f..max.toFloat(),
    )
    Text(stringResource(R.string.glass), color = Color.White, fontSize = 13.sp)
    Slider(glass, setGlass, valueRange = 0.1f..0.9f)
    MenuButton(stringResource(R.string.wallpaper)) { context.open(Intent(Intent.ACTION_SET_WALLPAPER)) }
    MenuButton(stringResource(R.string.default_launcher)) { context.requestDefaultLauncher() }
}

@Composable
private fun ColumnScope.Rocket(apps: List<AppEntry>, start: (List<String>) -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(emptySet<String>()) }
    val packages = remember(apps) { apps.distinctBy { it.component.packageName } }

    Title("🚀 " + stringResource(R.string.rocket))
    Text(remember { context.memoryText() }, color = Color.White)
    Text(remember { context.storageText() }, color = Color.White)
    MenuButton(stringResource(R.string.clean)) { context.openStorageCleaner() }
    Title(stringResource(R.string.stop_title))
    Text(stringResource(R.string.stop_help), color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
    LazyColumn(Modifier.height(260.dp)) {
        items(packages, key = { it.key }) { app ->
            val name = app.component.packageName
            val toggle = { selected = if (name in selected) selected - name else selected + name }
            Row(
                Modifier.fillMaxWidth().clickable { toggle() }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(app.icon, null, Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)))
                Text(app.label, color = Color.White, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                Checkbox(name in selected, { toggle() })
            }
        }
    }
    MenuButton(stringResource(R.string.stop_start, selected.size), active = selected.isNotEmpty()) {
        if (selected.isNotEmpty()) start(selected.toList())
    }
}

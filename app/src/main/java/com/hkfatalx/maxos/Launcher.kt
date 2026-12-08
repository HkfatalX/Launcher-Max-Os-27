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
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager

private enum class Panel { NONE, CONTROL, ROCKET }

/** Page 0 is the widget screen, 1..n are home pages, the last one is the library. */
private const val FIRST_HOME = 1

private data class IconStyle(val size: Int = 60, val labels: Boolean = true)
private val LocalIcons = compositionLocalOf { IconStyle() }

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val blue = Color(0xFF4C6FFF)
    val track = Color(0x554C6FFF)
    val scheme = if (isSystemInDarkTheme()) darkColorScheme(primary = blue, onPrimary = Color.White, secondaryContainer = track)
        else lightColorScheme(primary = blue, onPrimary = Color.White, secondaryContainer = track)
    MaterialTheme(scheme, content = content)
}

/** Translucent "glass": cheap on weak phones, no live blur. */
@Composable
private fun Modifier.glass(opacity: Float, radius: Int = 28): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    val base = if (isSystemInDarkTheme()) Color(0xFF1B2038) else Color(0xFFE8ECF8)
    return clip(shape)
        .background(base.copy(alpha = opacity))
        .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
}

@Composable
fun LauncherScreen(
    apps: List<AppEntry>,
    store: Store,
    settings: Int,
    homePresses: Int,
    forceStop: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    // Read again every time the launcher comes back from the settings screen.
    val glass = remember(settings) { store.glass }
    val icons = remember(settings) { IconStyle(store.iconSize, store.labels) }
    var searching by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<String?>(null) }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    var dock by remember { mutableStateOf(store.list("dock") ?: emptyList()) }
    var home by remember { mutableStateOf(store.list("home") ?: emptyList()) }
    var recent by remember { mutableStateOf(store.list("recent") ?: emptyList()) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }

    // First run: phone, messages, browser and camera in the dock.
    LaunchedEffect(apps) {
        if (apps.isEmpty() || store.list("dock") != null) return@LaunchedEffect
        dock = context.defaultDock(apps)
        home = apps.map { it.key }.filter { it !in dock }.take(16)
        store.save("dock", dock)
        store.save("home", home)
    }

    fun setDock(keys: List<String>) { dock = keys; store.save("dock", keys) }
    fun setHome(keys: List<String>) { home = keys; store.save("home", keys) }

    val open: (AppEntry) -> Unit = {
        recent = (listOf(it.key) + recent).distinct().take(8)
        store.save("recent", recent)
        context.launch(it)
    }
    val hold: (AppEntry) -> Unit = { menuFor = it }
    // Edit mode: tap one icon, then another, to swap their places.
    val pick: (AppEntry) -> Unit = { app ->
        val chosen = picked
        when {
            chosen == null -> picked = app.key
            chosen == app.key -> picked = null
            else -> {
                if (chosen in home && app.key in home) setHome(home.swapped(chosen, app.key))
                else if (chosen in dock && app.key in dock) setDock(dock.swapped(chosen, app.key))
                picked = null
            }
        }
    }
    fun stopEditing() { editing = false; picked = null }

    val homeApps = home.mapNotNull { byKey[it] }
    val suggestions = (recent + home).distinct().mapNotNull { byKey[it] }.take(8)
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.3f)
    val screen = LocalConfiguration.current.screenHeightDp
    // How many icon rows fit, so nothing is cut on small screens or big fonts.
    val rowHeight = icons.size + 20 + (16 * fontScale).toInt()
    val firstRows = ((screen - (170 * fontScale).toInt() - 160) / rowHeight).coerceIn(2, 6)
    val otherRows = ((screen - 200) / rowHeight).coerceIn(3, 7)
    val first = homeApps.take(firstRows * 4)
    val rest = homeApps.drop(firstRows * 4).chunked(otherRows * 4)
    val homeCount = 1 + rest.size
    val pages = homeCount + 2
    val pager = rememberPagerState(initialPage = FIRST_HOME) { pages }
    val focus = LocalFocusManager.current

    LaunchedEffect(pager.currentPage) { focus.clearFocus() }
    LaunchedEffect(homePresses) {
        if (homePresses > 0) {
            panel = Panel.NONE
            menuFor = null
            searching = false
            stopEditing()
            pager.animateScrollToPage(FIRST_HOME)
        }
    }
    val scope = rememberCoroutineScope()
    BackHandler {
        when {
            menuFor != null -> menuFor = null
            panel != Panel.NONE -> panel = Panel.NONE
            editing -> stopEditing()
            else -> scope.launch { pager.animateScrollToPage(FIRST_HOME) }
        }
    }

    // Signed distance (in pages) from the home area: negative left, positive right.
    // Read only while drawing, so swiping does not recompose the screen.
    fun outside(): Float {
        val position = pager.currentPage + pager.currentPageOffsetFraction
        return when {
            position < FIRST_HOME -> position - FIRST_HOME
            position > homeCount -> position - homeCount
            else -> 0f
        }
    }

    CompositionLocalProvider(LocalIcons provides icons) {
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Color.Black, alpha = 0.6f * kotlin.math.abs(outside()).coerceAtMost(1f))
        }
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize().systemBarsPadding()) { page ->
            when (page) {
                0 -> Today(suggestions, glass, fontScale, open, hold) { panel = Panel.ROCKET }
                pages - 1 -> Library(apps, suggestions, glass, open, hold)
                else -> Column(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            // Swipe down: right side opens the control center, elsewhere the search.
                            var total = 0f
                            var right = false
                            detectVerticalDragGestures(
                                onDragStart = { total = 0f; right = it.x > size.width * 0.66f },
                                onDragEnd = {
                                    if (total > 120f) {
                                        if (right) panel = Panel.CONTROL else searching = true
                                    }
                                },
                            ) { _, amount -> total += amount }
                        }
                        .pointerInput(Unit) { detectTapGestures(onLongPress = { editing = true }) }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (page == FIRST_HOME) {
                        Row(Modifier.height((150 * fontScale).dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            WeatherWidget(Modifier.weight(1f).fillMaxHeight())
                            DateWidget(Modifier.weight(1f).fillMaxHeight())
                        }
                        if (editing) EditableRows(first, picked, pick) { setHome(home - it) }
                        else AppRows(first, open, hold)
                    } else {
                        val shown = rest.getOrElse(page - FIRST_HOME - 1) { emptyList() }
                        if (editing) EditableRows(shown, picked, pick) { setHome(home - it) }
                        else AppRows(shown, open, hold)
                    }
                }
            }
        }

        // Dock and page dots slide away together with the home pages.
        Column(
            Modifier.align(Alignment.BottomCenter).systemBarsPadding()
                .graphicsLayer { translationX = -outside().coerceIn(-1f, 1f) * size.width },
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
                repeat(homeCount) {
                    val selected = it + FIRST_HOME == pager.currentPage
                    Box(
                        Modifier.padding(3.dp).size(7.dp)
                            .background(Color.White.copy(alpha = if (selected) 1f else 0.4f), CircleShape)
                    )
                }
            }
            Row(
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                    .widthIn(max = 520.dp).fillMaxWidth().glass(glass, 32).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dock.mapNotNull { byKey[it] }.forEach { app ->
                    if (editing) Editable(app, picked, Modifier.weight(1f), false, pick) { setDock(dock - it) }
                    else AppIcon(app, false, Modifier.weight(1f), open, hold)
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

        if (editing) Box(Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(8.dp)) {
            MenuButton(stringResource(R.string.done), Modifier.width(130.dp), active = true) { stopEditing() }
        }
        if (searching) SearchScreen(apps, suggestions, open) { searching = false }

        when (panel) {
            Panel.CONTROL -> Sheet({ panel = Panel.NONE }, top = true) {
                ControlCenter { panel = Panel.ROCKET }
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
                item(R.string.edit_screen) { editing = true }
                item(R.string.app_info) { context.open(detailsIntent(app.component.packageName)) }
                item(R.string.uninstall) { context.open(uninstallIntent(app.component.packageName)) }
            }
        }
    }
    }
}

private fun List<String>.swapped(a: String, b: String): List<String> =
    map { if (it == a) b else if (it == b) a else it }

@Composable
private fun EditableRows(apps: List<AppEntry>, picked: String?, pick: (AppEntry) -> Unit, remove: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        apps.chunked(4).forEach { row ->
            Row {
                row.forEach { Editable(it, picked, Modifier.weight(1f), true, pick, remove) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Editable(
    app: AppEntry,
    picked: String?,
    modifier: Modifier,
    label: Boolean,
    pick: (AppEntry) -> Unit,
    remove: (String) -> Unit,
) {
    Box(modifier) {
        val selected = if (picked == app.key) Modifier.background(Color.White.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
            else Modifier
        AppIcon(app, label, Modifier.fillMaxWidth().then(selected), pick, pick)
        Box(
            Modifier.align(Alignment.TopStart).padding(start = 4.dp).size(26.dp)
                .background(Color(0xE6606478), CircleShape).clickable { remove(app.key) },
            contentAlignment = Alignment.Center,
        ) { Text("−", color = Color.White, fontSize = 18.sp) }
    }
}

/** Widget screen, to the left of the first home page. */
@Composable
private fun Today(
    suggestions: List<AppEntry>,
    glass: Float,
    fontScale: Float,
    open: (AppEntry) -> Unit,
    hold: (AppEntry) -> Unit,
    openRocket: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (suggestions.isNotEmpty()) Box(Modifier.fillMaxWidth().glass(glass).padding(vertical = 14.dp)) {
                AppRows(suggestions, open, hold, labels = false)
            }
            CalendarWidget(Modifier.fillMaxWidth().height((200 * fontScale).dp))
            Row(Modifier.height((160 * fontScale).dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ClockWidget(Modifier.weight(1f).fillMaxHeight())
                BatteryWidget(Modifier.weight(1f).fillMaxHeight())
            }
            MenuCard("🚀  " + stringResource(R.string.rocket), openRocket)
        }
    }
}

@Composable
private fun MenuCard(text: String, action: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Ink)
            .clickable(onClick = action).padding(18.dp)
    ) { Text(text, color = Fg, fontSize = 16.sp) }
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
    open: (AppEntry) -> Unit,
    hold: (AppEntry) -> Unit,
    labels: Boolean = true,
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
        // Shrinks to the available cell, never larger than 60dp.
        Image(
            app.icon, app.label,
            Modifier.widthIn(max = LocalIcons.current.size.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(23)),
        )
        if (label && LocalIcons.current.labels) Text(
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
    suggestions: List<AppEntry>,
    glass: Float,
    open: (AppEntry) -> Unit,
    hold: (AppEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val found = remember(apps, query) { apps.filter { it.label.contains(query.trim(), ignoreCase = true) } }
    val categories = remember(apps) { apps.groupBy { categoryName(it.category) } }
    val newest = remember(apps) { apps.sortedByDescending { it.installed }.take(8) }
    val top = linkedMapOf<Int, List<AppEntry>>()
    if (suggestions.isNotEmpty()) top[R.string.suggestions] = suggestions
    if (newest.isNotEmpty()) top[R.string.recently_added] = newest
    val groups = top + categories
    var openGroup by remember { mutableStateOf<Int?>(null) }
    BackHandler(openGroup != null || query.isNotEmpty()) { openGroup = null; query = "" }
    val columns = if (LocalConfiguration.current.screenWidthDp >= 600) 4 else 2

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp)) {
        Box(Modifier.fillMaxWidth().glass(glass, 24).padding(horizontal = 18.dp, vertical = 13.dp)) {
            if (query.isEmpty()) Text(
                stringResource(R.string.search), color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.Center),
            )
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
                GridCells.Fixed(columns * 2),
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (query.isBlank() && group != null) item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "‹  " + stringResource(group), color = Color.White, fontSize = 18.sp,
                        modifier = Modifier.fillMaxWidth().clickable { openGroup = null }.padding(10.dp),
                    )
                }
                items(list, key = { it.key }) { AppIcon(it, true, Modifier, open, hold) }
            }
        } else {
            LazyVerticalGrid(
                GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(groups.keys.toList(), key = { it }) { name ->
                    Folder(stringResource(name), groups[name].orEmpty(), glass, open, hold) { openGroup = name }
                }
            }
        }
    }
}

/** Three big icons plus a cluster of small ones that opens the whole category. */
@Composable
private fun Folder(
    name: String,
    apps: List<AppEntry>,
    glass: Float,
    open: (AppEntry) -> Unit,
    hold: (AppEntry) -> Unit,
    expand: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.fillMaxWidth().aspectRatio(1f).glass(glass).clickable(onClick = expand).padding(12.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            repeat(2) { row ->
                Row {
                    repeat(2) { column ->
                        val index = row * 2 + column
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (index == 3 && apps.size > 4) {
                                Column(
                                    Modifier.size(60.dp).clickable(onClick = expand),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    apps.drop(3).take(4).chunked(2).forEach { pair ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            pair.forEach {
                                                Image(it.icon, null, Modifier.size(28.dp).clip(RoundedCornerShape(23)))
                                            }
                                        }
                                    }
                                }
                            } else {
                                apps.getOrNull(index)?.let { AppIcon(it, false, Modifier, open, hold) }
                            }
                        }
                    }
                }
            }
        }
        Text(
            name, color = Color.White, fontSize = 13.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

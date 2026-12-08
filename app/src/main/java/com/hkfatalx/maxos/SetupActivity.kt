package com.hkfatalx.maxos

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Opened from the app icon: asks to become the home screen, then holds the settings. */
class SetupActivity : ComponentActivity() {
    private var isDefault by mutableStateOf(false)
    private var resumes by mutableIntStateOf(0)
    private var page by mutableStateOf("main")
    private val stopQueue = ArrayDeque<String>()
    private var waitingForReturn = false

    private val notificationRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val roleRequest =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            isDefault = isDefaultLauncher()
            if (isDefault) showHome()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(this)
        isDefault = isDefaultLauncher()
        page = savedInstanceState?.getString("page") ?: intent.getStringExtra("page") ?: "main"
        setContent { AppTheme { Screen(store) } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("page", page)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("page")?.let { page = it }
    }

    // Permissions and the default app can change in system settings at any time.
    override fun onResume() {
        super.onResume()
        isDefault = isDefaultLauncher()
        resumes++
        GameService.sync(this)
        if (waitingForReturn) {
            waitingForReturn = false
            window.decorView.post { openNext() }
        }
    }

    private fun openNext() {
        val next = stopQueue.removeFirstOrNull() ?: return
        try {
            startActivity(detailsIntent(next))
            waitingForReturn = true
        } catch (e: Exception) {
            toast(R.string.unavailable)
        }
    }

    private fun forceStop(packages: List<String>) {
        stopQueue.clear()
        stopQueue.addAll(packages)
        openNext()
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationRequest.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun askToBeDefault() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roles = getSystemService(RoleManager::class.java)
            if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                roleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
                return
            }
        }
        chooseInSettings()
    }

    private fun chooseInSettings() {
        open(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    private fun showHome() {
        open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
    }

    @Composable
    private fun Screen(store: Store) {
        val background = if (isSystemInDarkTheme()) Color(0xFF0B0E1C) else Color(0xFFEEF0F8)
        BackHandler(page != "main") { page = "main" }
        // key() gives each page its own scroll position.
        key(page) {
            Column(
                Modifier.fillMaxSize().background(background).systemBarsPadding().imePadding()
                    .verticalScroll(rememberScrollState()).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (page != "main") MenuButton("‹  " + stringResource(R.string.back), Modifier.width(140.dp)) {
                        page = "main"
                    }
                    when (page) {
                        "look" -> Look(store)
                        "apps" -> Section { UnusedApps(store, resumes, ::forceStop) }
                        "game" -> {
                            Section { GameAssistant(store, resumes, ::askNotifications) }
                            Section { GameList(store) }
                        }
                        "vpn" -> Section { VpnSection() }
                        "update" -> Updates()
                        else -> Main()
                    }
                }
            }
        }
    }

    @Composable
    private fun Main() {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1B2470), Color(0xFF6D4BFF), Color(0xFF2FB8FF))))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF10143A))) {
                Image(painterResource(R.drawable.ic_fg), null, Modifier.fillMaxSize())
            }
            Text("Max OS 27", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(if (isDefault) R.string.is_default else R.string.setup_help),
                color = Color.White, fontSize = 15.sp,
            )
        }
        if (!isDefault) {
            MenuButton(stringResource(R.string.default_launcher), active = true) { askToBeDefault() }
            MenuButton(stringResource(R.string.choose_in_settings)) { chooseInSettings() }
            return
        }
        MenuButton(stringResource(R.string.show_home), active = true) { showHome() }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Tile("🎨", R.string.look, Color(0xFF8B5CF6)) { page = "look" }
            Tile("🧹", R.string.unused_title, Color(0xFF22C55E)) { page = "apps" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Tile("🎮", R.string.game_title, Color(0xFFF97316)) { page = "game" }
            Tile("🛡️", R.string.vpn, Color(0xFF06B6D4)) { page = "vpn" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Tile("⬆️", R.string.updates, Color(0xFF4C6FFF)) { page = "update" }
            Tile("📱", R.string.change_launcher, Color(0xFF64748B)) { chooseInSettings() }
        }
        MenuButton(stringResource(R.string.app_info)) { open(detailsIntent(packageName)) }
    }

    @Composable
    private fun RowScope.Tile(emoji: String, title: Int, color: Color, action: () -> Unit) {
        Column(
            Modifier.weight(1f).heightIn(min = 140.dp).clip(RoundedCornerShape(28.dp)).background(Ink)
                .clickable(onClick = action).padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier.size(52.dp).background(color.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(emoji, fontSize = 26.sp) }
            Text(
                stringResource(title), color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }

    @Composable
    private fun Section(content: @Composable ColumnScope.() -> Unit) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Ink).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }

    @Composable
    private fun Look(store: Store) {
        var glass by remember { mutableFloatStateOf(store.glass) }
        var icon by remember { mutableIntStateOf(store.iconSize) }
        var labels by remember { mutableStateOf(store.labels) }
        var city by remember { mutableStateOf(store.city) }
        var typed by remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        Section {
            Title(stringResource(R.string.look))
            Text(stringResource(R.string.glass), color = Fg)
            Slider(glass, { glass = it; store.glass = it }, valueRange = 0.1f..0.9f)
            Text(stringResource(R.string.icon_size), color = Fg)
            Slider(icon.toFloat(), { icon = it.toInt(); store.iconSize = icon }, valueRange = 48f..68f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.show_labels), color = Fg, modifier = Modifier.weight(1f))
                Switch(labels, { labels = it; store.labels = it })
            }
            MenuButton(stringResource(R.string.wallpaper)) { open(Intent(Intent.ACTION_SET_WALLPAPER)) }
        }
        Section {
            Title(stringResource(R.string.weather))
            if (city.isNotEmpty()) Text(city, color = Fg, fontSize = 18.sp)
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Fg.copy(alpha = 0.1f)).padding(16.dp)
            ) {
                if (typed.isEmpty()) Text(stringResource(R.string.city), color = Fg.copy(alpha = 0.6f))
                BasicTextField(
                    typed, { typed = it }, Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = TextStyle(color = Fg, fontSize = 16.sp), cursorBrush = SolidColor(Fg),
                )
            }
            MenuButton(stringResource(R.string.save), active = typed.isNotBlank()) {
                if (typed.isNotBlank()) scope.launch {
                    val found = withContext(Dispatchers.IO) { runCatching { findCity(typed) }.getOrDefault(false) }
                    if (found) { city = store.city; typed = "" } else toast(R.string.city_not_found)
                }
            }
            Text("Weather data by Open-Meteo.com", color = Fg.copy(alpha = 0.6f), fontSize = 11.sp)
        }
    }

    @Composable
    private fun Updates() {
        var state by remember { mutableStateOf<Result<Release?>?>(null) }
        var attempt by remember { mutableIntStateOf(0) }
        LaunchedEffect(attempt) {
            state = null
            state = withContext(Dispatchers.IO) { runCatching { findUpdate() } }
        }
        Section {
            val result = state
            val release = result?.getOrNull()
            if (release != null) {
                UpdateContent(release, null)
            } else {
                Title(stringResource(R.string.updates))
                Text(
                    stringResource(
                        when {
                            result == null -> R.string.update_checking
                            result.isFailure -> R.string.update_offline
                            else -> R.string.update_none
                        }
                    ),
                    color = Fg,
                )
                MenuButton(stringResource(R.string.update_check)) { attempt++ }
            }
            Text(versionName(), color = Fg.copy(alpha = 0.6f), fontSize = 12.sp)
        }
    }
}

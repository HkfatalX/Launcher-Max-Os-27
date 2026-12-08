package com.hkfatalx.maxos

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.isSystemInDarkTheme

/** Opened from the app icon: asks to become the home screen, then holds the settings. */
class SetupActivity : ComponentActivity() {
    private var isDefault by mutableStateOf(false)

    private var resumes by mutableIntStateOf(0)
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
        setContent { AppTheme { Screen(store) } }
    }

    // The user can change the default in system settings at any time.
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
        var glass by remember { mutableFloatStateOf(store.glass) }
        val background = if (isSystemInDarkTheme()) Color(0xFF0B0E1C) else Color(0xFFEEF0F8)
        Column(
            Modifier.fillMaxSize().background(background).systemBarsPadding()
                .verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Max OS 27", color = Fg, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            if (!isDefault) {
                Text(stringResource(R.string.setup_help), color = Fg, fontSize = 16.sp)
                MenuButton(stringResource(R.string.default_launcher), active = true) { askToBeDefault() }
                MenuButton(stringResource(R.string.choose_in_settings)) { chooseInSettings() }
            } else {
                Text(stringResource(R.string.is_default), color = Fg, fontSize = 16.sp)
                MenuButton(stringResource(R.string.show_home), active = true) { showHome() }
                Text(stringResource(R.string.glass), color = Fg)
                Slider(glass, { glass = it; store.glass = it }, valueRange = 0.1f..0.9f)
                MenuButton(stringResource(R.string.wallpaper)) { open(Intent(Intent.ACTION_SET_WALLPAPER)) }
                UnusedApps(store, resumes, ::forceStop)
                GameAssistant(store, resumes, ::askNotifications)
                VpnSection()
                Title(stringResource(R.string.settings))
                MenuButton(stringResource(R.string.change_launcher)) { chooseInSettings() }
                MenuButton(stringResource(R.string.app_info)) { open(detailsIntent(packageName)) }
            }
        }
    }
}

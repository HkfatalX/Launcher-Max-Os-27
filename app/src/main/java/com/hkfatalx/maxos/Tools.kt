package com.hkfatalx.maxos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
private fun Help(text: Int) = Text(stringResource(text), color = Fg.copy(alpha = 0.75f), fontSize = 13.sp)

/** [resumes] changes every time the screen comes back, so permissions are read again. */
@Composable
fun UnusedApps(store: Store, resumes: Int, start: (List<String>) -> Unit) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(emptyList<AppEntry>()) }
    var unchecked by remember { mutableStateOf(emptySet<String>()) }
    var version by remember { mutableIntStateOf(0) }
    LaunchedEffect(resumes, version) {
        list = withContext(Dispatchers.Default) { context.stoppableApps(loadApps(context)) }
    }

    Title(stringResource(R.string.unused_title))
    Help(R.string.unused_help)
    if (!context.hasUsageAccess()) {
        MenuButton(stringResource(R.string.allow_usage), active = true) { context.open(usageAccessIntent()) }
        return
    }
    if (list.isEmpty()) Help(R.string.nothing_to_stop)
    list.forEach { app ->
        val name = app.component.packageName
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(name !in unchecked, { unchecked = if (it) unchecked - name else unchecked + name })
            Image(app.icon, null, Modifier.size(32.dp))
            Text(app.label, color = Fg, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
            MenuButton(stringResource(R.string.protect), Modifier.width(110.dp)) {
                store.protectedApps = store.protectedApps + name
                version++
            }
        }
    }
    val chosen = list.map { it.component.packageName }.filter { it !in unchecked }
    if (chosen.isNotEmpty()) {
        MenuButton(stringResource(R.string.stop_start, chosen.size), active = true) { start(chosen) }
    }
    if (store.protectedApps.isNotEmpty()) {
        MenuButton(stringResource(R.string.clear_protected, store.protectedApps.size)) {
            store.protectedApps = emptySet()
            version++
        }
    }
}

@Composable
fun GameAssistant(store: Store, resumes: Int, askNotifications: () -> Unit) {
    val context = LocalContext.current
    var enabled by remember(resumes) { mutableStateOf(store.gameAssistant) }
    val usage = remember(resumes) { context.hasUsageAccess() }
    val overlay = remember(resumes) { Settings.canDrawOverlays(context) }

    Title(stringResource(R.string.game_title))
    Help(R.string.game_about)
    if (!usage) MenuButton(stringResource(R.string.allow_usage)) { context.open(usageAccessIntent()) }
    if (!overlay) MenuButton(stringResource(R.string.allow_overlay)) { context.open(context.overlayIntent()) }
    if (!usage || !overlay) {
        Help(R.string.restricted_help)
        MenuButton(stringResource(R.string.app_info)) { context.open(detailsIntent(context.packageName)) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.game_enable), color = Fg, modifier = Modifier.weight(1f))
        Switch(
            enabled && usage && overlay,
            {
                enabled = it
                store.gameAssistant = it
                if (it) askNotifications()
                GameService.sync(context)
            },
            enabled = usage && overlay,
        )
    }
    if (enabled && usage && overlay) {
        MenuButton(stringResource(R.string.game_test)) {
            GameService.test(context)
            context.toast(R.string.game_test_hint)
        }
    }
}

/** Countries that restrict VPN use: show a warning instead of suggestions. */
private val VPN_RESTRICTED = setOf("CN", "RU", "BY", "IR", "KP", "TM", "IQ", "MM")

private fun Context.country(): String {
    val network = getSystemService(TelephonyManager::class.java)?.networkCountryIso.orEmpty()
    return network.ifEmpty { Locale.getDefault().country }.uppercase(Locale.ROOT)
}

@Composable
fun VpnSection() {
    val context = LocalContext.current
    val country = remember { context.country() }
    Title("VPN")
    if (country in VPN_RESTRICTED) {
        Help(R.string.vpn_restricted)
        return
    }
    Help(R.string.vpn_about)
    fun store(id: String) = context.open(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))
    )
    MenuButton(stringResource(R.string.vpn_proton)) { store("ch.protonvpn.android") }
    MenuButton(stringResource(R.string.vpn_warp)) { store("com.cloudflare.onedotonedotonedotone") }
}

/** Some games do not tell Android they are games; the user can mark them here. */
@Composable
fun GameList(store: Store) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
    var marked by remember { mutableStateOf(store.games) }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.Default) { loadApps(context).distinctBy { it.component.packageName } }
    }
    Title(stringResource(R.string.games_list))
    Help(R.string.games_list_help)
    apps.forEach { app ->
        val name = app.component.packageName
        val automatic = remember(name) { name !in store.games && context.isGame(name) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(app.icon, null, Modifier.size(36.dp))
            Text(app.label, color = Fg, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            Switch(
                automatic || name in marked,
                {
                    marked = if (it) marked + name else marked - name
                    store.games = marked
                },
                enabled = !automatic,
            )
        }
    }
}

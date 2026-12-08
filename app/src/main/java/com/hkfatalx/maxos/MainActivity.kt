package com.hkfatalx.maxos

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private var apps by mutableStateOf(emptyList<AppEntry>())
    private var homePresses by mutableIntStateOf(0)
    private var settings by mutableIntStateOf(0)
    private var update by mutableStateOf<Release?>(null)
    private var checkedUpdateAt = 0L
    private val stopQueue = ArrayDeque<String>()
    private var waitingForReturn = false
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload()
        override fun onPackageRemoved(packageName: String, user: UserHandle) = reload()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
        override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        getSystemService(LauncherApps::class.java).registerCallback(packageCallback, main)
        reload()
        val store = Store(this)
        setContent {
            AppTheme {
                LauncherScreen(apps, store, settings, homePresses, ::forceStopQueue)
                update?.let { release ->
                    Sheet({ snooze() }, top = false) { UpdateContent(release) { snooze() } }
                }
            }
        }
    }

    /**
     * Only for builds signed with the fixed key (others cannot install over themselves).
     * At most every 6 hours, and quiet for a day after "Later".
     */
    private fun checkForUpdate() {
        if (!resources.getBoolean(R.bool.fixed_key)) return
        val now = System.currentTimeMillis()
        if (now - checkedUpdateAt < 6 * 60 * 60_000L) return
        if (now - Store(this).updateSnoozedAt < 24 * 60 * 60_000L) return
        checkedUpdateAt = now
        worker.execute {
            val found = runCatching { findUpdate() }
            main.post {
                if (found.isSuccess) update = found.getOrNull() else checkedUpdateAt = 0L
            }
        }
    }

    private fun snooze() {
        Store(this).updateSnoozedAt = System.currentTimeMillis()
        update = null
    }

    private fun reload() {
        worker.execute {
            val loaded = loadApps(applicationContext)
            main.post { apps = loaded }
        }
    }

    private fun forceStopQueue(packages: List<String>) {
        stopQueue.clear()
        stopQueue.addAll(packages)
        openNextInQueue()
    }

    private fun openNextInQueue() {
        val next = stopQueue.removeFirstOrNull() ?: return
        // No NEW_TASK here, so Back returns to the launcher and the queue continues.
        try {
            startActivity(detailsIntent(next))
            waitingForReturn = true
        } catch (e: Exception) {
            toast(R.string.unavailable)
        }
    }

    override fun onResume() {
        super.onResume()
        // Settings may have changed it.
        settings++
        checkForUpdate()
        GameService.sync(this)
        if (waitingForReturn) {
            waitingForReturn = false
            main.post { openNextInQueue() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing Home cancels a running queue and goes to the first page.
        stopQueue.clear()
        waitingForReturn = false
        homePresses++
    }

    override fun onDestroy() {
        getSystemService(LauncherApps::class.java).unregisterCallback(packageCallback)
        worker.shutdown()
        super.onDestroy()
    }
}

package com.hkfatalx.maxos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors

/** Optional game assistant: a small button on the screen edge, only while a game is open. */
class GameService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var bubble: View? = null
    private var panel: View? = null
    private var current: String? = null
    private var checkedAt = 0L
    private var apps = emptyList<AppEntry>()
    private var testUntil = 0L

    private val windows by lazy { getSystemService(WindowManager::class.java) }

    private val tick = object : Runnable {
        override fun run() {
            if (!ready(this@GameService)) {
                stopSelf()
                return
            }
            if (getSystemService(PowerManager::class.java).isInteractive) check()
            main.postDelayed(this, 2000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1, notification())
            }
        } catch (e: Exception) {
            stopSelf()
            return
        }
        // Start looking one hour back, to catch a game that is already open.
        checkedAt = System.currentTimeMillis() - 60 * 60 * 1000L
        main.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            Store(this).gameAssistant = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == TEST) {
            testUntil = System.currentTimeMillis() + 20_000
            if (bubble == null && panel == null) showBubble()
        }
        return START_STICKY
    }

    private fun check() {
        val now = System.currentTimeMillis()
        lastResumed(checkedAt)?.let { current = it }
        checkedAt = now - 1000
        val game = current
        if (now < testUntil || (game != null && isGame(game))) {
            if (bubble == null && panel == null) showBubble()
        } else {
            hide()
        }
    }

    private fun showBubble() {
        val view = label("🚀", 18f).apply {
            gravity = Gravity.CENTER
            alpha = 0.55f
            background = rounded(0xE6101320.toInt(), 100f)
            contentDescription = getString(R.string.game_title)
            // Long press only, so it does not open by accident during play.
            setOnLongClickListener { openPanel(); true }
        }
        val params = params(dp(36), dp(36)).apply {
            gravity = Gravity.START or Gravity.TOP
            y = resources.displayMetrics.heightPixels / 4
        }
        if (runCatching { windows.addView(view, params) }.isSuccess) bubble = view
    }

    private fun openPanel() {
        val game = current
        worker.execute {
            if (apps.isEmpty()) apps = loadApps(applicationContext)
            val list = stoppableApps(apps, game).takeLast(5).reversed()
            main.post { if (bubble != null) showPanel(list) }
        }
    }

    private fun showPanel(list: List<AppEntry>) {
        remove(bubble); bubble = null
        remove(panel); panel = null
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(0xF2101320.toInt(), 24f)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        column.addView(label(getString(R.string.game_title), 17f))
        val audio = getSystemService(AudioManager::class.java)
        val inCall = audio.mode == AudioManager.MODE_IN_COMMUNICATION || audio.mode == AudioManager.MODE_IN_CALL
        if (inCall) column.addView(label(getString(R.string.game_call), 12f))
        column.addView(label(getString(if (list.isEmpty()) R.string.nothing_to_stop else R.string.game_help), 12f))
        list.forEach { app ->
            column.addView(button(app.label) {
                hide()
                open(detailsIntent(app.component.packageName))
            })
        }
        column.addView(button(getString(R.string.close)) { remove(panel); panel = null })
        val width = minOf(dp(300), resources.displayMetrics.widthPixels - dp(32))
        val params = params(width, WindowManager.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER }
        if (runCatching { windows.addView(column, params) }.isSuccess) panel = column
    }

    private fun label(text: String, size: Float) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(Color.WHITE)
        setPadding(0, dp(2), 0, dp(2))
    }

    private fun button(text: String, action: () -> Unit) = label(text, 15f).apply {
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(44)
        background = rounded(0x26FFFFFF, 14f)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * resources.displayMetrics.density
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    )

    private fun remove(view: View?) {
        if (view != null) runCatching { windows.removeView(view) }
    }

    private fun hide() {
        remove(bubble); bubble = null
        remove(panel); panel = null
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("game", getString(R.string.game_title), NotificationManager.IMPORTANCE_MIN)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, GameService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "game")
            .setSmallIcon(R.drawable.ic_fg)
            .setContentTitle(getString(R.string.game_title))
            .setContentText(getString(R.string.turn_off))
            .setContentIntent(stop)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        main.removeCallbacks(tick)
        worker.shutdown()
        hide()
        super.onDestroy()
    }

    companion object {
        private const val STOP = "stop"
        private const val TEST = "test"

        /** Shows the button for 20 seconds so the user can check it works. */
        fun test(context: Context) {
            runCatching { context.startForegroundService(Intent(context, GameService::class.java).setAction(TEST)) }
        }

        private fun ready(context: Context) = Store(context).gameAssistant &&
            context.hasUsageAccess() && Settings.canDrawOverlays(context)

        /** Call only while one of our screens is visible. Safe to call repeatedly. */
        fun sync(context: Context) {
            val intent = Intent(context, GameService::class.java)
            runCatching {
                if (ready(context)) context.startForegroundService(intent) else context.stopService(intent)
            }
        }
    }
}

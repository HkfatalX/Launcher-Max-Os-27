package com.hkfatalx.maxos

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager

fun Context.hasUsageAccess(): Boolean {
    val ops = getSystemService(AppOpsManager::class.java)
    @Suppress("DEPRECATION")
    val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
    return mode == AppOpsManager.MODE_ALLOWED
}

/** Apps that call or chat: force stopping them would silence calls and notifications. */
private val CHAT_APPS = setOf(
    "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.discord",
    "com.facebook.orca", "org.thoughtcrime.securesms", "com.skype.raider",
    "us.zoom.videomeetings", "com.google.android.apps.tachyon", "com.microsoft.teams",
    "com.google.android.gm", "com.google.android.deskclock", "com.android.deskclock",
)

private fun Context.essentialPackages(): Set<String> {
    val keyboard = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        ?.substringBefore('/')
    return setOfNotNull(
        packageName,
        keyboard,
        getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
        runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull(),
    )
}

fun Context.isGame(name: String): Boolean = name in Store(this).games || try {
    val info = packageManager.getApplicationInfo(name, 0)
    @Suppress("DEPRECATION")
    val flagged = info.flags and ApplicationInfo.FLAG_IS_GAME != 0
    info.category == ApplicationInfo.CATEGORY_GAME || flagged
} catch (e: PackageManager.NameNotFoundException) {
    false
}

/**
 * Android does not say which apps are running. The best signal is: opened in the
 * last 24 hours, not a system app, not essential, not chat, not protected.
 */
fun Context.stoppableApps(apps: List<AppEntry>, skip: String? = null): List<AppEntry> {
    if (!hasUsageAccess()) return emptyList()
    val now = System.currentTimeMillis()
    val used = getSystemService(UsageStatsManager::class.java)
        .queryAndAggregateUsageStats(now - 24 * 60 * 60 * 1000L, now)
    val keep = essentialPackages() + CHAT_APPS + Store(this).protectedApps + setOfNotNull(skip)
    return apps.distinctBy { it.component.packageName }.filter {
        val name = it.component.packageName
        val info = runCatching { packageManager.getApplicationInfo(name, 0) }.getOrNull()
        info != null &&
            info.flags and ApplicationInfo.FLAG_SYSTEM == 0 &&
            info.flags and ApplicationInfo.FLAG_STOPPED == 0 &&
            info.category != ApplicationInfo.CATEGORY_SOCIAL &&
            name !in keep &&
            (used[name]?.lastTimeUsed ?: 0L) > now - 24 * 60 * 60 * 1000L
    }.sortedBy { used[it.component.packageName]?.lastTimeUsed ?: 0L }
}

/** Latest app brought to the front between [from] and now, or null if nothing changed. */
fun Context.lastResumed(from: Long): String? {
    val events = getSystemService(UsageStatsManager::class.java)
        .queryEvents(from, System.currentTimeMillis()) ?: return null
    val event = UsageEvents.Event()
    var latest: String? = null
    while (events.hasNextEvent()) {
        events.getNextEvent(event)
        @Suppress("DEPRECATION")
        if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) latest = event.packageName
    }
    return latest
}

fun usageAccessIntent() = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

fun Context.overlayIntent() =
    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))

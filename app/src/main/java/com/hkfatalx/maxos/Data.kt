package com.hkfatalx.maxos

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.text.Collator

data class AppEntry(
    val key: String,
    val label: String,
    val component: ComponentName,
    val category: Int,
    val icon: ImageBitmap,
    val installed: Long,
)

/** Call off the main thread: decodes every icon once at a fixed size. */
fun loadApps(context: Context): List<AppEntry> {
    val launcher = context.getSystemService(LauncherApps::class.java)
    val size = (68 * context.resources.displayMetrics.density).toInt()
    val collator = Collator.getInstance()
    return launcher.getActivityList(null, Process.myUserHandle())
        .map {
            AppEntry(
                key = it.componentName.flattenToString(),
                label = it.label.toString(),
                component = it.componentName,
                category = it.applicationInfo.category,
                icon = render(it.getIcon(0), size).asImageBitmap(),
                installed = it.firstInstallTime,
            )
        }
        .sortedWith { a, b -> collator.compare(a.label, b.label) }
}

private fun render(drawable: Drawable, size: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (drawable is AdaptiveIconDrawable) {
        // Draw the layers full-bleed so the UI can apply its own rounded shape.
        val extra = size / 4
        listOfNotNull(drawable.background, drawable.foreground).forEach {
            it.setBounds(-extra, -extra, size + extra, size + extra)
            it.draw(canvas)
        }
    } else {
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
    }
    return bitmap
}

fun categoryName(category: Int): Int = when (category) {
    ApplicationInfo.CATEGORY_GAME -> R.string.cat_game
    ApplicationInfo.CATEGORY_SOCIAL -> R.string.cat_social
    ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE -> R.string.cat_media
    ApplicationInfo.CATEGORY_PRODUCTIVITY -> R.string.cat_work
    else -> R.string.cat_other
}

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("layout", Context.MODE_PRIVATE)

    fun list(name: String): List<String>? =
        prefs.getString(name, null)?.split('\n')?.filter { it.isNotEmpty() }

    fun save(name: String, keys: List<String>) =
        prefs.edit().putString(name, keys.joinToString("\n")).apply()

    var gameAssistant: Boolean
        get() = prefs.getBoolean("game", false)
        set(value) = prefs.edit().putBoolean("game", value).apply()

    var protectedApps: Set<String>
        get() = prefs.getStringSet("protected", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet("protected", value).apply()

    var games: Set<String>
        get() = prefs.getStringSet("games", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet("games", value).apply()

    var iconSize: Int
        get() = prefs.getInt("iconSize", 60)
        set(value) = prefs.edit().putInt("iconSize", value).apply()

    var labels: Boolean
        get() = prefs.getBoolean("labels", true)
        set(value) = prefs.edit().putBoolean("labels", value).apply()

    val city: String get() = prefs.getString("city", "").orEmpty()
    val coordinates: String get() = prefs.getString("coordinates", "").orEmpty()
    fun setCity(name: String, coordinates: String) =
        prefs.edit().putString("city", name).putString("coordinates", coordinates).apply()

    var updateSnoozedAt: Long
        get() = prefs.getLong("snooze", 0L)
        set(value) = prefs.edit().putLong("snooze", value).apply()

    var glass: Float
        get() = prefs.getFloat("glass", 0.35f)
        set(value) = prefs.edit().putFloat("glass", value).apply()
}

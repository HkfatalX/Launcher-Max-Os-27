package com.hkfatalx.maxos

import android.app.ActivityManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast

fun Context.toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

/** Every outside screen goes through here so a missing one never crashes the launcher. */
fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: Exception) {
    toast(R.string.unavailable)
    false
}

fun Context.launch(app: AppEntry) {
    try {
        getSystemService(LauncherApps::class.java)
            .startMainActivity(app.component, Process.myUserHandle(), null, null)
    } catch (e: Exception) {
        toast(R.string.unavailable)
    }
}

fun detailsIntent(packageName: String) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

fun uninstallIntent(packageName: String) =
    Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null))

fun Context.openStorageCleaner() {
    cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    open(Intent(StorageManager.ACTION_MANAGE_STORAGE))
}

fun Context.memoryText(): String {
    val info = ActivityManager.MemoryInfo()
    getSystemService(ActivityManager::class.java).getMemoryInfo(info)
    return getString(R.string.memory_free, size(info.availMem), size(info.totalMem))
}

fun Context.storageText(): String {
    val stat = StatFs(Environment.getDataDirectory().path)
    return getString(R.string.storage_free, size(stat.availableBytes), size(stat.totalBytes))
}

private fun Context.size(bytes: Long) = Formatter.formatShortFileSize(this, bytes)

fun Context.requestDefaultLauncher() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roles = getSystemService(RoleManager::class.java)
        if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
            // The role dialog must be started for a result, without NEW_TASK.
            (this as? android.app.Activity)?.startActivityForResult(
                roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 1
            )
            return
        }
    }
    open(Intent(Settings.ACTION_HOME_SETTINGS))
}

fun Context.setTorch(on: Boolean): Boolean = try {
    val cameras = getSystemService(CameraManager::class.java)
    val id = cameras.cameraIdList.first {
        cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    }
    cameras.setTorchMode(id, on)
    true
} catch (e: Exception) {
    toast(R.string.unavailable)
    false
}

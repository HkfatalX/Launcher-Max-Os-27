package com.hkfatalx.maxos

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import kotlin.concurrent.thread

/** Text, buttons and progress for installing a release. */
@Composable
fun ColumnScope.UpdateContent(release: Release, later: (() -> Unit)?) {
    val context = LocalContext.current.applicationContext
    var percent by remember { mutableIntStateOf(-1) }
    Title(stringResource(R.string.update_title))
    Text(stringResource(R.string.update_text, release.name), color = Fg, fontSize = 15.sp)
    if (percent >= 0) {
        LinearProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth())
        Text("$percent%", color = Fg)
    } else {
        MenuButton(stringResource(R.string.update_now), active = true) {
            percent = 0
            val main = Handler(Looper.getMainLooper())
            thread {
                try {
                    context.installUpdate(release) { main.post { percent = it } }
                } catch (e: Exception) {
                    main.post { context.toast(R.string.update_failed) }
                }
                main.post { percent = -1 }
            }
        }
        if (later != null) MenuButton(stringResource(R.string.update_later), action = later)
    }
}

package com.hkfatalx.maxos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Swipe down on the home screen: suggestions on top, search field above the keyboard. */
@Composable
fun SearchScreen(
    apps: List<AppEntry>,
    suggestions: List<AppEntry>,
    open: (AppEntry) -> Unit,
    close: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler(onBack = close)
    val shown = if (query.isBlank()) suggestions
        else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }

    fun run(app: AppEntry) {
        close()
        open(app)
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f))
            .clickable(onClick = close).systemBarsPadding().imePadding().padding(16.dp),
    ) {
        if (query.isBlank()) Text(
            stringResource(R.string.suggestions), color = Color.White, fontSize = 16.sp,
            modifier = Modifier.padding(8.dp),
        )
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.key }) { app ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable { run(app) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(app.icon, null, Modifier.size(44.dp).clip(RoundedCornerShape(23)))
                    Text(app.label, color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(start = 14.dp))
                }
            }
        }
        Box(
            Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            if (query.isEmpty()) Text(stringResource(R.string.search), color = Color.White.copy(alpha = 0.7f))
            BasicTextField(
                query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { shown.firstOrNull()?.let { run(it) } }),
            )
        }
    }
}

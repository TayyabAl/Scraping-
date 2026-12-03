package com.tayyab.scraping.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tayyab.scraping.data.Clip
import com.tayyab.scraping.data.ClipStore
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data class Detail(val id: Long) : Screen
    data object Settings : Screen
    data object Insights : Screen
}

@Composable
fun VaultApp(
    detected: MutableState<String?>,
    flash: MutableState<String?>,
    openId: MutableState<Long>,
    cursorOn: Boolean,
    onSaveClipboard: () -> Unit,
) {
    val clips by ClipStore.clips.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    LaunchedEffect(openId.value) {
        val id = openId.value
        if (id != 0L) {
            screen = Screen.Detail(id)
            openId.value = 0L
        }
    }
    LaunchedEffect(flash.value) {
        val msg = flash.value ?: return@LaunchedEffect
        flash.value = null
        snack.currentSnackbarData?.dismiss()
        snack.showSnackbar(msg)
    }

    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }

    fun toast(msg: String) {
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            snack.showSnackbar(msg)
        }
    }

    val onCopy: (Clip, Boolean) -> Unit = { c, withLink ->
        Actions.copy(ctx, c, withLink)
        toast(if (withLink && c.link.isNotBlank()) "Copied with share link" else "Copied")
    }
    val onDelete: (Clip) -> Unit = { c ->
        ClipStore.delete(c.id)
        screen = Screen.Home
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            val r = snack.showSnackbar("Capture deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) ClipStore.put(c)
        }
    }

    Scaffold(
        containerColor = Palette.Bg,
        snackbarHost = {
            SnackbarHost(snack) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = Palette.Surface2,
                    contentColor = Palette.Text,
                    actionColor = Palette.Gold,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
        floatingActionButton = {
            if (screen == Screen.Home) {
                ExtendedFloatingActionButton(
                    onClick = onSaveClipboard,
                    containerColor = Palette.BlueDeep,
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    shape = RoundedCornerShape(18.dp),
                    icon = { Icon(Icons.Outlined.ContentPaste, null) },
                    text = { Text("Save copied", fontWeight = FontWeight.SemiBold) },
                )
            }
        },
    ) { pad ->
        AnimatedContent(
            targetState = screen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.fillMaxSize().padding(pad),
            label = "screen",
        ) { s ->
            when (s) {
                Screen.Home -> HomeScreen(
                    clips = clips,
                    cursorOn = cursorOn,
                    detected = detected.value,
                    onSaveDetected = onSaveClipboard,
                    onDismissDetected = { detected.value = null },
                    onOpen = { screen = Screen.Detail(it) },
                    onSettings = { screen = Screen.Settings },
                    onInsights = { screen = Screen.Insights },
                    onCopy = { onCopy(it, true) },
                    onShare = { Actions.share(ctx, it.combined(true)) },
                )
                is Screen.Detail -> {
                    val clip = clips.firstOrNull { it.id == s.id }
                    if (clip == null) {
                        LaunchedEffect(Unit) { screen = Screen.Home }
                    } else {
                        DetailScreen(
                            clip = clip,
                            onBack = { screen = Screen.Home },
                            onCopy = onCopy,
                            onDelete = onDelete,
                            onMessage = { toast(it) },
                        )
                    }
                }
                Screen.Insights -> InsightsScreen(
                    clips = clips,
                    onBack = { screen = Screen.Home },
                    onOpen = { screen = Screen.Detail(it) },
                    onMessage = { toast(it) },
                )
                Screen.Settings -> SettingsScreen(
                    clips = clips,
                    cursorOn = cursorOn,
                    onBack = { screen = Screen.Home },
                    onMessage = { toast(it) },
                )
            }
        }
    }
}

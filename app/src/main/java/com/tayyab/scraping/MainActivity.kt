package com.tayyab.scraping

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.tayyab.scraping.cursor.ScreenCursorService
import com.tayyab.scraping.data.CaptureResult
import com.tayyab.scraping.data.ClipStore
import com.tayyab.scraping.data.Clipboard
import com.tayyab.scraping.data.Prefs
import com.tayyab.scraping.ui.ScrapingTheme
import com.tayyab.scraping.ui.VaultApp

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_ID = "open_id"
    }

    private val detected = mutableStateOf<String?>(null)
    private val flash = mutableStateOf<String?>(null)
    private val openId = mutableStateOf(0L)
    private val cursorOn = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        ClipStore.init(this)
        openId.value = intent?.getLongExtra(EXTRA_OPEN_ID, 0L) ?: 0L

        setContent {
            val light = com.tayyab.scraping.ui.ThemeStore.current.isLight
            androidx.compose.runtime.LaunchedEffect(light) {
                enableEdgeToEdge(
                    statusBarStyle = if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    else SystemBarStyle.dark(Color.TRANSPARENT),
                    navigationBarStyle = if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    else SystemBarStyle.dark(Color.TRANSPARENT),
                )
            }
            ScrapingTheme {
                VaultApp(
                    detected = detected,
                    flash = flash,
                    openId = openId,
                    cursorOn = cursorOn.value,
                    onSaveClipboard = { saveClipboard() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        cursorOn.value = ScreenCursorService.isEnabled(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openId.value = intent.getLongExtra(EXTRA_OPEN_ID, 0L)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) checkClipboard()
    }

    /** Android 10+ only allows clipboard reads while the app has focus, so we check here. */
    private fun checkClipboard() {
        val text = Clipboard.read(this) ?: return
        val hash = text.trim().hashCode()
        if (hash == Prefs.lastSeenClipboard) return
        Prefs.lastSeenClipboard = hash
        if (Prefs.autoSaveOnOpen) {
            val (result, _) = ClipStore.capture(text, "Clipboard")
            message(result)?.let { flash.value = it }
        } else {
            detected.value = text
        }
    }

    private fun saveClipboard() {
        val text = detected.value ?: Clipboard.read(this)
        detected.value = null
        if (text != null) Prefs.lastSeenClipboard = text.trim().hashCode()
        val (result, _) = ClipStore.capture(text, "Clipboard")
        flash.value = message(result) ?: "Already in vault"
    }

    private fun message(r: CaptureResult): String? = when (r) {
        CaptureResult.SAVED -> "Copied text saved to vault"
        CaptureResult.LINK_ATTACHED -> "Share link attached to your last capture"
        CaptureResult.ALREADY_SAVED -> null
        CaptureResult.EMPTY -> "Clipboard is empty"
    }
}

package com.tayyab.scraping.capture

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tayyab.scraping.MainActivity
import com.tayyab.scraping.data.CaptureResult
import com.tayyab.scraping.data.Clip
import com.tayyab.scraping.data.ClipStore
import com.tayyab.scraping.data.Clipboard
import com.tayyab.scraping.data.LinkTools
import com.tayyab.scraping.data.Prefs
import com.tayyab.scraping.ui.ActionPill
import com.tayyab.scraping.ui.Eyebrow
import com.tayyab.scraping.ui.GoldLine
import com.tayyab.scraping.ui.Palette
import com.tayyab.scraping.ui.ScrapingTheme
import kotlinx.coroutines.delay
import kotlin.concurrent.thread

/**
 * Invisible capture screen. Handles:
 *  - text selection menu (PROCESS_TEXT)
 *  - share sheet (SEND)
 *  - clipboard capture from the tile / notification (needs window focus on Android 10+)
 * Saves into the vault, puts text + link on the clipboard, shows a small confirmation card.
 */
class CaptureActivity : ComponentActivity() {

    companion object {
        const val ACTION_CLIPBOARD = "com.tayyab.scraping.CAPTURE_CLIPBOARD"
    }

    private var outcome by mutableStateOf<Pair<CaptureResult, Clip?>?>(null)
    private var waitingForClipboard = false
    private var loading by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        ClipStore.init(this)

        setContent {
            ScrapingTheme {
                CaptureOverlay(
                    loading = loading,
                    outcome = outcome,
                    onOpen = {
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                .putExtra(MainActivity.EXTRA_OPEN_ID, outcome?.second?.id ?: 0L)
                        )
                        finish()
                    },
                    onDone = { finish() },
                )
            }
        }

        when (intent?.action) {
            Intent.ACTION_PROCESS_TEXT -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                handle(text, detectSource("Selection"))
            }
            Intent.ACTION_SEND -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                    ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
                shared(text, detectSource("Shared"))
            }
            ACTION_CLIPBOARD -> waitingForClipboard = true
            else -> finish()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Android 10+ only lets the focused app read the clipboard.
        if (hasFocus && waitingForClipboard) {
            waitingForClipboard = false
            handle(Clipboard.read(this), "Clipboard")
        }
    }

    private fun detectSource(fallback: String): String {
        val pkg = callingPackage ?: referrer?.host
        return when {
            pkg == null -> fallback
            pkg.contains("linkedin", true) -> "LinkedIn"
            pkg == packageName || pkg == "android" -> fallback
            else -> try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                fallback
            }
        }
    }

    /** Share from LinkedIn gives only a link: read the post text from it, then open it selectable. */
    private fun shared(text: String?, source: String) {
        val input = text?.trim().orEmpty()
        val (body, link, _) = LinkTools.split(input)
        val isLinkedIn = link.contains("linkedin", true) || link.contains("lnkd.in", true)
        if (body.isNotEmpty() || !isLinkedIn) {
            handle(text, source)
            return
        }
        loading = true
        thread {
            val post = PostFetcher.fetch(link)
            runOnUiThread {
                loading = false
                if (post.isNullOrBlank()) {
                    handle(input, "LinkedIn")
                } else {
                    val result = ClipStore.capture(post + "\n\n" + link, "LinkedIn")
                    result.second?.let {
                        Clipboard.write(this, it.combined(true))
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                .putExtra(MainActivity.EXTRA_OPEN_ID, it.id)
                        )
                        finish()
                    } ?: run { outcome = result }
                }
            }
        }
    }

    private fun handle(text: String?, source: String) {
        val result = ClipStore.capture(text, source)
        result.second?.let { Clipboard.write(this, it.combined(true)) }
        outcome = result
    }
}

@Composable
private fun CaptureOverlay(
    loading: Boolean,
    outcome: Pair<CaptureResult, Clip?>?,
    onOpen: () -> Unit,
    onDone: () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(outcome) {
        if (outcome != null) {
            visible = true
            delay(if (outcome.first == CaptureResult.EMPTY) 2200 else 2600)
            onDone()
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (loading) {
            val shape = RoundedCornerShape(24.dp)
            Row(
                Modifier.navigationBarsPadding().padding(14.dp).fillMaxWidth().clip(shape)
                    .background(Palette.Surface).border(1.dp, Palette.Line, shape).padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(color = Palette.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Eyebrow("Scraping")
                    Text("Reading post text", color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        AnimatedVisibility(
            visible = visible && outcome != null,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        ) {
            val (result, clip) = outcome ?: return@AnimatedVisibility
            val shape = RoundedCornerShape(24.dp)
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(14.dp)
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Palette.Surface)
                    .border(1.dp, Palette.Line, shape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(18.dp)
            ) {
                val (icon, title, tint) = when (result) {
                    CaptureResult.SAVED -> Triple(Icons.Outlined.Check, "Saved to vault", Palette.Blue)
                    CaptureResult.LINK_ATTACHED -> Triple(Icons.Outlined.Link, "Share link attached", Palette.Gold)
                    CaptureResult.ALREADY_SAVED -> Triple(Icons.Outlined.Layers, "Already in vault", Palette.Muted)
                    CaptureResult.EMPTY -> Triple(Icons.Outlined.ErrorOutline, "Nothing to save", Palette.Danger)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Eyebrow("Scraping")
                        Text(title, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (clip != null) Text("Copied", color = Palette.Muted, fontSize = 12.sp)
                }
                if (clip != null) {
                    Spacer(Modifier.height(14.dp))
                    GoldLine()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        clip.title, color = Palette.Text.copy(alpha = 0.92f), fontSize = 14.sp,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp,
                    )
                    if (clip.link.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Link, null, tint = Palette.Blue, modifier = Modifier.size(15.dp))
                            Text(
                                "  " + LinkTools.pretty(clip.link), color = Palette.Blue, fontSize = 12.5.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (clip.text.isBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Link saved. Post text could not be read (private post or no internet).",
                            color = Palette.Muted, fontSize = 12.sp, lineHeight = 17.sp,
                        )
                    } else if (result == CaptureResult.SAVED && clip.link.isBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Tip: now share the post to Scraping and its link joins this text.",
                            color = Palette.Muted, fontSize = 12.sp, lineHeight = 17.sp,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionPill(Icons.Outlined.OpenInNew, "Open vault", Modifier.weight(1f), primary = true, onClick = onOpen)
                        ActionPill(Icons.Outlined.Check, "Done", Modifier.weight(1f), onClick = onDone)
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Copy some text first, then tap Save copied.",
                        color = Palette.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 46.dp),
                    )
                }
            }
        }
    }
}

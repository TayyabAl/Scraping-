package com.tayyab.scraping.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.material.icons.outlined.AdsClick
import com.tayyab.scraping.cursor.ScreenCursorService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tayyab.scraping.BuildConfig
import com.tayyab.scraping.capture.QuickNotification
import com.tayyab.scraping.data.Clip
import com.tayyab.scraping.data.ClipStore
import com.tayyab.scraping.data.Prefs

@Composable
fun SettingsScreen(
    clips: List<Clip>,
    cursorOn: Boolean,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    var autoSave by remember { mutableStateOf(Prefs.autoSaveOnOpen) }
    var withLink by remember { mutableStateOf(Prefs.copyWithLink) }
    var quick by remember { mutableStateOf(Prefs.quickNotification) }
    var confirmClear by remember { mutableStateOf(false) }
    var linkedInOnly by remember { mutableStateOf(Prefs.bubbleLinkedInOnly) }
    var bubbleHidden by remember { mutableStateOf(Prefs.bubbleHidden) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) QuickNotification.show(ctx) else onMessage("Allow notifications to show the quick button")
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Palette.Text) }
            Text("Settings", color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        GoldLine(Modifier.padding(horizontal = 18.dp))

        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard {
                Eyebrow("How to capture")
                Spacer(Modifier.height(8.dp))
                GuideSteps()
                Spacer(Modifier.height(6.dp))
                Text(
                    "Quick tile: pull down the status bar, tap the pencil (edit) icon and drag Save copied into your tiles.",
                    color = Palette.Muted, fontSize = 12.5.sp, lineHeight = 18.sp,
                )
            }

            SectionCard {
                Eyebrow("Screen Cursor  |  Advanced, needs Accessibility")
                LinkRow(
                    Icons.Outlined.AdsClick,
                    if (cursorOn) "Screen Cursor is on" else "Turn on Screen Cursor",
                    "Opens Accessibility settings",
                    if (cursorOn) Palette.Blue else Palette.Gold,
                ) {
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                ToggleRow("Show bubble only in LinkedIn", "Hide the floating bubble in other apps", linkedInOnly) {
                    linkedInOnly = it; Prefs.bubbleLinkedInOnly = it
                    ScreenCursorService.instance?.refreshBubble()
                }
                ToggleRow("Hide bubble", "Keep the service on but hide the bubble", bubbleHidden) {
                    bubbleHidden = it; Prefs.bubbleHidden = it
                    ScreenCursorService.instance?.refreshBubble()
                }
            }

            SectionCard {
                Eyebrow("Capture")
                ToggleRow("Auto-save copied text", "Saves new clipboard text every time you open the app", autoSave) {
                    autoSave = it; Prefs.autoSaveOnOpen = it
                }
                ToggleRow("Quick capture notification", "Pinned notification with a Save copied button", quick) {
                    quick = it; Prefs.quickNotification = it
                    if (it) {
                        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else QuickNotification.show(ctx)
                    } else QuickNotification.cancel(ctx)
                }
                ToggleRow("Copy with share link", "Copy button adds the post link under the text", withLink) {
                    withLink = it; Prefs.copyWithLink = it
                }
            }

            SectionCard {
                Eyebrow("Vault")
                Spacer(Modifier.height(4.dp))
                LinkRow(Icons.Outlined.IosShare, "Export all captures", "${clips.size} items as text", Palette.Text) {
                    if (clips.isEmpty()) onMessage("Vault is empty")
                    else Actions.share(ctx, clips.joinToString("\n\n- - - - -\n\n") { c ->
                        c.combined(true) + (if (c.note.isNotBlank()) "\nNote: ${c.note}" else "") +
                            "\n(${c.source}, ${fullTime(c.createdAt)})"
                    })
                }
                LinkRow(Icons.Outlined.DeleteSweep, "Clear vault", "Delete every capture", Palette.Danger) {
                    if (clips.isNotEmpty()) confirmClear = true
                }
            }

            Spacer(Modifier.height(8.dp))
            GoldLine()
            Text(
                "Scraping  v${BuildConfig.VERSION_NAME}\nPrepared by Tayyab Shoukat",
                color = Palette.Muted, fontSize = 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 24.dp),
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Palette.Surface,
            title = { Text("Clear vault?", color = Palette.Text) },
            text = { Text("All ${clips.size} captures will be deleted. This cannot be undone.", color = Palette.Muted) },
            confirmButton = {
                TextButton(onClick = { ClipStore.clearAll(); confirmClear = false; onMessage("Vault cleared") }) {
                    Text("Delete all", color = Palette.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = Palette.Text) } },
        )
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.Text, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = Palette.Muted, fontSize = 12.5.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Palette.Blue,
                uncheckedThumbColor = Palette.Muted,
                uncheckedTrackColor = Palette.Surface2,
                uncheckedBorderColor = Palette.Line,
            ),
        )
    }
}

@Composable
private fun LinkRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    sub: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = tint, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = Palette.Muted, fontSize = 12.5.sp)
        }
    }
}

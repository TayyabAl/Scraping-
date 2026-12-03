package com.tayyab.scraping.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tayyab.scraping.data.Categories
import com.tayyab.scraping.data.Clip
import com.tayyab.scraping.data.ClipStore
import com.tayyab.scraping.data.Clipboard
import com.tayyab.scraping.data.Reminders
import com.tayyab.scraping.data.SmartText
import java.util.Calendar

@Composable
private fun Chip(label: String, selected: Boolean, color: Color = Palette.Blue, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.clip(shape)
            .background(if (selected) color.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (selected) color else Palette.Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            label, color = if (selected) Palette.Text else Palette.Muted, fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
}

private fun at(dayOffset: Int, hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, dayOffset)
    set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

@Composable
fun OrganizeCard(clip: Clip, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val custom by Categories.custom.collectAsState()
    var newCat by remember { mutableStateOf<String?>(null) }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun remind(time: Long) {
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        Reminders.set(ctx, clip.id, time)
        onMessage("Follow-up set for " + fullTime(time))
    }

    SectionCard {
        Eyebrow("Organize")

        Label("Category")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Categories.all() + custom.filterNot { it in Categories.all() }) { c ->
                Chip(c, c == clip.category, Palette.Gold) { ClipStore.setCategory(clip.id, c) }
            }
            item { Chip("+ New", false, Palette.Gold) { newCat = "" } }
        }

        Label("Priority")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (0..3).forEach { p ->
                Box(Modifier.weight(1f)) {
                    val shape = RoundedCornerShape(12.dp)
                    val sel = clip.priority == p
                    val col = if (p == 0) Palette.Muted else priorityColor(p)
                    Box(
                        Modifier.fillMaxWidth().clip(shape)
                            .background(if (sel) col.copy(alpha = 0.18f) else Color.Transparent)
                            .border(1.dp, if (sel) col else Palette.Line, shape)
                            .clickable { ClipStore.setPriority(clip.id, p) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(priorityName(p), color = if (sel) Palette.Text else Palette.Muted, fontSize = 12.5.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }

        Label("Follow-up reminder")
        if (clip.remindAt > System.currentTimeMillis()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                Icon(Icons.Outlined.NotificationsActive, null, tint = Palette.Gold, modifier = Modifier.size(16.dp))
                Text("  " + fullTime(clip.remindAt), color = Palette.Text, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                Text("Clear", color = Palette.Danger, fontSize = 13.sp, modifier = Modifier.clickable {
                    Reminders.clear(ctx, clip.id); onMessage("Reminder removed")
                }.padding(6.dp))
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip("In 1 hour", false) { remind(System.currentTimeMillis() + 3_600_000L) } }
            item {
                Chip("Tonight 9 PM", false) {
                    val t = at(0, 21); remind(if (t > System.currentTimeMillis()) t else at(1, 21))
                }
            }
            item { Chip("Tomorrow 10 AM", false) { remind(at(1, 10)) } }
            item { Chip("Next week", false) { remind(at(7, 10)) } }
            item {
                Chip("Pick date", false) {
                    val c = Calendar.getInstance()
                    DatePickerDialog(ctx, { _, y, m, d ->
                        TimePickerDialog(ctx, { _, h, min ->
                            val t = Calendar.getInstance().apply { set(y, m, d, h, min, 0) }.timeInMillis
                            if (t > System.currentTimeMillis()) remind(t) else onMessage("Pick a future time")
                        }, 10, 0, false).show()
                    }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                }
            }
        }
    }

    newCat?.let { value ->
        AlertDialog(
            onDismissRequest = { newCat = null },
            containerColor = Palette.Surface,
            title = { Text("New category", color = Palette.Text) },
            text = {
                OutlinedTextField(
                    value = value, onValueChange = { newCat = it }, singleLine = true,
                    placeholder = { Text("e.g. Marketing, Islamic, Tech") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Palette.Gold, unfocusedBorderColor = Palette.Line,
                        focusedTextColor = Palette.Text, unfocusedTextColor = Palette.Text, cursorColor = Palette.Gold,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = value.trim().replaceFirstChar { it.uppercase() }
                    if (n.isNotEmpty()) {
                        Categories.add(n)
                        ClipStore.setCategory(clip.id, Categories.all().firstOrNull { it.equals(n, true) } ?: n)
                    }
                    newCat = null
                }) { Text("Add", color = Palette.Gold) }
            },
            dismissButton = { TextButton(onClick = { newCat = null }) { Text("Cancel", color = Palette.Muted) } },
        )
    }
}

@Composable
private fun ExtractRow(
    icon: ImageVector,
    value: String,
    actions: List<Pair<String, () -> Unit>>,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(12.dp))
            .background(Palette.Surface2).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Palette.Blue, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(value, color = Palette.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions.forEach { (label, act) ->
            Text(
                label, color = Palette.Gold, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = act).padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun ExtractCard(clip: Clip, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val ex = remember(clip.text, clip.link) { SmartText.extract(clip.text, clip.link) }
    if (ex.isEmpty) return
    fun go(i: Intent) = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        onMessage("No app found for this")
    }
    fun copy(v: String) { Clipboard.write(ctx, v); onMessage("Copied") }

    SectionCard {
        Eyebrow("Smart extract")
        Text("Found inside this text", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
        ex.emails.forEach { e ->
            ExtractRow(Icons.Outlined.Email, e, listOf(
                "Email" to { go(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$e"))) },
                "Copy" to { copy(e) },
            ))
        }
        ex.phones.forEach { p ->
            ExtractRow(Icons.Outlined.Call, p, listOf(
                "Call" to { go(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + p.filter { it.isDigit() || it == '+' }))) },
                "WhatsApp" to { go(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + SmartText.whatsappNumber(p)))) },
            ))
        }
        ex.links.forEach { l ->
            ExtractRow(Icons.Outlined.Link, com.tayyab.scraping.data.LinkTools.pretty(l), listOf(
                "Open" to { Actions.open(ctx, l) },
                "Copy" to { copy(l) },
            ))
        }
        ex.mentions.take(8).forEach { m ->
            ExtractRow(Icons.Outlined.AlternateEmail, m, listOf("Copy" to { copy(m) }))
        }
        if (ex.hashtags.isNotEmpty()) {
            ExtractRow(Icons.Outlined.Tag, ex.hashtags.joinToString(" "), listOf("Copy all" to { copy(ex.hashtags.joinToString(" ")) }))
        }
    }
}

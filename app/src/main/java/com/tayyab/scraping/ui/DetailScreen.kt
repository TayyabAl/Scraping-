package com.tayyab.scraping.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tayyab.scraping.data.Clip
import com.tayyab.scraping.data.ClipStore
import com.tayyab.scraping.data.Clipboard

@Composable
fun DetailScreen(
    clip: Clip,
    onBack: () -> Unit,
    onCopy: (Clip, Boolean) -> Unit,
    onDelete: (Clip) -> Unit,
    onMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    var editing by rememberSaveable(clip.id) { mutableStateOf(false) }
    var text by rememberSaveable(clip.id) { mutableStateOf(clip.text) }
    var link by rememberSaveable(clip.id) { mutableStateOf(clip.link) }
    var note by rememberSaveable(clip.id) { mutableStateOf(clip.note) }

    Column(Modifier.fillMaxSize().imePadding()) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Palette.Text) }
            Column(Modifier.weight(1f)) {
                Eyebrow(clip.source, if (clip.isLinkedIn) Palette.Blue else Palette.Gold)
                Text(relativeTime(clip.createdAt), color = Palette.Muted, fontSize = 12.sp)
            }
            IconButton(onClick = { ClipStore.togglePin(clip.id) }) {
                Icon(
                    if (clip.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, "Pin",
                    tint = if (clip.pinned) Palette.Gold else Palette.Muted,
                )
            }
            IconButton(onClick = {
                if (editing) {
                    ClipStore.update(clip.id, text, link, note)
                    onMessage("Changes saved")
                } else {
                    text = clip.text; link = clip.link; note = clip.note
                }
                editing = !editing
            }) {
                Icon(if (editing) Icons.Outlined.Check else Icons.Outlined.Edit, "Edit", tint = if (editing) Palette.Blue else Palette.Muted)
            }
            IconButton(onClick = { onDelete(clip) }) { Icon(Icons.Outlined.DeleteOutline, "Delete", tint = Palette.Muted) }
        }
        GoldLine(Modifier.padding(horizontal = 18.dp))

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (editing) {
                Field("Text", text, { text = it }, minLines = 6)
                Field("Share link", link, { link = it }, singleLine = true)
                Field("Note", note, { note = it }, minLines = 2)
            } else {
                Text("Long-press the text to select, then Copy", color = Palette.Muted, fontSize = 11.5.sp)
                SelectionContainer {
                    Text(
                        clip.title, color = Palette.Text, fontSize = 16.5.sp, lineHeight = 26.sp,
                    )
                }

                OrganizeCard(clip, onMessage)
                ExtractCard(clip, onMessage)

                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Link, null, tint = Palette.Blue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Eyebrow("Share link")
                    }
                    Spacer(Modifier.height(10.dp))
                    if (clip.link.isNotBlank()) {
                        Text(
                            clip.link, color = Palette.Blue, fontSize = 13.5.sp, lineHeight = 19.sp,
                            modifier = Modifier.clickable { Actions.open(ctx, clip.link) },
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ActionPill(Icons.Outlined.ContentCopy, "Copy link", Modifier.weight(1f)) {
                                Clipboard.write(ctx, clip.link); onMessage("Link copied")
                            }
                            ActionPill(Icons.Outlined.OpenInNew, "Open", Modifier.weight(1f)) { Actions.open(ctx, clip.link) }
                        }
                    } else {
                        Text(
                            "No link yet. Share the post to Scraping within 10 minutes of saving and the link attaches here, or add it with Edit.",
                            color = Palette.Muted, fontSize = 13.sp, lineHeight = 19.sp,
                        )
                    }
                }

                if (clip.note.isNotBlank()) {
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Outlined.Notes, null, tint = Palette.Gold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Eyebrow("Note")
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(clip.note, color = Palette.Text, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }

                val words = clip.text.split(Regex("\\s+")).count { it.isNotBlank() }
                Text(
                    "Saved ${fullTime(clip.createdAt)}   |   $words words   |   ${clip.text.length} characters",
                    color = Palette.Muted, fontSize = 11.5.sp,
                )
            }
        }

        // Bottom action bar
        Column(Modifier.background(Palette.Bg)) {
            GoldLine(Modifier.padding(horizontal = 18.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ActionPill(
                    Icons.Outlined.ContentCopy, if (clip.link.isNotBlank()) "Copy + link" else "Copy",
                    Modifier.weight(1.3f), primary = true,
                ) { onCopy(clip, true) }
                ActionPill(Icons.Outlined.TextFields, "Text", Modifier.weight(1f)) { onCopy(clip, false) }
                ActionPill(Icons.Outlined.Share, "Share", Modifier.weight(1f)) { Actions.share(ctx, clip.combined(true)) }
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    minLines: Int = 1,
    singleLine: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        minLines = minLines,
        singleLine = singleLine,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Palette.Blue,
            unfocusedBorderColor = Palette.Line,
            focusedTextColor = Palette.Text,
            unfocusedTextColor = Palette.Text,
            cursorColor = Palette.Blue,
            focusedLabelColor = Palette.Blue,
            unfocusedLabelColor = Palette.Muted,
            focusedContainerColor = Palette.Surface,
            unfocusedContainerColor = Palette.Surface,
        ),
    )
}

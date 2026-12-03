package com.tayyab.scraping.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.outlined.AdsClick
import androidx.compose.ui.platform.LocalContext
import com.tayyab.scraping.data.Clip
import com.tayyab.scraping.data.LinkTools
import com.tayyab.scraping.data.Categories
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.NotificationsActive
import java.util.Calendar

private val filters = listOf("All", "High priority", "Follow-ups", "Pinned", "LinkedIn", "With link")

@Composable
fun HomeScreen(
    clips: List<Clip>,
    cursorOn: Boolean,
    detected: String?,
    onSaveDetected: () -> Unit,
    onDismissDetected: () -> Unit,
    onOpen: (Long) -> Unit,
    onSettings: () -> Unit,
    onInsights: () -> Unit,
    onCopy: (Clip) -> Unit,
    onShare: (Clip) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    var category by rememberSaveable { mutableStateOf("") }
    val custom by Categories.custom.collectAsState()
    val now = System.currentTimeMillis()

    val startOfDay = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val shown = clips.filter { c ->
        val f = when (filter) {
            "LinkedIn" -> c.isLinkedIn
            "With link" -> c.link.isNotBlank()
            "Pinned" -> c.pinned
            "High priority" -> c.priority == 3
            "Follow-ups" -> c.remindAt > now
            else -> true
        }
        f && (category.isEmpty() || c.category == category) &&
            (query.isBlank() || c.text.contains(query, true) || c.link.contains(query, true) ||
                c.note.contains(query, true) || c.source.contains(query, true) || c.category.contains(query, true))
    }.let { list -> if (filter == "High priority" || filter == "Follow-ups") list.sortedWith(
        compareByDescending<Clip> { it.priority }.thenBy { if (it.remindAt > 0) it.remindAt else Long.MAX_VALUE }
    ) else list }
    val catCounts = clips.groupingBy { it.category }.eachCount()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Eyebrow("Scraping")
                    Spacer(Modifier.height(4.dp))
                    Text("Text Vault", color = Palette.Text, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp)
                    Text("LinkedIn captures with share links", color = Palette.Muted, fontSize = 13.sp)
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Palette.Surface).border(1.dp, Palette.Line, CircleShape)
                        .clickable(onClick = onInsights),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Insights, "Insights", tint = Palette.Gold, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Palette.Surface).border(1.dp, Palette.Line, CircleShape)
                        .clickable(onClick = onSettings),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Tune, "Settings", tint = Palette.Text, modifier = Modifier.size(20.dp)) }
            }
        }
        item { CursorCard(cursorOn) }
        item {
            StatsStrip(
                total = clips.size,
                links = clips.count { it.remindAt > now },
                today = clips.count { it.createdAt >= startOfDay },
            )
        }
        item { SearchBox(query) { query = it } }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { f -> FilterTab(f, f == filter) { filter = f } }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { CategoryTab("All categories", clips.size, category.isEmpty()) { category = "" } }
                items(Categories.all().filter { (catCounts[it] ?: 0) > 0 || it in custom }) { c ->
                    CategoryTab(c, catCounts[c] ?: 0, c == category) { category = if (category == c) "" else c }
                }
            }
        }
        if (detected != null) {
            item { DetectedBanner(detected, onSaveDetected, onDismissDetected) }
        }
        if (shown.isEmpty()) {
            item { if (clips.isEmpty()) EmptyGuide() else NoMatch() }
        }
        items(shown, key = { it.id }) { clip ->
            ClipCard(clip, onClick = { onOpen(clip.id) }, onCopy = { onCopy(clip) }, onShare = { onShare(clip) })
        }
    }
}

@Composable
private fun StatsStrip(total: Int, links: Int, today: Int) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Palette.Surface).border(1.dp, Palette.Line, shape)
    ) {
        Row(Modifier.fillMaxWidth().height(78.dp), verticalAlignment = Alignment.CenterVertically) {
            Stat("$total", "Captures", Modifier.weight(1f))
            VDivider()
            Stat("$links", "Follow-ups", Modifier.weight(1f))
            VDivider()
            Stat("$today", "Today", Modifier.weight(1f))
        }
        GoldLine()
    }
}

@Composable
private fun VDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 20.dp).background(Palette.GoldSoft))
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(label.uppercase(), color = Palette.Muted, fontSize = 9.5.sp, letterSpacing = 1.6.sp)
    }
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(50.dp).clip(shape).background(Palette.Surface).border(1.dp, Palette.Line, shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, tint = Palette.Muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Search text, links, notes", color = Palette.Muted, fontSize = 14.5.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Palette.Text, fontSize = 14.5.sp),
                cursorBrush = SolidColor(Palette.Blue),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Outlined.Close, "Clear", tint = Palette.Muted,
                modifier = Modifier.size(20.dp).clickable { onChange("") },
            )
        }
    }
}

@Composable
private fun FilterTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape)
            .background(if (selected) Palette.Blue.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (selected) Palette.Blue else Palette.Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            label, color = if (selected) Palette.Text else Palette.Muted, fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun DetectedBanner(text: String, onSave: () -> Unit, onDismiss: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Palette.GoldSoft.copy(alpha = 0.12f))
            .border(1.dp, Palette.Gold.copy(alpha = 0.6f), shape).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ContentPaste, null, tint = Palette.Gold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("New copied text found", color = Palette.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.Close, "Dismiss", tint = Palette.Muted, modifier = Modifier.size(18.dp).clickable(onClick = onDismiss))
        }
        Spacer(Modifier.height(8.dp))
        Text(text, color = Palette.Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
        Spacer(Modifier.height(12.dp))
        ActionPill(Icons.Outlined.ContentPaste, "Save to vault", primary = true, onClick = onSave)
    }
}

@Composable
fun ClipCard(clip: Clip, onClick: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val accent = when {
        clip.priority > 0 -> priorityColor(clip.priority)
        clip.pinned -> Palette.Gold
        clip.isLinkedIn -> Palette.Blue
        else -> Palette.Line
    }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(shape).background(Palette.Surface)
            .border(1.dp, Palette.Line, shape).clickable(onClick = onClick)
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(accent))
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    clip.source.uppercase(), color = if (clip.isLinkedIn) Palette.Blue else Palette.Gold,
                    fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold,
                )
                if (clip.category.isNotBlank()) {
                    Text("  ·  ", color = Palette.Muted, fontSize = 11.5.sp)
                    Text(clip.category, color = Palette.Text.copy(alpha = 0.8f), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
                Text("  ·  " + relativeTime(clip.createdAt), color = Palette.Muted, fontSize = 11.5.sp, maxLines = 1)
                Spacer(Modifier.weight(1f))
                if (clip.priority > 0) {
                    Text(
                        priorityName(clip.priority).uppercase(), color = priorityColor(clip.priority),
                        fontSize = 9.5.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }
                if (clip.pinned) Icon(Icons.Outlined.PushPin, "Pinned", tint = Palette.Gold, modifier = Modifier.size(15.dp).padding(end = 2.dp))
            }
            if (clip.remindAt > System.currentTimeMillis()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Icon(Icons.Outlined.NotificationsActive, null, tint = Palette.Gold, modifier = Modifier.size(14.dp))
                    Text("  Follow-up " + fullTime(clip.remindAt), color = Palette.Gold, fontSize = 11.5.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                clip.title, color = Palette.Text, fontSize = 14.5.sp, lineHeight = 21.sp,
                maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                if (clip.link.isNotBlank()) {
                    Icon(Icons.Outlined.Link, null, tint = Palette.Blue, modifier = Modifier.size(15.dp))
                    Text(
                        " " + LinkTools.pretty(clip.link), color = Palette.Blue, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                } else {
                    Text("No link", color = Palette.Muted.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.weight(1f))
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.ContentCopy, "Copy", tint = Palette.Muted, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onShare, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Share, "Share", tint = Palette.Muted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptyGuide() {
    SectionCard {
        Eyebrow("Start capturing")
        Spacer(Modifier.height(6.dp))
        Text("Your vault is empty", color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(14.dp))
        GuideSteps()
    }
}

@Composable
fun GuideSteps() {
    val steps = listOf(
        "Floating bubble" to "Tap Start bubble once, then open LinkedIn and tap the bubble. Drag the cursor or swipe over text, then Copy, Edit, Save or Share.",
        "Share the post" to "In LinkedIn tap Share (or Send) on any post and choose Scraping. The full post text opens here ready to select and copy, with its link.",
        "Copy anything" to "Copied text is saved when you open Scraping, or tap Save copied from the quick tile or notification.",
    )
    steps.forEachIndexed { i, (t, d) ->
        Row(Modifier.padding(vertical = 7.dp)) {
            Box(
                Modifier.size(26.dp).clip(CircleShape).border(1.dp, Palette.Gold, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text("${i + 1}", color = Palette.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(t, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(d, color = Palette.Muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun NoMatch() {
    Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
        Text("Nothing matches this view", color = Palette.Muted, fontSize = 14.sp)
    }
}

@Composable
private fun CursorCard(on: Boolean) {
    val ctx = LocalContext.current
    var bubbleOn by remember { mutableStateOf(com.tayyab.scraping.bubble.BubbleService.running) }
    LaunchedEffect(Unit) {
        while (true) {
            bubbleOn = com.tayyab.scraping.bubble.BubbleService.running
            kotlinx.coroutines.delay(800)
        }
    }
    val active = on || bubbleOn
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (active) Palette.Surface else Palette.Gold.copy(alpha = 0.07f))
            .border(1.dp, if (active) Palette.Blue.copy(alpha = 0.6f) else Palette.Gold.copy(alpha = 0.7f), shape)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(Palette.Blue.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.AdsClick, null, tint = if (active) Palette.Blue else Palette.Gold, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Eyebrow(if (active) "Floating bubble  |  On" else "Floating bubble  |  Off", if (active) Palette.Blue else Palette.Gold)
                Text(
                    if (active) "Tap the bubble on LinkedIn to select text" else "Select any text on LinkedIn",
                    color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (active) "Tap the bubble, drag the cursor or swipe over text, then Copy, Edit, Save or Share."
            else "Tap Start bubble. Turn ON Scraping in Display over other apps, press back, then tap Start now.",
            color = Palette.Muted, fontSize = 12.5.sp, lineHeight = 18.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (bubbleOn) {
                ActionPill(Icons.Outlined.Close, "Stop bubble", Modifier.weight(1f)) {
                    ctx.startService(
                        Intent(ctx, com.tayyab.scraping.bubble.BubbleService::class.java)
                            .setAction(com.tayyab.scraping.bubble.BubbleService.ACTION_STOP)
                    )
                }
            } else if (!on) {
                ActionPill(Icons.Outlined.AdsClick, "Start bubble", Modifier.weight(1f), primary = true) {
                    ctx.startActivity(
                        Intent(ctx, com.tayyab.scraping.bubble.BubbleStartActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            ActionPill(Icons.Outlined.Link, "Open LinkedIn", Modifier.weight(1f), primary = active) {
                val i = ctx.packageManager.getLaunchIntentForPackage("com.linkedin.android")
                if (i != null) ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                else Actions.open(ctx, "https://www.linkedin.com/feed/")
            }
        }
    }
}

@Composable
private fun CategoryTab(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.clip(shape)
            .background(if (selected) Palette.Gold.copy(alpha = 0.16f) else Palette.Surface)
            .border(1.dp, if (selected) Palette.Gold else Palette.Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (selected) Palette.Text else Palette.Muted, fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        Text("  $count", color = Palette.Gold, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

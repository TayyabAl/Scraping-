package com.tayyab.scraping.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tayyab.scraping.data.Clip
import com.tayyab.scraping.data.SmartText
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun InsightsScreen(
    clips: List<Clip>,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val now = System.currentTimeMillis()
    val dayMs = 86_400_000L
    val today0 = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val week = clips.count { it.createdAt >= today0 - 6 * dayMs }
    val followUps = clips.filter { it.remindAt > now }.sortedBy { it.remindAt }
    val high = clips.count { it.priority == 3 }
    val byCat = clips.groupingBy { it.category.ifBlank { "Other" } }.eachCount().toList().sortedByDescending { it.second }
    val days = (6 downTo 0).map { back ->
        val start = today0 - back * dayMs
        start to clips.count { it.createdAt in start until start + dayMs }
    }
    val tags = clips.flatMap { SmartText.extract(it.text).hashtags.map { t -> t.lowercase() } }
        .groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.take(8)
    val linkedIn = clips.count { it.isLinkedIn }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Palette.Text) }
            Column {
                Eyebrow("Scraping")
                Text("Insights", color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        GoldLine(Modifier.padding(horizontal = 18.dp))

        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Kpi("${clips.size}", "Total", Modifier.weight(1f))
                Kpi("$week", "Last 7 days", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Kpi("${followUps.size}", "Follow-ups", Modifier.weight(1f))
                Kpi("$high", "High priority", Modifier.weight(1f))
            }

            SectionCard {
                Eyebrow("Last 7 days")
                Spacer(Modifier.height(14.dp))
                val max = (days.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    days.forEach { (start, n) ->
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Text(if (n > 0) "$n" else "", color = Palette.Muted, fontSize = 10.sp)
                            Box(
                                Modifier.fillMaxWidth().height((80f * n / max).dp.coerceAtLeast(3.dp))
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(if (start == today0) Palette.Gold else Palette.Blue)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(SimpleDateFormat("EEE", Locale.ENGLISH).format(Date(start)).take(2), color = Palette.Muted, fontSize = 10.sp)
                        }
                    }
                }
            }

            if (byCat.isNotEmpty()) {
                SectionCard {
                    Eyebrow("By category")
                    Spacer(Modifier.height(8.dp))
                    val max = byCat.first().second.coerceAtLeast(1)
                    byCat.forEach { (cat, n) ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Row {
                                Text(cat, color = Palette.Text, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                                Text("$n  |  ${n * 100 / clips.size.coerceAtLeast(1)}%", color = Palette.Muted, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(5.dp))
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Palette.Surface2)) {
                                Box(Modifier.fillMaxWidth(n.toFloat() / max).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Palette.Gold))
                            }
                        }
                    }
                }
            }

            SectionCard {
                Eyebrow("Sources")
                Spacer(Modifier.height(8.dp))
                Row {
                    Text("LinkedIn", color = Palette.Text, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                    Text("$linkedIn", color = Palette.Blue, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
                Row {
                    Text("Other apps", color = Palette.Text, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                    Text("${clips.size - linkedIn}", color = Palette.Muted, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (followUps.isNotEmpty()) {
                SectionCard {
                    Eyebrow("Upcoming follow-ups")
                    Spacer(Modifier.height(6.dp))
                    followUps.take(6).forEach { c ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpen(c.id) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.NotificationsActive, null, tint = Palette.Gold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.title, color = Palette.Text, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(fullTime(c.remindAt) + "  |  " + c.category, color = Palette.Muted, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }

            if (tags.isNotEmpty()) {
                SectionCard {
                    Eyebrow("Top hashtags")
                    Spacer(Modifier.height(8.dp))
                    tags.forEach { (t, n) ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text(t, color = Palette.Blue, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                            Text("$n", color = Palette.Muted, fontSize = 13.sp)
                        }
                    }
                }
            }

            ActionPill(Icons.Outlined.TableChart, "Export to Excel (CSV)", Modifier.fillMaxWidth(), primary = true) {
                if (clips.isEmpty()) onMessage("Vault is empty") else Export.csv(ctx, clips)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Kpi(value: String, label: String, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape).background(Palette.Surface).border(1.dp, Palette.Line, shape).padding(16.dp)
    ) {
        Text(value, color = Palette.Text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text(label.uppercase(), color = Palette.Gold, fontSize = 10.sp, letterSpacing = 1.6.sp)
    }
}

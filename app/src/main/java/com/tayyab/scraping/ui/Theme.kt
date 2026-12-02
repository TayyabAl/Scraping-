package com.tayyab.scraping.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tayyab.scraping.data.Clip
import com.tayyab.scraping.data.Clipboard
import com.tayyab.scraping.data.Prefs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Palette {
    val Bg = Color(0xFF0A0E16)
    val Surface = Color(0xFF111725)
    val Surface2 = Color(0xFF172033)
    val Line = Color(0xFF222C40)
    val Blue = Color(0xFF4A90FF)
    val BlueDeep = Color(0xFF0A66C2)
    val Gold = Color(0xFFD4AF6A)
    val GoldSoft = Color(0x33D4AF6A)
    val Text = Color(0xFFEEF2F8)
    val Muted = Color(0xFF8C97AB)
    val Danger = Color(0xFFE5676B)
}

@Composable
fun ScrapingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Blue,
            onPrimary = Color.White,
            secondary = Palette.Gold,
            background = Palette.Bg,
            onBackground = Palette.Text,
            surface = Palette.Surface,
            onSurface = Palette.Text,
            surfaceVariant = Palette.Surface2,
            onSurfaceVariant = Palette.Muted,
            outline = Palette.Line,
            error = Palette.Danger,
        ),
        content = content,
    )
}

/** Thin gold rule that fades at both ends. */
@Composable
fun GoldLine(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, Palette.Gold, Palette.Gold, Color.Transparent)))
    )
}

@Composable
fun Eyebrow(text: String, color: Color = Palette.Gold) {
    Text(text.uppercase(), color = color, fontSize = 10.5.sp, letterSpacing = 2.4.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun ActionPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    tint: Color = if (primary) Color.White else Palette.Text,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .clip(shape)
            .then(
                if (primary) Modifier.background(Brush.horizontalGradient(listOf(Palette.BlueDeep, Palette.Blue)))
                else Modifier.background(Palette.Surface2).border(1.dp, Palette.Line, shape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
        Text("  $label", color = tint, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Palette.Surface)
            .border(1.dp, Palette.Line, shape)
            .padding(18.dp)
    ) { content() }
}

fun relativeTime(ts: Long): String {
    val d = System.currentTimeMillis() - ts
    val m = d / 60000
    return when {
        m < 1 -> "Just now"
        m < 60 -> "${m}m ago"
        m < 60 * 24 -> "${m / 60}h ago"
        m < 60 * 24 * 7 -> "${m / (60 * 24)}d ago"
        else -> SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(ts))
    }
}

fun fullTime(ts: Long): String = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date(ts))

object Actions {
    fun copy(ctx: Context, clip: Clip, withLink: Boolean = Prefs.copyWithLink) {
        Clipboard.write(ctx, clip.combined(withLink))
    }

    fun share(ctx: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun open(ctx: Context, url: String) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }
}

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
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

data class ThemeColors(
    val key: String,
    val name: String,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val line: Color,
    val accent: Color,
    val accentDeep: Color,
    val gold: Color,
    val text: Color,
    val muted: Color,
    val danger: Color,
    val isLight: Boolean,
)

val AppThemes = listOf(
    ThemeColors(
        "graphite", "Graphite Gold", Color(0xFF0A0E16), Color(0xFF111725), Color(0xFF172033), Color(0xFF222C40),
        Color(0xFF4A90FF), Color(0xFF0A66C2), Color(0xFFD4AF6A), Color(0xFFEEF2F8), Color(0xFF8C97AB), Color(0xFFE5676B), false,
    ),
    ThemeColors(
        "pearl", "Pearl White", Color(0xFFF5F7FB), Color(0xFFFFFFFF), Color(0xFFEDF1F7), Color(0xFFDCE3EE),
        Color(0xFF0A66C2), Color(0xFF084C93), Color(0xFFB58E45), Color(0xFF0F1B2D), Color(0xFF5F6B7E), Color(0xFFC8393E), true,
    ),
    ThemeColors(
        "midnight", "Midnight Blue", Color(0xFF050D1B), Color(0xFF0B182D), Color(0xFF11223D), Color(0xFF1B3053),
        Color(0xFF3D8BFF), Color(0xFF0A66C2), Color(0xFFD4AF6A), Color(0xFFEAF1FB), Color(0xFF8A9BB8), Color(0xFFE5676B), false,
    ),
    ThemeColors(
        "emerald", "Emerald", Color(0xFF06120E), Color(0xFF0C1E18), Color(0xFF122A22), Color(0xFF1D3A30),
        Color(0xFF34C38F), Color(0xFF0F8A5F), Color(0xFFD9B56C), Color(0xFFECF5F1), Color(0xFF8BA89C), Color(0xFFE5676B), false,
    ),
)

object ThemeStore {
    private var sp: android.content.SharedPreferences? = null
    var current by mutableStateOf(AppThemes[0])
        private set

    fun init(context: android.content.Context) {
        if (sp != null) return
        sp = context.applicationContext.getSharedPreferences("scraping", android.content.Context.MODE_PRIVATE)
        val key = sp?.getString("theme", "graphite")
        current = AppThemes.firstOrNull { it.key == key } ?: AppThemes[0]
    }

    fun set(t: ThemeColors) {
        current = t
        sp?.edit()?.putString("theme", t.key)?.apply()
    }
}

/** Colors of the active theme (names kept from the first design). */
object Palette {
    val Bg get() = ThemeStore.current.bg
    val Surface get() = ThemeStore.current.surface
    val Surface2 get() = ThemeStore.current.surface2
    val Line get() = ThemeStore.current.line
    val Blue get() = ThemeStore.current.accent
    val BlueDeep get() = ThemeStore.current.accentDeep
    val Gold get() = ThemeStore.current.gold
    val GoldSoft get() = ThemeStore.current.gold.copy(alpha = 0.2f)
    val Text get() = ThemeStore.current.text
    val Muted get() = ThemeStore.current.muted
    val Danger get() = ThemeStore.current.danger
    val IsLight get() = ThemeStore.current.isLight
}

fun priorityColor(p: Int): Color = when (p) {
    3 -> Palette.Danger
    2 -> Palette.Gold
    1 -> Palette.Blue
    else -> Palette.Line
}

fun priorityName(p: Int): String = when (p) {
    3 -> "High"
    2 -> "Medium"
    1 -> "Low"
    else -> "None"
}

@Composable
fun ScrapingTheme(content: @Composable () -> Unit) {
    val t = ThemeStore.current
    val scheme = if (t.isLight) lightColorScheme(
        primary = t.accent, onPrimary = Color.White, secondary = t.gold,
        background = t.bg, onBackground = t.text, surface = t.surface, onSurface = t.text,
        surfaceVariant = t.surface2, onSurfaceVariant = t.muted, outline = t.line, error = t.danger,
    ) else darkColorScheme(
        primary = t.accent, onPrimary = Color.White, secondary = t.gold,
        background = t.bg, onBackground = t.text, surface = t.surface, onSurface = t.text,
        surfaceVariant = t.surface2, onSurfaceVariant = t.muted, outline = t.line, error = t.danger,
    )
    MaterialTheme(colorScheme = scheme, content = content)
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

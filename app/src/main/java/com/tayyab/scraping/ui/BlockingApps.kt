package com.tayyab.scraping.ui

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class OverlayApp(val pkg: String, val name: String, val system: Boolean)

/** Apps that are allowed to draw over other apps; one of them blocks the Allow button. */
fun findOverlayApps(ctx: Context): List<OverlayApp> {
    val pm = ctx.packageManager
    val ops = ctx.getSystemService(AppOpsManager::class.java)
    @Suppress("DEPRECATION")
    val pkgs = try {
        pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
    } catch (_: Exception) {
        emptyList()
    }
    return pkgs.mapNotNull { p ->
        val ai = p.applicationInfo ?: return@mapNotNull null
        if (p.packageName == ctx.packageName) return@mapNotNull null
        val wants = p.requestedPermissions?.contains("android.permission.SYSTEM_ALERT_WINDOW") == true
        if (!wants) return@mapNotNull null
        @Suppress("DEPRECATION")
        val mode = try {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, ai.uid, p.packageName)
        } catch (_: Exception) {
            AppOpsManager.MODE_DEFAULT
        }
        val allowed = mode == AppOpsManager.MODE_ALLOWED ||
            (mode == AppOpsManager.MODE_DEFAULT &&
                pm.checkPermission("android.permission.SYSTEM_ALERT_WINDOW", p.packageName) == PackageManager.PERMISSION_GRANTED)
        if (!allowed) return@mapNotNull null
        val system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        OverlayApp(p.packageName, pm.getApplicationLabel(ai).toString(), system)
    }.sortedWith(compareBy<OverlayApp> { it.system }.thenBy { it.name.lowercase() })
}

@Composable
fun BlockingAppsDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<OverlayApp>?>(null) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { findOverlayApps(ctx) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Surface,
        title = { Text("Apps that can block Allow", color = Palette.Text, fontSize = 18.sp) },
        text = {
            Column {
                Text(
                    "Tap an app, then Force stop it (or turn off Display pop-up windows). Start with the top ones, then go back and press Allow.",
                    color = Palette.Muted, fontSize = 12.5.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.padding(top = 10.dp))
                val list = apps
                when {
                    list == null -> Text("Scanning...", color = Palette.Muted)
                    list.isEmpty() -> Text("No app found. Restart the phone and try Allow first thing.", color = Palette.Muted)
                    else -> LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(list, key = { it.pkg }) { a ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp))
                                    .background(Palette.Surface2)
                                    .clickable {
                                        ctx.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(a.name, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text(a.pkg, color = Palette.Muted, fontSize = 11.sp, maxLines = 1)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(if (a.system) "SYSTEM" else "APP", color = if (a.system) Palette.Muted else Palette.Gold, fontSize = 10.sp, letterSpacing = 1.4.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = Palette.Blue) } },
    )
}

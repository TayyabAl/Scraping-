package com.tayyab.scraping.capture

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tayyab.scraping.MainActivity
import com.tayyab.scraping.R

fun clipboardCaptureIntent(context: Context): Intent =
    Intent(context, CaptureActivity::class.java)
        .setAction(CaptureActivity.ACTION_CLIPBOARD)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)

/** Quick Settings tile: pull down the status bar, tap "Save copied". */
class QuickCaptureTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = getString(R.string.tile_label)
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    override fun onClick() {
        val intent = clipboardCaptureIntent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = PendingIntent.getActivity(
                this, 7, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pi)
        } else {
            startActivityAndCollapse(intent)
        }
    }
}

/** Silent pinned notification with a one-tap "Save copied text" button. */
object QuickNotification {
    private const val CHANNEL = "quick_capture"
    private const val ID = 4401

    fun show(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Quick capture", NotificationManager.IMPORTANCE_LOW).apply {
                description = "One-tap button to save copied text"
                setShowBadge(false)
            }
        )
        val save = PendingIntent.getActivity(
            context, 11, clipboardCaptureIntent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(
            context, 12, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_capture)
            .setContentTitle("Scraping is ready")
            .setContentText("Copy text in LinkedIn, then tap Save copied")
            .setContentIntent(open)
            .addAction(0, "Save copied", save)
            .addAction(0, "Open vault", open)
            .setOngoing(true)
            .setSilent(true)
            .setColor(0xFF4A90FF.toInt())
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID, n)
        } catch (_: SecurityException) {
        }
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }
}

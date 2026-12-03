package com.tayyab.scraping.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tayyab.scraping.MainActivity
import com.tayyab.scraping.R

/** Follow-up reminders for captures. */
object Reminders {
    private const val CHANNEL = "followups"
    const val ACTION = "com.tayyab.scraping.REMIND"
    const val EXTRA_ID = "clip_id"

    private fun pending(ctx: Context, id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, (id % Int.MAX_VALUE).toInt(),
            Intent(ctx, ReminderReceiver::class.java).setAction(ACTION).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun set(ctx: Context, id: Long, at: Long) {
        ClipStore.setReminder(id, at)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx, id)
        am.cancel(pi)
        if (at <= System.currentTimeMillis()) return
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun clear(ctx: Context, id: Long) {
        ClipStore.setReminder(id, 0)
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pending(ctx, id))
    }

    fun rescheduleAll(ctx: Context) {
        val now = System.currentTimeMillis()
        ClipStore.clips.value.filter { it.remindAt > now }.forEach { set(ctx, it.id, it.remindAt) }
    }

    fun notify(ctx: Context, clip: Clip) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Follow-up reminders", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            ctx, (clip.id % Int.MAX_VALUE).toInt(),
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_ID, clip.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_capture)
            .setContentTitle("Follow up: ${clip.category.ifBlank { "Capture" }}")
            .setContentText(clip.title.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(clip.title.take(400)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setColor(0xFFD4AF6A.toInt())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify((clip.id % Int.MAX_VALUE).toInt(), n)
        } catch (_: SecurityException) {
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Prefs.init(context)
        ClipStore.init(context)
        when (intent.action) {
            Reminders.ACTION -> {
                val id = intent.getLongExtra(Reminders.EXTRA_ID, 0L)
                val clip = ClipStore.get(id) ?: return
                Reminders.notify(context, clip)
                ClipStore.setReminder(id, 0)
            }
            Intent.ACTION_BOOT_COMPLETED, "android.intent.action.QUICKBOOT_POWERON" -> Reminders.rescheduleAll(context)
        }
    }
}

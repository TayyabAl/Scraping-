package com.tayyab.scraping.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.tayyab.scraping.data.Clip
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** CSV export that opens straight in Excel / Google Sheets. */
object Export {
    private fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""

    fun csv(ctx: Context, clips: List<Clip>) {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ENGLISH)
        val sb = StringBuilder("﻿")
        sb.append("Saved,Category,Priority,Source,Text,Link,Note,Follow-up,Pinned\n")
        clips.forEach { c ->
            sb.append(listOf(
                df.format(Date(c.createdAt)), c.category, priorityName(c.priority), c.source, c.text, c.link, c.note,
                if (c.remindAt > 0) df.format(Date(c.remindAt)) else "", if (c.pinned) "Yes" else "",
            ).joinToString(",") { q(it) }).append('\n')
        }
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, "Scraping_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.ENGLISH).format(Date()) + ".csv")
        f.writeText(sb.toString())
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/csv")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Scraping export")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Export to Excel").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

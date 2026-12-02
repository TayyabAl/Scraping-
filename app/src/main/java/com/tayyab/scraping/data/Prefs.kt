package com.tayyab.scraping.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        if (!::sp.isInitialized) sp = context.applicationContext.getSharedPreferences("scraping", Context.MODE_PRIVATE)
    }

    var autoSaveOnOpen: Boolean
        get() = sp.getBoolean("auto_save", true)
        set(v) = sp.edit().putBoolean("auto_save", v).apply()

    var copyWithLink: Boolean
        get() = sp.getBoolean("copy_with_link", true)
        set(v) = sp.edit().putBoolean("copy_with_link", v).apply()

    var quickNotification: Boolean
        get() = sp.getBoolean("quick_notification", false)
        set(v) = sp.edit().putBoolean("quick_notification", v).apply()

    var bubbleLinkedInOnly: Boolean
        get() = sp.getBoolean("bubble_linkedin_only", false)
        set(v) = sp.edit().putBoolean("bubble_linkedin_only", v).apply()

    var bubbleHidden: Boolean
        get() = sp.getBoolean("bubble_hidden", false)
        set(v) = sp.edit().putBoolean("bubble_hidden", v).apply()

    var bubbleX: Int
        get() = sp.getInt("bubble_x", -1)
        set(v) = sp.edit().putInt("bubble_x", v).apply()

    var bubbleY: Int
        get() = sp.getInt("bubble_y", -1)
        set(v) = sp.edit().putInt("bubble_y", v).apply()

    var lastSeenClipboard: Int
        get() = sp.getInt("last_seen", 0)
        set(v) = sp.edit().putInt("last_seen", v).apply()
}

object Clipboard {
    fun read(context: Context): String? = try {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val clip = cm?.primaryClip
        if (clip == null || clip.itemCount == 0) null
        else clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }

    fun write(context: Context, text: String) {
        try {
            val cm = context.getSystemService(ClipboardManager::class.java) ?: return
            cm.setPrimaryClip(ClipData.newPlainText("Scraping", text))
            Prefs.lastSeenClipboard = text.trim().hashCode()
        } catch (_: Exception) {
        }
    }
}

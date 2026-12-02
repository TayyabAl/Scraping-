package com.tayyab.scraping

import android.app.Application
import com.tayyab.scraping.capture.QuickNotification
import com.tayyab.scraping.data.ClipStore
import com.tayyab.scraping.data.Prefs

class ScrapingApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        ClipStore.init(this)
        if (Prefs.quickNotification) QuickNotification.show(this)
    }
}

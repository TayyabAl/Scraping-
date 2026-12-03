package com.tayyab.scraping.bubble

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/** Invisible helper: checks "Display over other apps", asks to read the screen, then starts the bubble. */
class BubbleStartActivity : ComponentActivity() {

    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK && r.data != null) {
            val svc = Intent(this, BubbleService::class.java)
                .putExtra(BubbleService.EXTRA_CODE, r.resultCode)
                .putExtra(BubbleService.EXTRA_DATA, r.data)
            ContextCompat.startForegroundService(this, svc)
            Toast.makeText(this, "Bubble is on. Open LinkedIn and tap it.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Tap Start now to turn on the bubble", Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    private var askedOverlay = false
    private var wentAway = false
    private var asked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Settings.canDrawOverlays(this)) {
            askedOverlay = true
            Toast.makeText(this, "Turn ON Scraping here, then press back", Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        } else {
            askCapture()
        }
    }

    override fun onStop() {
        super.onStop()
        wentAway = true
    }

    override fun onResume() {
        super.onResume()
        if (askedOverlay && wentAway) {
            askedOverlay = false
            window.decorView.postDelayed({
                if (Settings.canDrawOverlays(this)) askCapture()
                else {
                    Toast.makeText(this, "Display over other apps is still off", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }, 300)
        }
    }

    private fun askCapture() {
        if (asked) return
        asked = true
        val mpm = getSystemService(MediaProjectionManager::class.java)
        capture.launch(mpm.createScreenCaptureIntent())
    }
}

package com.tayyab.scraping.ocr

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tayyab.scraping.cursor.SelectionOverlay
import com.tayyab.scraping.cursor.TextBlock
import com.tayyab.scraping.data.CaptureResult
import com.tayyab.scraping.data.ClipStore
import com.tayyab.scraping.data.Clipboard
import com.tayyab.scraping.data.Prefs
import kotlin.concurrent.thread

/**
 * Screenshot to text, no special permission needed.
 * Take a screenshot in LinkedIn, Share it to Scraping (or pick it here),
 * the text is read on the phone and every line becomes selectable with the cursor.
 */
class ScreenshotTextActivity : ComponentActivity() {

    companion object {
        const val EXTRA_PICK = "pick"
    }

    private lateinit var root: FrameLayout
    private var started = false

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) load(uri) else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        ClipStore.init(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT

        root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0A0E16")) }
        setContentView(root)

        if (savedInstanceState != null && started) return
        started = true
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> intent?.data
        }
        if (uri != null) load(uri)
        else {
            status("Choose a LinkedIn screenshot", progress = false)
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    private fun status(msg: String, progress: Boolean = true) {
        root.removeAllViews()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            if (progress) addView(ProgressBar(this@ScreenshotTextActivity).apply {
                indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#D4AF6A"))
            })
            addView(TextView(this@ScreenshotTextActivity).apply {
                text = msg
                setTextColor(Color.parseColor("#EEF2F8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setPadding(40, 30, 40, 0)
            })
        }
        root.addView(col, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
    }

    private fun load(uri: Uri) {
        status("Reading text from screenshot")
        thread {
            val bmp = try {
                decode(uri)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (bmp == null) {
                    Toast.makeText(this, "Could not open this image", Toast.LENGTH_SHORT).show()
                    finish()
                } else recognize(bmp)
            }
        }
    }

    private fun decode(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > 2200 || bounds.outHeight / sample > 4000) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun recognize(bmp: Bitmap) {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            .process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { result ->
                val blocks = mutableListOf<TextBlock>()
                result.textBlocks.forEachIndexed { gi, block ->
                    block.lines.forEach { line ->
                        val box = line.boundingBox
                        if (box != null && line.text.isNotBlank()) blocks += TextBlock(line.text, box, gi)
                    }
                }
                if (blocks.isEmpty()) {
                    status("No text found in this screenshot", progress = false)
                    root.postDelayed({ finish() }, 1800)
                } else showSelector(bmp, blocks)
            }
            .addOnFailureListener {
                status("Could not read text: ${it.message}", progress = false)
            }
    }

    private fun showSelector(bmp: Bitmap, blocks: List<TextBlock>) {
        root.removeAllViews()
        val overlay = SelectionOverlay(
            context = this,
            blocks = blocks,
            onCopy = { t ->
                Clipboard.write(this, t)
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
                finish()
            },
            onSave = { t ->
                val (r, clip) = ClipStore.capture(t, "LinkedIn")
                Clipboard.write(this, clip?.combined(true) ?: t)
                Toast.makeText(
                    this,
                    if (r == CaptureResult.ALREADY_SAVED) "Already in vault, copied" else "Saved to Scraping and copied",
                    Toast.LENGTH_SHORT,
                ).show()
                finish()
            },
            onShare = { t ->
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t)
                startActivity(Intent.createChooser(send, "Share"))
                finish()
            },
            onClose = { finish() },
            image = bmp,
            eyebrow = "SCREENSHOT  TO  TEXT",
        )
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        overlay.requestFocus()
    }
}

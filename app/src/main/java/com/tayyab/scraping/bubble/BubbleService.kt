package com.tayyab.scraping.bubble

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tayyab.scraping.MainActivity
import com.tayyab.scraping.R
import com.tayyab.scraping.cursor.CursorBubble
import com.tayyab.scraping.cursor.SelectionOverlay
import com.tayyab.scraping.cursor.TextBlock
import com.tayyab.scraping.data.CaptureResult
import com.tayyab.scraping.data.ClipStore
import com.tayyab.scraping.data.Clipboard
import com.tayyab.scraping.data.Prefs

/**
 * Floating bubble that works without Accessibility.
 * Tap: the current screen is read on the phone (nothing is saved to the gallery),
 * every line of text becomes selectable with the cursor.
 */
class BubbleService : Service() {

    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        const val ACTION_STOP = "com.tayyab.scraping.STOP_BUBBLE"
        private const val CHANNEL = "bubble"
        private const val NOTIF_ID = 5501

        @Volatile
        var running = false
            private set
    }

    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private var worker: HandlerThread? = null
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private val lock = Any()
    private var latest: Image? = null
    private var bubble: CursorBubble? = null
    private var overlay: SelectionOverlay? = null
    private var busy = false
    private var screenW = 0
    private var screenH = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        ClipStore.init(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        goForeground()
        running = true
        if (projection == null) {
            val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
            val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_DATA, Intent::class.java) }
            if (data == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            val mpm = getSystemService(MediaProjectionManager::class.java)
            projection = try {
                mpm.getMediaProjection(code, data)
            } catch (_: Exception) {
                null
            }
            if (projection == null) {
                Toast.makeText(this, "Could not start screen reading", Toast.LENGTH_SHORT).show()
                stopSelf()
                return START_NOT_STICKY
            }
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    main.post { stopSelf() }
                }
            }, main)
            startMirror()
        }
        showBubble()
        return START_NOT_STICKY
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Bubble", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) }
        )
        val stop = PendingIntent.getService(
            this, 21, Intent(this, BubbleService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(
            this, 22, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_capture)
            .setContentTitle("Scraping bubble is on")
            .setContentText("Tap the bubble on LinkedIn to select text")
            .setContentIntent(open)
            .addAction(0, "Stop bubble", stop)
            .setOngoing(true)
            .setSilent(true)
            .setColor(0xFF4A90FF.toInt())
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    @Suppress("DEPRECATION")
    private fun startMirror() {
        val dm = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(dm)
        screenW = dm.widthPixels
        screenH = dm.heightPixels
        val t = HandlerThread("scraping-screen").also { it.start() }
        worker = t
        val h = Handler(t.looper)
        val r = ImageReader.newInstance(screenW, screenH, PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({ rd ->
            try {
                val img = rd.acquireLatestImage() ?: return@setOnImageAvailableListener
                synchronized(lock) {
                    latest?.close()
                    latest = img
                }
            } catch (_: Exception) {
            }
        }, h)
        reader = r
        display = projection?.createVirtualDisplay(
            "scraping", screenW, screenH, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, h
        )
    }

    private fun overlayType() = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private fun showBubble() {
        if (bubble != null) return
        val b = CursorBubble(
            this,
            onTap = { onBubbleTap() },
            onLongPress = {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            onMoved = { x, y -> Prefs.bubbleX = x; Prefs.bubbleY = y },
        )
        val size = b.sizePx
        val dm = resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            size, size, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (Prefs.bubbleX >= 0) Prefs.bubbleX else dm.widthPixels - size - (8 * dm.density).toInt()
            y = if (Prefs.bubbleY >= 0) Prefs.bubbleY else (dm.heightPixels * 0.42f).toInt()
        }
        b.params = lp
        b.windowManager = wm
        try {
            wm.addView(b, lp)
            bubble = b
        } catch (e: Exception) {
            Toast.makeText(this, "Allow Display over other apps for Scraping", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun onBubbleTap() {
        if (busy || overlay != null) return
        busy = true
        bubble?.visibility = View.GONE
        // wait for a fresh frame without the bubble
        main.postDelayed({ readScreen() }, 350)
    }

    private fun grab(): Bitmap? = synchronized(lock) {
        val img = latest ?: return@synchronized null
        try {
            val plane = img.planes[0]
            val ps = plane.pixelStride
            val rs = plane.rowStride
            val w = img.width
            val h = img.height
            val padded = Bitmap.createBitmap(rs / ps, h, Bitmap.Config.ARGB_8888)
            plane.buffer.rewind()
            padded.copyPixelsFromBuffer(plane.buffer)
            if (padded.width == w) padded else Bitmap.createBitmap(padded, 0, 0, w, h).also { padded.recycle() }
        } catch (_: Exception) {
            null
        }
    }

    private fun readScreen() {
        val bmp = grab()
        if (bmp == null) {
            done("Screen not ready, tap again")
            return
        }
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            .process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { result ->
                // bitmap pixels == real screen pixels == overlay coordinates
                val blocks = mutableListOf<TextBlock>()
                result.textBlocks.forEachIndexed { gi, block ->
                    block.lines.forEach { line ->
                        val r = line.boundingBox
                        if (r != null && line.text.isNotBlank()) {
                            blocks += TextBlock(line.text, r, gi)
                        }
                    }
                }
                bmp.recycle()
                if (blocks.isEmpty()) done("No text found on this screen") else openSelector(blocks)
            }
            .addOnFailureListener {
                bmp.recycle()
                done("Text engine is downloading. Keep internet on and try again in a minute.")
            }
    }

    private fun done(msg: String?) {
        busy = false
        bubble?.visibility = View.VISIBLE
        msg?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
    }

    private fun openSelector(blocks: List<TextBlock>) {
        val ov = SelectionOverlay(
            context = this,
            blocks = blocks,
            onCopy = { t ->
                closeSelector(); Clipboard.write(this, t)
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
            },
            onSave = { t ->
                closeSelector()
                val (r, clip) = ClipStore.capture(t, "LinkedIn")
                Clipboard.write(this, clip?.combined(true) ?: t)
                Toast.makeText(
                    this,
                    if (r == CaptureResult.ALREADY_SAVED) "Already in vault, copied" else "Saved to Scraping and copied",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onShare = { t ->
                closeSelector()
                main.postDelayed({
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t)
                    runCatching {
                        startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }, 120)
            },
            onClose = { closeSelector() },
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }
        try {
            wm.addView(ov, lp)
            overlay = ov
        } catch (_: Exception) {
            done("Could not open the selector")
        }
    }

    private fun closeSelector() {
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
        done(null)
    }

    override fun onDestroy() {
        running = false
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null
        runCatching { display?.release() }
        runCatching { reader?.close() }
        synchronized(lock) { latest?.close(); latest = null }
        runCatching { projection?.stop() }
        projection = null
        worker?.quitSafely()
        super.onDestroy()
    }
}

package com.tayyab.scraping.cursor

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.tayyab.scraping.MainActivity
import com.tayyab.scraping.data.CaptureResult
import com.tayyab.scraping.data.ClipStore
import com.tayyab.scraping.data.Clipboard
import com.tayyab.scraping.data.Prefs

/** One piece of on-screen text with its position. */
data class TextBlock(val text: String, val bounds: Rect, val group: Int = -1)

/**
 * Screen Cursor: floating bubble over any app. Tap it and every piece of text on the
 * current screen becomes selectable with a cursor (works even where LinkedIn blocks
 * normal text selection).
 */
class ScreenCursorService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: ScreenCursorService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val list = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = ComponentName(context, ScreenCursorService::class.java)
            return list.split(':').any {
                ComponentName.unflattenFromString(it)?.let { c -> c == me } ?: false
            }
        }

        private val ignoredPackages = setOf("com.android.systemui", "com.miui.home", "android")
    }

    private lateinit var wm: WindowManager
    private var bubble: CursorBubble? = null
    private var overlay: SelectionOverlay? = null
    private var foregroundPkg: String = ""
    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Prefs.init(this)
        ClipStore.init(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in ignoredPackages || pkg.contains("inputmethod") || pkg.contains("keyboard")) {
            if (pkg == "com.miui.home") { foregroundPkg = pkg; refreshBubble() }
            return
        }
        foregroundPkg = pkg
        refreshBubble()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        closeOverlay()
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null
        instance = null
        super.onDestroy()
    }

    // ---------- bubble ----------

    private fun showBubble() {
        if (bubble != null) return
        val b = CursorBubble(this,
            onTap = { openSelector() },
            onLongPress = {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            onMoved = { x, y -> Prefs.bubbleX = x; Prefs.bubbleY = y },
        )
        val size = b.sizePx
        val dm = resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (Prefs.bubbleX >= 0) Prefs.bubbleX else dm.widthPixels - size - (8 * dm.density).toInt()
            y = if (Prefs.bubbleY >= 0) Prefs.bubbleY else (dm.heightPixels * 0.42f).toInt()
        }
        b.params = lp
        b.windowManager = wm
        runCatching { wm.addView(b, lp) }.onSuccess { bubble = b }
        refreshBubble()
    }

    fun refreshBubble() {
        val b = bubble ?: return
        val inLinkedIn = foregroundPkg.contains("linkedin", true)
        val inOwnApp = foregroundPkg == packageName
        val show = overlay == null && !Prefs.bubbleHidden && !inOwnApp && (!Prefs.bubbleLinkedInOnly || inLinkedIn)
        b.visibility = if (show) android.view.View.VISIBLE else android.view.View.GONE
    }

    // ---------- selector ----------

    fun openSelector() {
        if (overlay != null) return
        val (pkg, blocks) = readScreen()
        if (blocks.isEmpty()) {
            Toast.makeText(this, "No text found on this screen", Toast.LENGTH_SHORT).show()
            return
        }
        val ov = SelectionOverlay(
            context = this,
            blocks = blocks,
            onCopy = { text -> finishWith(text, pkg, save = false) },
            onSave = { text -> finishWith(text, pkg, save = true) },
            onShare = { text -> share(text) },
            onClose = { closeOverlay() },
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }
        runCatching { wm.addView(ov, lp) }.onSuccess {
            overlay = ov
            refreshBubble()
        }
    }

    fun closeOverlay() {
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
        refreshBubble()
    }

    private fun sourceName(pkg: String): String = when {
        pkg.contains("linkedin", true) -> "LinkedIn"
        pkg.isBlank() -> "Screen"
        else -> runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault("Screen")
    }

    private fun finishWith(text: String, pkg: String, save: Boolean) {
        if (text.isBlank()) return
        closeOverlay()
        if (save) {
            val (r, clip) = ClipStore.capture(text, sourceName(pkg))
            Clipboard.write(this, clip?.combined(true) ?: text)
            val msg = when (r) {
                CaptureResult.SAVED -> "Saved to Scraping and copied"
                CaptureResult.LINK_ATTACHED -> "Link attached and copied"
                CaptureResult.ALREADY_SAVED -> "Already in vault, copied"
                CaptureResult.EMPTY -> "Nothing to save"
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        } else {
            Clipboard.write(this, text)
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        }
    }

    private fun share(text: String) {
        closeOverlay()
        main.postDelayed({
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            runCatching {
                startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }, 120)
    }

    /** Reads every visible text on the app windows under the bubble. */
    private fun readScreen(): Pair<String, List<TextBlock>> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        runCatching {
            windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .sortedByDescending { it.layer }
                .forEach { w -> w.root?.let { r -> if (r.packageName != packageName) roots += r } }
        }
        if (roots.isEmpty()) rootInActiveWindow?.let { roots += it }
        val pkg = roots.firstOrNull()?.packageName?.toString().orEmpty()

        val raw = mutableListOf<TextBlock>()
        val screen = Rect(0, 0, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        roots.forEach { collect(it, raw, screen, 0) }

        // Drop containers whose text is just their children's text repeated.
        val blocks = raw.filterIndexed { i, a ->
            raw.withIndex().none { (j, b) ->
                j != i && a.bounds.contains(b.bounds) && a.bounds != b.bounds && a.text.contains(b.text)
            }
        }.distinctBy { it.text + it.bounds.toShortString() }
            .sortedWith(compareBy<TextBlock> { it.bounds.top }.thenBy { it.bounds.left })
        return pkg to blocks
    }

    private fun collect(node: AccessibilityNodeInfo?, out: MutableList<TextBlock>, screen: Rect, depth: Int) {
        if (node == null || depth > 60) return
        if (!node.isVisibleToUser) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val value = when {
            text.isNotEmpty() -> text
            desc.length > 2 && node.childCount == 0 && !node.isClickable -> desc
            else -> ""
        }
        if (value.isNotEmpty()) {
            val r = Rect()
            node.getBoundsInScreen(r)
            if (r.width() > 4 && r.height() > 4 && Rect.intersects(r, screen)) {
                r.intersect(screen)
                out += TextBlock(value, r)
            }
        }
        for (i in 0 until node.childCount) collect(node.getChild(i), out, screen, depth + 1)
    }
}

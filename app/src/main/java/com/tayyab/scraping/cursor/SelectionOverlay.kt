package com.tayyab.scraping.cursor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

private enum class Mode { NONE, CURSOR, PAINT }

private val BG = Color.parseColor("#0A0E16")
private val SURFACE = Color.parseColor("#111725")
private val SURFACE2 = Color.parseColor("#172033")
private val LINE = Color.parseColor("#2A3550")
private val BLUE = Color.parseColor("#4A90FF")
private val BLUE_DEEP = Color.parseColor("#0A66C2")
private val GOLD = Color.parseColor("#D4AF6A")
private val TEXT = Color.parseColor("#EEF2F8")
private val MUTED = Color.parseColor("#8C97AB")

/**
 * Full-screen selector drawn over the app. Every text on screen is a block.
 *  - Drag the cursor handle: the reticle hovers blocks, lifting selects the block under it.
 *  - Tap the handle: toggles the block under the reticle.
 *  - Tap a block: toggles it. Swipe a finger across blocks: selects them all.
 *  - Edit: opens the joined text in an editor with normal cursor, selection, copy and paste.
 */
@SuppressLint("ViewConstructor")
class SelectionOverlay(
    context: Context,
    private val blocks: List<TextBlock>,
    private val onCopy: (String) -> Unit,
    private val onSave: (String) -> Unit,
    private val onShare: (String) -> Unit,
    private val onClose: () -> Unit,
    private val image: Bitmap? = null,
    private val eyebrow: String = "SCRAPING  CURSOR",
) : FrameLayout(context) {

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = (v * d)
    private fun dpi(v: Int) = (v * d).toInt()

    private val selected = linkedSetOf<Int>()
    private val canvasView = BlocksView()
    private val countLabel = label("", 13f, MUTED)
    private val hint = label("Drag the cursor or swipe over text to select", 12.5f, MUTED)
    private lateinit var editor: EditText
    private lateinit var editorPanel: LinearLayout
    private lateinit var bottom: LinearLayout

    private val statusBar = sysDimen("status_bar_height")
    private val navBar = sysDimen("navigation_bar_height")

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        addView(canvasView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(buildTopBar(), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP))
        bottom = buildBottomBar()
        addView(bottom, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        editorPanel = buildEditor()
        editorPanel.visibility = GONE
        addView(editorPanel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        updateCount()
        alpha = 0f
        animate().alpha(1f).setDuration(160).start()
        post { requestFocus() }
    }

    private fun sysDimen(name: String): Int {
        val id = resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            if (editorPanel.visibility == VISIBLE) closeEditor() else onClose()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Lines of the same paragraph are joined with a space, separate pieces with a blank line. */
    private fun selectedText(): String {
        val sb = StringBuilder()
        var lastGroup = Int.MIN_VALUE
        selected.sorted().forEach { i ->
            val b = blocks[i]
            if (sb.isNotEmpty()) sb.append(if (b.group >= 0 && b.group == lastGroup) " " else "\n\n")
            sb.append(b.text.trim())
            lastGroup = b.group
        }
        return sb.toString()
    }

    private fun updateCount() {
        countLabel.text = if (selected.isEmpty()) "${blocks.size} texts found" else "${selected.size} selected"
        hint.visibility = if (selected.isEmpty()) VISIBLE else GONE
        canvasView.invalidate()
    }

    private fun need(action: (String) -> Unit) {
        val t = selectedText()
        if (t.isBlank()) {
            hint.text = "Select some text first"
            hint.setTextColor(GOLD)
            hint.visibility = VISIBLE
        } else action(t)
    }

    // ---------------- UI pieces ----------------

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        this.text = text
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
    }

    private fun rounded(color: Int, radius: Float, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
        if (stroke != 0) setStroke(dpi(1), stroke)
    }

    private fun button(text: String, primary: Boolean = false, onClick: () -> Unit) = TextView(context).apply {
        this.text = text
        gravity = Gravity.CENTER
        setTextColor(if (primary) Color.WHITE else TEXT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        background = if (primary) GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(BLUE_DEEP, BLUE)
        ).apply { cornerRadius = dp(14f) } else rounded(SURFACE2, dp(14f), LINE)
        setPadding(dpi(10), dpi(12), dpi(10), dpi(12))
        setOnClickListener { onClick() }
    }

    private fun chip(text: String, onClick: () -> Unit) = TextView(context).apply {
        this.text = text
        setTextColor(TEXT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        background = rounded(Color.TRANSPARENT, dp(20f), LINE)
        setPadding(dpi(14), dpi(7), dpi(14), dpi(7))
        setOnClickListener { onClick() }
    }

    private fun goldLine() = View(context).apply {
        background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.TRANSPARENT, GOLD, GOLD, Color.TRANSPARENT)
        )
    }

    private fun buildTopBar(): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.argb(235, 10, 14, 22))
        setPadding(dpi(18), statusBar + dpi(10), dpi(12), 0)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(eyebrow, 10f, GOLD, true).apply { letterSpacing = 0.22f })
                addView(label("Select text", 19f, TEXT, true))
            }
            addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            addView(chip("Close") { onClose() })
        }
        addView(row)
        addView(goldLine(), LinearLayout.LayoutParams(-1, dpi(1)).apply { topMargin = dpi(10) })
    }

    private fun buildBottomBar(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(Color.argb(242, 17, 23, 37), dp(24f), LINE).apply {
            cornerRadii = floatArrayOf(dp(24f), dp(24f), dp(24f), dp(24f), 0f, 0f, 0f, 0f)
        }
        setPadding(dpi(16), dpi(14), dpi(16), navBar + dpi(14))
        isClickable = true

        val r1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(countLabel, LinearLayout.LayoutParams(0, -2, 1f))
            addView(chip("Select all") {
                selected.clear(); selected.addAll(blocks.indices); updateCount()
            })
            addView(View(context), LinearLayout.LayoutParams(dpi(8), 1))
            addView(chip("Clear") { selected.clear(); updateCount() })
        }
        addView(r1)
        addView(hint, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(6) })
        val r2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            fun lp(w: Float) = LinearLayout.LayoutParams(0, -2, w).apply { marginEnd = dpi(8) }
            addView(button("Copy", primary = true) { need(onCopy) }, lp(1.2f))
            addView(button("Save") { need(onSave) }, lp(1f))
            addView(button("Edit") { need { openEditor(it) } }, lp(1f))
            addView(button("Share") { need(onShare) }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        addView(r2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(12) })
    }

    private fun buildEditor(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(BG)
        isClickable = true
        setPadding(dpi(18), statusBar + dpi(12), dpi(18), dpi(12))

        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(label("EDIT  SELECTION", 10f, GOLD, true).apply { letterSpacing = 0.22f })
                addView(label("Long-press to select words", 13f, MUTED))
            }
            addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            addView(chip("Back") { closeEditor() })
        }
        addView(top)
        addView(goldLine(), LinearLayout.LayoutParams(-1, dpi(1)).apply { topMargin = dpi(12); bottomMargin = dpi(12) })

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            fun lp(w: Float) = LinearLayout.LayoutParams(0, -2, w).apply { marginEnd = dpi(8) }
            addView(button("Copy", primary = true) { onCopy(editorChoice()) }, lp(1.2f))
            addView(button("Save") { onSave(editor.text.toString()) }, lp(1f))
            addView(button("Share") { onShare(editorChoice()) }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        addView(actions)

        editor = EditText(context).apply {
            setTextColor(TEXT)
            setHintTextColor(MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setLineSpacing(0f, 1.25f)
            gravity = Gravity.TOP or Gravity.START
            background = rounded(SURFACE, dp(18f), LINE)
            setPadding(dpi(16), dpi(14), dpi(16), dpi(14))
            highlightColor = Color.argb(110, 74, 144, 255)
            isVerticalScrollBarEnabled = true
        }
        addView(editor, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dpi(12) })
        addView(
            label("Copy and Share use the highlighted part if you select some words, otherwise everything.", 11.5f, MUTED),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(8) },
        )
    }

    private fun editorChoice(): String {
        val s = editor.selectionStart
        val e = editor.selectionEnd
        val all = editor.text.toString()
        return if (s in 0 until e && e <= all.length) all.substring(s, e) else all
    }

    private fun openEditor(text: String) {
        editor.setText(text)
        editorPanel.visibility = VISIBLE
        editorPanel.alpha = 0f
        editorPanel.animate().alpha(1f).setDuration(150).start()
        editor.requestFocus()
        editor.setSelection(editor.text.length)
        post {
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun closeEditor() {
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(editor.windowToken, 0)
        editorPanel.visibility = GONE
        requestFocus()
    }

    // ---------------- canvas with blocks + cursor ----------------

    private inner class BlocksView : View(context) {
        private val origin = IntArray(2)
        private val rects = blocks.map { RectF(it.bounds) }
        private val scrim = Paint().apply { color = Color.argb(150, 6, 9, 15) }
        private val blockStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = dp(1.2f); color = Color.argb(120, 238, 242, 248)
        }
        private val blockFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 238, 242, 248) }
        private val selFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(80, 74, 144, 255) }
        private val selStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = dp(2f); color = BLUE
        }
        private val hoverStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = dp(2f); color = GOLD
            pathEffect = DashPathEffect(floatArrayOf(dp(6f), dp(4f)), 0f)
        }
        private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = dp(2.4f); color = GOLD; strokeCap = Paint.Cap.ROUND
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = dp(2f); color = GOLD
        }
        private val ringShade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 212, 175, 106) }
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
        private val stem = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD; strokeWidth = dp(1.6f) }
        private val handleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLUE_DEEP }
        private val handleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = dp(2f); color = Color.WHITE
        }
        private val grip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = dp(1.6f); strokeCap = Paint.Cap.ROUND }
        private val tipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE2 }
        private val tipText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT; textSize = dp(12.5f); typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }

        private val cursor = PointF(-1f, -1f)
        private val handleOffset get() = dp(52f)
        private var hover = -1

        private var mode = Mode.NONE
        private val down = PointF()
        private val grab = PointF()
        private var moved = false
        private var downBlock = -1
        private var paintSelect = true
        private val slop = ViewConfiguration.get(context).scaledTouchSlop

        private val imgDst = RectF()
        private var scale = 1f
        private var offX = 0f
        private var offY = 0f
        private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val imgScrim = Paint().apply { color = Color.argb(95, 6, 9, 15) }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            image?.let { bmp ->
                val top = statusBar + dp(80f)
                val bottom = h - navBar - dp(150f)
                val availH = (bottom - top).coerceAtLeast(h * 0.5f)
                val availW = w - dp(12f)
                scale = minOf(availW / bmp.width, availH / bmp.height)
                val dw = bmp.width * scale
                val dh = bmp.height * scale
                offX = (w - dw) / 2f
                offY = top + (availH - dh) / 2f
                imgDst.set(offX, offY, offX + dw, offY + dh)
            }
            if (cursor.x < 0) cursor.set(w / 2f, h * 0.42f)
            hover = blockAt(cursor.x, cursor.y)
        }

        private fun sx(r: RectF): RectF {
            if (image != null) {
                return RectF(offX + r.left * scale, offY + r.top * scale, offX + r.right * scale, offY + r.bottom * scale)
            }
            getLocationOnScreen(origin)
            return RectF(r.left - origin[0], r.top - origin[1], r.right - origin[0], r.bottom - origin[1])
        }

        private fun blockAt(x: Float, y: Float): Int {
            var best = -1
            var bestArea = Float.MAX_VALUE
            rects.forEachIndexed { i, r0 ->
                val r = sx(r0)
                if (r.contains(x, y)) {
                    val a = r.width() * r.height()
                    if (a < bestArea) { bestArea = a; best = i }
                }
            }
            return best
        }

        override fun onDraw(c: Canvas) {
            if (image != null) {
                c.drawColor(BG)
                c.drawBitmap(image, null, imgDst, bmpPaint)
                c.drawRect(imgDst, imgScrim)
            } else {
                c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
            }
            val rad = dp(8f)
            rects.forEachIndexed { i, r0 ->
                val r = sx(r0).apply { inset(-dp(2f), -dp(2f)) }
                if (i in selected) {
                    c.drawRoundRect(r, rad, rad, selFill)
                    c.drawRoundRect(r, rad, rad, selStroke)
                    corners(c, r)
                } else {
                    c.drawRoundRect(r, rad, rad, blockFill)
                    c.drawRoundRect(r, rad, rad, blockStroke)
                }
                if (i == hover) c.drawRoundRect(r, rad, rad, hoverStroke)
            }
            drawCursor(c)
        }

        private fun corners(c: Canvas, r: RectF) {
            val k = dp(9f).coerceAtMost(r.width() / 3).coerceAtMost(r.height() / 3)
            c.drawLine(r.left, r.top + k, r.left, r.top, tick); c.drawLine(r.left, r.top, r.left + k, r.top, tick)
            c.drawLine(r.right - k, r.bottom, r.right, r.bottom, tick); c.drawLine(r.right, r.bottom, r.right, r.bottom - k, tick)
        }

        private fun drawCursor(c: Canvas) {
            val x = cursor.x
            val y = cursor.y
            val hy = y + handleOffset
            c.drawLine(x, y + dp(14f), x, hy - dp(16f), stem)
            c.drawCircle(x, y, dp(14f), ringShade)
            c.drawCircle(x, y, dp(14f), ringPaint)
            c.drawCircle(x, y, dp(2.6f), dot)
            c.drawLine(x - dp(22f), y, x - dp(16f), y, stem); c.drawLine(x + dp(16f), y, x + dp(22f), y, stem)
            c.drawLine(x, y - dp(22f), x, y - dp(16f), stem)
            c.drawCircle(x, hy, dp(17f), handleFill)
            c.drawCircle(x, hy, dp(17f), handleRing)
            for (i in -1..1) c.drawLine(x - dp(6f), hy + i * dp(4.5f), x + dp(6f), hy + i * dp(4.5f), grip)

            if (hover >= 0 && mode == Mode.CURSOR) {
                val t = TextUtils.ellipsize(
                    blocks[hover].text.replace('\n', ' '), android.text.TextPaint(tipText), dp(230f), TextUtils.TruncateAt.END
                ).toString()
                val tw = tipText.measureText(t)
                val left = (x - tw / 2 - dp(12f)).coerceIn(dp(8f), width - tw - dp(32f))
                val top = y - dp(66f)
                val box = RectF(left, top, left + tw + dp(24f), top + dp(32f))
                c.drawRoundRect(box, dp(10f), dp(10f), tipBg)
                c.drawText(t, box.left + dp(12f), box.top + dp(21f), tipText)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val x = e.x
            val y = e.y
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    down.set(x, y); moved = false
                    val onHandle = hypot(x - cursor.x, y - (cursor.y + handleOffset)) < dp(34f) ||
                        hypot(x - cursor.x, y - cursor.y) < dp(22f)
                    if (onHandle) {
                        mode = Mode.CURSOR
                        grab.set(cursor.x - x, cursor.y - y)
                    } else {
                        mode = Mode.PAINT
                        downBlock = blockAt(x, y)
                        paintSelect = downBlock < 0 || downBlock !in selected
                    }
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && hypot(x - down.x, y - down.y) > slop) moved = true
                    if (mode == Mode.CURSOR) {
                        cursor.set(
                            (x + grab.x).coerceIn(0f, width.toFloat()),
                            (y + grab.y).coerceIn(0f, height.toFloat() - handleOffset),
                        )
                        hover = blockAt(cursor.x, cursor.y)
                        invalidate()
                    } else if (mode == Mode.PAINT && moved) {
                        val b = blockAt(x, y)
                        if (b >= 0) {
                            val changed = if (paintSelect) selected.add(b) else selected.remove(b)
                            if (changed) {
                                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                updateCount()
                            }
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (mode == Mode.CURSOR) {
                        val b = blockAt(cursor.x, cursor.y)
                        if (b >= 0) {
                            if (!moved) { if (!selected.remove(b)) selected.add(b) } else selected.add(b)
                            performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        }
                        hover = b
                        updateCount()
                    } else if (mode == Mode.PAINT && !moved) {
                        val b = blockAt(x, y)
                        if (b >= 0) {
                            if (!selected.remove(b)) selected.add(b)
                            cursor.set(x, y.coerceAtMost(height - handleOffset))
                            hover = b
                            performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            updateCount()
                        }
                    }
                    mode = Mode.NONE
                    invalidate()
                }
                MotionEvent.ACTION_CANCEL -> { mode = Mode.NONE; invalidate() }
            }
            return true
        }
    }
}

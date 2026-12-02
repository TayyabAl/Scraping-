package com.tayyab.scraping.cursor

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs

/** Floating round handle with the Scraping capture-brackets mark. Drag to move, tap to select text. */
@SuppressLint("ViewConstructor")
class CursorBubble(
    context: Context,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit,
    private val onMoved: (Int, Int) -> Unit,
) : View(context) {

    private val d = resources.displayMetrics.density
    val sizePx = (56 * d).toInt()
    var params: WindowManager.LayoutParams? = null
    var windowManager: WindowManager? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.6f * d; color = Color.parseColor("#D4AF6A")
    }
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2.2f * d; strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#D4AF6A")
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2.4f * d; strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false
    private var pressed = false
    private val longPress = Runnable { if (!dragging) { pressed = false; onLongPress() } }

    init {
        alpha = 0.94f
        elevation = 6 * d
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        fill.shader = RadialGradient(
            w * 0.35f, h * 0.3f, w * 0.75f,
            Color.parseColor("#1C2A44"), Color.parseColor("#0A0E16"), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val r = w / 2f - 2 * d
        c.drawCircle(w / 2, w / 2, r, fill)
        c.drawCircle(w / 2, w / 2, r, ring)
        // corner brackets
        val a = w * 0.30f
        val b = w * 0.70f
        val k = w * 0.10f
        path.reset()
        path.moveTo(a, a + k); path.lineTo(a, a); path.lineTo(a + k, a)
        path.moveTo(b - k, a); path.lineTo(b, a); path.lineTo(b, a + k)
        path.moveTo(b, b - k); path.lineTo(b, b); path.lineTo(b - k, b)
        path.moveTo(a + k, b); path.lineTo(a, b); path.lineTo(a, b - k)
        c.drawPath(path, mark)
        // text lines
        line.color = Color.parseColor("#4A90FF")
        c.drawLine(w * 0.39f, w * 0.43f, w * 0.61f, w * 0.43f, line)
        line.color = Color.parseColor("#EEF2F8")
        c.drawLine(w * 0.39f, w * 0.52f, w * 0.61f, w * 0.52f, line)
        c.drawLine(w * 0.39f, w * 0.61f, w * 0.52f, w * 0.61f, line)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val lp = params ?: return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = e.rawX; downRawY = e.rawY
                startX = lp.x; startY = lp.y
                dragging = false; pressed = true
                animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).start()
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong() + 150)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downRawX
                val dy = e.rawY - downRawY
                if (!dragging && (abs(dx) > slop || abs(dy) > slop)) {
                    dragging = true
                    removeCallbacks(longPress)
                }
                if (dragging) {
                    lp.x = (startX + dx).toInt()
                    lp.y = (startY + dy).toInt().coerceAtLeast(0)
                    runCatching { windowManager?.updateViewLayout(this, lp) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPress)
                animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                if (dragging) snapToEdge()
                else if (pressed && e.actionMasked == MotionEvent.ACTION_UP) onTap()
                pressed = false
            }
        }
        return true
    }

    private fun snapToEdge() {
        val lp = params ?: return
        val screenW = resources.displayMetrics.widthPixels
        val margin = (6 * d).toInt()
        val target = if (lp.x + sizePx / 2 < screenW / 2) margin else screenW - sizePx - margin
        ValueAnimator.ofInt(lp.x, target).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                lp.x = it.animatedValue as Int
                runCatching { windowManager?.updateViewLayout(this@CursorBubble, lp) }
            }
            start()
        }
        onMoved(target, lp.y)
    }
}

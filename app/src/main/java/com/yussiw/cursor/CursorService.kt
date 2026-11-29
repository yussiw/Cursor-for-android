package com.yussiw.cursor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlin.math.max
import kotlin.math.min

class CursorService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var cursor: CursorView? = null
    private var cursorParams: WindowManager.LayoutParams? = null
    private var pad: ControlPadView? = null

    private var cursorX = 0f
    private var cursorY = 0f
    private var screenWidth = 0
    private var screenHeight = 0
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val displaySize = Point()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealSize(displaySize)
        screenWidth = displaySize.x
        screenHeight = displaySize.y
        cursorX = screenWidth / 2f
        cursorY = screenHeight / 2f
        showCursor()
        showControlPad()
    }

    private fun showCursor() {
        if (cursor != null) return
        val size = (36 * resources.displayMetrics.density).toInt()
        val view = CursorView(this)
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cursorX.toInt()
            y = cursorY.toInt()
        }
        cursor = view
        cursorParams = lp
        wm.addView(view, lp)
    }

    private fun showControlPad() {
        if (pad != null) return
        val density = resources.displayMetrics.density
        val size = (104 * density).toInt()
        val margin = (22 * density).toInt()
        val view = ControlPadView()
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = margin
            y = margin + (48 * density).toInt()
        }
        pad = view
        wm.addView(view, lp)
    }

    private fun moveCursor(dx: Float, dy: Float) {
        val sensitivity = 1.8f
        cursorX = min(max(cursorX + dx * sensitivity, 0f), (screenWidth - 1).toFloat())
        cursorY = min(max(cursorY + dy * sensitivity, 0f), (screenHeight - 1).toFloat())
        val lp = cursorParams ?: return
        lp.x = cursorX.toInt()
        lp.y = cursorY.toInt()
        cursor?.let { try { wm.updateViewLayout(it, lp) } catch (_: Exception) {} }
    }

    private fun clickAtCursor() {
        val density = resources.displayMetrics.density
        val x = min(max(cursorX + 4f * density, 0f), (screenWidth - 1).toFloat())
        val y = min(max(cursorY + 3f * density, 0f), (screenHeight - 1).toFloat())
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 70))
            .build()
        dispatchGesture(gesture, null, handler)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        pad?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        cursor?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        pad = null
        cursor = null
        cursorParams = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private inner class ControlPadView : View(this@CursorService) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            alpha = 58
            style = Paint.Style.FILL
        }
        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 105
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * resources.displayMetrics.density
        }
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 135
            style = Paint.Style.FILL
        }
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = min(cx, cy) - 2f
            canvas.drawCircle(cx, cy, radius, fill)
            canvas.drawCircle(cx, cy, radius, outline)
            canvas.drawCircle(cx, cy, 3.5f * resources.displayMetrics.density, dot)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    lastX = event.x
                    lastY = event.y
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val totalX = event.x - downX
                    val totalY = event.y - downY
                    if (!moved && (kotlin.math.abs(totalX) > touchSlop || kotlin.math.abs(totalY) > touchSlop)) {
                        moved = true
                    }
                    if (moved) {
                        moveCursor(event.x - lastX, event.y - lastY)
                    }
                    lastX = event.x
                    lastY = event.y
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) clickAtCursor()
                    performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> return true
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }

    private class CursorView(context: android.content.Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val path = Path().apply {
                moveTo(4*d, 3*d)
                lineTo(4*d, 27*d)
                lineTo(10*d, 20*d)
                lineTo(16*d, 31*d)
                lineTo(20*d, 29*d)
                lineTo(14*d, 18*d)
                lineTo(24*d, 17*d)
                close()
            }
            paint.color = Color.WHITE
            paint.style = Paint.Style.FILL
            canvas.drawPath(path, paint)
            paint.color = Color.BLACK
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.8f*d
            canvas.drawPath(path, paint)
        }
    }
}

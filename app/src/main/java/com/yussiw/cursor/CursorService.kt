package com.yussiw.cursor

import android.accessibilityservice.AccessibilityService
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
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.accessibilityservice.GestureDescription

class CursorService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private var cursor: CursorView? = null
    private var params: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        showCursor()
    }

    private fun showCursor() {
        if (cursor != null) return
        val view = CursorView(this) { x, y -> clickAt(x, y) }
        val size = (36 * resources.displayMetrics.density).toInt()
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val display = Point()
            wm.defaultDisplay.getSize(display)
            x = display.x / 2
            y = display.y / 2
        }
        cursor = view
        params = lp
        wm.addView(view, lp)
    }

    private fun clickAt(x: Float, y: Float) {
        val path = android.graphics.Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
            .build()
        dispatchGesture(gesture, null, null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        cursor?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        cursor = null
        super.onDestroy()
    }

    private class CursorView(context: CursorService, val click: (Float, Float) -> Unit) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false
        private val threshold = 8f * resources.displayMetrics.density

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

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val lp = (layoutParams as WindowManager.LayoutParams)
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (kotlin.math.abs(dx) > threshold || kotlin.math.abs(dy) > threshold) moved = true
                    if (moved) {
                        lp.x = (startX + dx).toInt()
                        lp.y = (startY + dy).toInt()
                        (context as CursorService).wm.updateViewLayout(this, lp)
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val location = IntArray(2)
                        getLocationOnScreen(location)
                        val d = resources.displayMetrics.density\n                        click(location[0] + 4f * d, location[1] + 3f * d)
                    }
                    performClick()
                    return true
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }
}

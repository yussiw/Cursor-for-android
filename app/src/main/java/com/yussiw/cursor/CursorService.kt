package com.yussiw.cursor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class CursorService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var cursor: CursorLayer? = null
    private var pad: ControlPadView? = null
    private var cursorX = 0f
    private var cursorY = 0f
    private var screenWidth = 0
    private var screenHeight = 0
    private var sensitivity = 2.0f
    private var cursorSize = 30f
    private var cursorColor = Color.WHITE
    private var padSize = 96
    private var padOpacity = 42
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private var receiverRegistered = false

    private val settingsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadSettings()
            cursor?.updateStyle(cursorSize, cursorColor)
            pad?.updateStyle(padOpacity)
            resizePad()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val displaySize = Point()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealSize(displaySize)
        screenWidth = displaySize.x
        screenHeight = displaySize.y
        loadSettings()
        cursorX = screenWidth * 0.48f
        cursorY = screenHeight * 0.48f
        val filter = IntentFilter(CursorPrefs.ACTION_CHANGED)
        registerReceiver(settingsReceiver, filter)
        receiverRegistered = true
        showCursor()
        showControlPad()
    }

    private fun loadSettings() {
        val p = getSharedPreferences(CursorPrefs.FILE, MODE_PRIVATE)
        sensitivity = p.getFloat(CursorPrefs.SENSITIVITY, 2.0f)
        cursorSize = p.getFloat(CursorPrefs.CURSOR_SIZE, 30f)
        cursorColor = p.getInt(CursorPrefs.CURSOR_COLOR, Color.WHITE)
        padSize = p.getInt(CursorPrefs.PAD_SIZE, 96)
        padOpacity = p.getInt(CursorPrefs.PAD_OPACITY, 42)
    }

    private fun showCursor() {
        if (cursor != null) return
        val view = CursorLayer(this).apply { updateStyle(cursorSize, cursorColor) }
        val lp = WindowManager.LayoutParams(
            screenWidth, screenHeight,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        cursor = view
        wm.addView(view, lp)
        view.updatePosition(cursorX, cursorY)
    }

    private fun showControlPad() {
        if (pad != null) return
        val density = resources.displayMetrics.density
        val margin = (18 * density).toInt()
        val view = ControlPadView().apply { updateStyle(padOpacity) }
        val lp = WindowManager.LayoutParams(
            (padSize * density).toInt(), (padSize * density).toInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = margin
            y = margin + (42 * density).toInt()
        }
        pad = view
        wm.addView(view, lp)
    }

    private fun resizePad() {
        val view = pad ?: return
        val density = resources.displayMetrics.density
        val margin = (18 * density).toInt()
        val lp = view.layoutParams as? WindowManager.LayoutParams ?: return
        val newSize = (padSize * density).toInt()
        if (lp.width != newSize || lp.height != newSize) {
            lp.width = newSize
            lp.height = newSize
            lp.x = margin
            lp.y = margin + (42 * density).toInt()
            try { wm.updateViewLayout(view, lp) } catch (_: Exception) {}
        }
    }

    private fun moveCursor(dx: Float, dy: Float) {
        val density = resources.displayMetrics.density
        val maxX = (screenWidth - cursorSize * density - 2f).coerceAtLeast(0f)
        val maxY = (screenHeight - cursorSize * density - 2f).coerceAtLeast(0f)
        cursorX = min(max(cursorX + dx * sensitivity, 0f), maxX)
        cursorY = min(max(cursorY + dy * sensitivity, 0f), maxY)
        cursor?.updatePosition(cursorX, cursorY)
    }

    private fun clickAtCursor() {
        val density = resources.displayMetrics.density
        // The arrow's actual hotspot is its tip (2dp, 1dp), not its top-left.
        // Convert the overlay's local coordinates to physical screen coordinates
        // so status/navigation-bar insets cannot shift the dispatched tap.
        val screenOrigin = IntArray(2)
        cursor?.getLocationOnScreen(screenOrigin)
        val x = (screenOrigin[0] + cursorX + 2f * density)
            .coerceIn(0f, (screenWidth - 1).toFloat())
        val y = (screenOrigin[1] + cursorY + 1f * density)
            .coerceIn(0f, (screenHeight - 1).toFloat())
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 65))
            .build()
        dispatchGesture(gesture, null, handler)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(settingsReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
        pad?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        cursor?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        pad = null
        cursor = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private inner class ControlPadView : View(this@CursorService) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.STROKE
            strokeWidth = 1.4f * resources.displayMetrics.density
        }
        private val center = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

        fun updateStyle(opacity: Int) {
            fill.alpha = opacity.coerceIn(10, 90)
            outline.alpha = (opacity + 45).coerceIn(55, 180)
            center.alpha = 150
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = min(cx, cy) - 2f
            canvas.drawCircle(cx, cy, radius, fill)
            canvas.drawCircle(cx, cy, radius, outline)
            canvas.drawCircle(cx, cy, 3.2f * resources.displayMetrics.density, center)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x; downY = event.y
                    lastX = event.x; lastY = event.y
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop)) moved = true
                    if (moved) moveCursor(event.x - lastX, event.y - lastY)
                    lastX = event.x; lastY = event.y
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

    private class CursorLayer(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var x = 0f
        private var y = 0f
        private var sizeDp = 30f
        private var color = Color.WHITE
        private val density = resources.displayMetrics.density
        private val dirty = Rect()

        init { setLayerType(View.LAYER_TYPE_HARDWARE, null) }

        fun updateStyle(size: Float, tint: Int) {
            sizeDp = size.coerceIn(20f, 52f)
            color = tint
            invalidate()
        }

        fun updatePosition(newX: Float, newY: Float) {
            val oldX = x
            val oldY = y
            x = newX
            y = newY
            val extent = (sizeDp * 1.15f * density).toInt() + 4
            if (width > 0 && height > 0) {
                dirty.set(oldX.toInt() - 3, oldY.toInt() - 3, oldX.toInt() + extent, oldY.toInt() + extent)
                invalidate(dirty)
                dirty.set(x.toInt() - 3, y.toInt() - 3, x.toInt() + extent, y.toInt() + extent)
                invalidate(dirty)
            } else invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = density * (sizeDp / 30f)
            canvas.save()
            canvas.translate(x, y)
            val path = Path().apply {
                moveTo(2*d, 1*d)
                lineTo(2*d, 27*d)
                lineTo(9*d, 20*d)
                lineTo(15*d, 31*d)
                lineTo(19*d, 29*d)
                lineTo(13*d, 18*d)
                lineTo(23*d, 17*d)
                close()
            }
            paint.color = Color.argb(190, 0, 0, 0)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3.2f * d
            paint.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(path, paint)
            paint.color = color
            paint.style = Paint.Style.FILL
            canvas.drawPath(path, paint)
            canvas.restore()
        }
    }
}

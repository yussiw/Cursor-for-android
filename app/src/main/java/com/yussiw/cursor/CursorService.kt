package com.yussiw.cursor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs

class CursorService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private var cursor: CursorView? = null
    private var params: WindowManager.LayoutParams? = null

    private data class FingerState(
        var lastX: Float,
        var lastY: Float,
        val startX: Float,
        val startY: Float,
        var moved: Boolean = false
    )

    private val fingers = mutableMapOf<Int, FingerState>()
    private var remainderX = 0f
    private var remainderY = 0f
    private val density: Float
        get() = resources.displayMetrics.density
    private val moveThreshold: Float
        get() = 2f * density

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        showCursor()
    }

    private fun showCursor() {
        if (cursor != null) return

        val view = CursorView(this)
        val size = (36 * density).toInt()
        val lp = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val display = Point()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display.x = resources.displayMetrics.widthPixels
                display.y = resources.displayMetrics.heightPixels
            } else {
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealSize(display)
            }
            x = (display.x - size) / 2
            y = (display.y - size) / 2
        }

        cursor = view
        params = lp
        wm.addView(view, lp)
    }

    private fun moveCursor(dx: Float, dy: Float) {
        val lp = params ?: return
        val view = cursor ?: return
        val display = Point()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display.x = resources.displayMetrics.widthPixels
            display.y = resources.displayMetrics.heightPixels
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(display)
        }

        val size = view.layoutParams.width
        val exactX = dx + remainderX
        val exactY = dy + remainderY
        val wholeX = exactX.toInt()
        val wholeY = exactY.toInt()
        remainderX = exactX - wholeX
        remainderY = exactY - wholeY
        lp.x = (lp.x + wholeX).coerceIn(0, (display.x - size).coerceAtLeast(0))
        lp.y = (lp.y + wholeY).coerceIn(0, (display.y - size).coerceAtLeast(0))
        wm.updateViewLayout(view, lp)
    }

    private fun clickAtCursor() {
        val lp = params ?: return
        val x = lp.x + 4f * density
        val y = lp.y + 3f * density
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
            .build()
        dispatchGesture(gesture, null, null)
    }

    override fun onMotionEvent(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                val x = event.getX(index)
                val y = event.getY(index)
                fingers[id] = FingerState(x, y, x, y)
            }

            MotionEvent.ACTION_MOVE -> {
                var totalDx = 0f
                var totalDy = 0f

                for (index in 0 until event.pointerCount) {
                    val id = event.getPointerId(index)
                    val finger = fingers[id] ?: continue
                    val currentX = event.getX(index)
                    val currentY = event.getY(index)
                    val dx = currentX - finger.lastX
                    val dy = currentY - finger.lastY

                    if (abs(currentX - finger.startX) > moveThreshold ||
                        abs(currentY - finger.startY) > moveThreshold
                    ) {
                        finger.moved = true
                    }
                    totalDx += dx
                    totalDy += dy
                    finger.lastX = currentX
                    finger.lastY = currentY
                }

                if (totalDx != 0f || totalDy != 0f) {
                    moveCursor(totalDx, totalDy)
                }
            }

            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                val finger = fingers.remove(id)
                if (finger != null && !finger.moved) {
                    clickAtCursor()
                }
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    fingers.clear()
                }
            }

            MotionEvent.ACTION_CANCEL -> fingers.clear()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {
        fingers.clear()
    }

    override fun onDestroy() {
        cursor?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        cursor = null
        params = null
        fingers.clear()
        super.onDestroy()
    }

    private class CursorView(context: CursorService) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val path = Path().apply {
                moveTo(4 * d, 3 * d)
                lineTo(4 * d, 27 * d)
                lineTo(10 * d, 20 * d)
                lineTo(16 * d, 31 * d)
                lineTo(20 * d, 29 * d)
                lineTo(14 * d, 18 * d)
                lineTo(24 * d, 17 * d)
                close()
            }
            paint.color = Color.WHITE
            paint.style = Paint.Style.FILL
            canvas.drawPath(path, paint)
            paint.color = Color.BLACK
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.8f * d
            canvas.drawPath(path, paint)
        }
    }
}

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
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlin.math.max
import kotlin.math.min

class CursorService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var cursor: CursorView? = null
    private var cursorParams: WindowManager.LayoutParams? = null
    private var touchCapture: TouchCaptureView? = null
    private var captureParams: WindowManager.LayoutParams? = null

    private var lastX = 0f
    private var lastY = 0f
    private var cursorX = 0f
    private var cursorY = 0f
    private var screenWidth = 0
    private var screenHeight = 0
    private var isCapturing = false

    private val captureFailsafe = Runnable {
        // Never leave the full-screen touch interceptor attached after a stuck gesture.
        stopCapturing()
    }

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
        showTouchCapture()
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

    private fun showTouchCapture() {
        if (touchCapture != null) return
        val view = TouchCaptureView()
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        touchCapture = view
        captureParams = lp
        // Add first; cursor is a separate, non-touchable window above it.
        wm.addView(view, lp)
    }

    private fun moveCursor(dx: Float, dy: Float) {
        cursorX = min(max(cursorX + dx, 0f), (screenWidth - 1).toFloat())
        cursorY = min(max(cursorY + dy, 0f), (screenHeight - 1).toFloat())
        val lp = cursorParams ?: return
        lp.x = cursorX.toInt()
        lp.y = cursorY.toInt()
        cursor?.let { try { wm.updateViewLayout(it, lp) } catch (_: Exception) {} }
    }

    private fun startCapturing(x: Float, y: Float) {
        isCapturing = true
        lastX = x
        lastY = y
        handler.removeCallbacks(captureFailsafe)
        handler.postDelayed(captureFailsafe, 2500L)
    }

    private fun stopCapturing() {
        handler.removeCallbacks(captureFailsafe)
        isCapturing = false
        val view = touchCapture
        touchCapture = null
        captureParams = null
        if (view != null) {
            try { wm.removeView(view) } catch (_: Exception) {}
        }
        // Recreate the transparent input layer after the injected click completes.
        handler.postDelayed({
            if (cursor != null && touchCapture == null) {
                try { showTouchCapture() } catch (_: Exception) {}
            }
        }, 180L)
    }

    private fun clickAtCursor() {
        val density = resources.displayMetrics.density
        // The pointer artwork's tip is near its upper-left corner.
        val x = min(max(cursorX + 4f * density, 0f), (screenWidth - 1).toFloat())
        val y = min(max(cursorY + 3f * density, 0f), (screenHeight - 1).toFloat())
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 70))
            .build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                // Input capture is restored by stopCapturing's delayed task.
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                // Do not keep the screen intercepted if gesture injection fails.
                handler.post { if (touchCapture == null && cursor != null) showTouchCapture() }
            }
        }, handler)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() { stopCapturing() }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopCapturing()
        cursor?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        cursor = null
        cursorParams = null
        super.onDestroy()
    }

    private inner class TouchCaptureView : View(this@CursorService) {
        init { setBackgroundColor(Color.TRANSPARENT) }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startCapturing(event.rawX, event.rawY)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isCapturing) {
                        val dx = event.rawX - lastX
                        val dy = event.rawY - lastY
                        lastX = event.rawX
                        lastY = event.rawY
                        moveCursor(dx, dy)
                        handler.removeCallbacks(captureFailsafe)
                        handler.postDelayed(captureFailsafe, 2500L)
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (isCapturing) {
                        stopCapturing()
                        handler.postDelayed({ if (cursor != null) clickAtCursor() }, 40L)
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    stopCapturing()
                    return true
                }
            }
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

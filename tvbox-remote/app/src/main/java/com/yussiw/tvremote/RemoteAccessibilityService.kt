package com.yussiw.tvremote

import android.accessibilityservice.AccessibilityService
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

class RemoteAccessibilityService : AccessibilityService() {
    companion object { const val PORT = 45821 }

    private val main = Handler(Looper.getMainLooper())
    private val clickExecutor = Executors.newSingleThreadExecutor()
    private lateinit var windowManager: WindowManager
    private var container: FrameLayout? = null
    private var cursorView: CursorView? = null
    @Volatile private var server: ServerSocket? = null
    @Volatile private var running = false
    @Volatile private var cursorX = 0f
    @Volatile private var cursorY = 0f
    private var screenW = 1
    private var screenH = 1
    private val speed = 1.8f

    // Acumulador de movimento: junta vários MOVE em um único redesenho.
    private val lock = Any()
    private var pendingDx = 0f
    private var pendingDy = 0f
    private var moveScheduled = false

    private val applyMove = Runnable {
        var dx = 0f
        var dy = 0f
        synchronized(lock) {
            dx = pendingDx; dy = pendingDy
            pendingDx = 0f; pendingDy = 0f
            moveScheduled = false
        }
        cursorX = (cursorX + dx * speed).coerceIn(0f, (screenW - 2).toFloat())
        cursorY = (cursorY + dy * speed).coerceIn(0f, (screenH - 2).toFloat())
        cursorView?.moveTo(cursorX, cursorY)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        screenW = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        screenH = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        cursorX = screenW * 0.5f; cursorY = screenH * 0.5f
        showCursor()
        startServer()
    }

    private fun showCursor() {
        if (container != null) return
        val d = resources.displayMetrics.density
        val cursor = CursorView()
        val box = FrameLayout(this)
        box.addView(cursor, FrameLayout.LayoutParams((26 * d).toInt(), (36 * d).toInt()))
        val params = WindowManager.LayoutParams(
            screenW, screenH, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        container = box
        cursorView = cursor
        windowManager.addView(box, params)
        cursor.moveTo(cursorX, cursorY)
    }

    private fun startServer() {
        if (running) return
        running = true
        Thread {
            try {
                ServerSocket(PORT).use { listener ->
                    server = listener
                    while (running) handleClient(listener.accept())
                }
            } catch (_: Exception) {
            } finally { running = false }
        }.apply { name = "TVMouseServer"; isDaemon = true }.start()
    }

    private fun handleClient(client: Socket) {
        client.use { socket ->
            try {
                socket.tcpNoDelay = true
                val reader = socket.getInputStream().bufferedReader(Charsets.UTF_8)
                while (running && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    handleCommand(line)
                }
            } catch (_: Exception) { }
        }
    }

    private fun handleCommand(line: String) {
        val parts = line.split("|", limit = 3)
        when (parts.firstOrNull()) {
            "MOVE" -> {
                val dx = parts.getOrNull(1)?.toFloatOrNull() ?: return
                val dy = parts.getOrNull(2)?.toFloatOrNull() ?: return
                synchronized(lock) {
                    pendingDx += dx; pendingDy += dy
                    if (!moveScheduled) { moveScheduled = true; main.post(applyMove) }
                }
            }
            "CLICK" -> {
                val x = cursorX.toInt()
                val y = cursorY.toInt()
                clickExecutor.execute { clickAt(x, y) }
            }
            "TEXT" -> {
                val value = try {
                    String(Base64.decode(parts.getOrNull(1) ?: return, Base64.DEFAULT), Charsets.UTF_8)
                } catch (_: Exception) { return }
                main.post { insertText(value) }
            }
        }
    }

    // ---------- CLIQUE SEM EVENTO DE PONTEIRO (roda fora da thread principal) ----------

    private fun clickAt(x: Int, y: Int) {
        try {
            val wins = try { windows.sortedByDescending { it.layer } } catch (_: Exception) { emptyList<AccessibilityWindowInfo>() }
            for (w in wins) {
                if (w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
                val root = w.root ?: continue
                if (tryClickIn(root, x, y)) return
            }
            val active = rootInActiveWindow ?: return
            tryClickIn(active, x, y)
        } catch (_: Exception) { }
    }

    private fun tryClickIn(root: AccessibilityNodeInfo, x: Int, y: Int): Boolean {
        var node: AccessibilityNodeInfo? = deepestAt(root, x, y)
        while (node != null) {
            if (node.isEnabled && node.isClickable) {
                return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            node = node.parent
        }
        return false
    }

    private fun deepestAt(n: AccessibilityNodeInfo, x: Int, y: Int): AccessibilityNodeInfo? {
        if (!n.isVisibleToUser) return null
        val r = Rect()
        n.getBoundsInScreen(r)
        if (!r.contains(x, y)) return null
        for (i in n.childCount - 1 downTo 0) {
            val c = n.getChild(i) ?: continue
            val found = deepestAt(c, x, y)
            if (found != null) return found
        }
        return n
    }

    // ---------- TEXTO ----------

    private fun insertText(value: String) {
        val root = rootInActiveWindow ?: return
        val node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findEditable(root)
        if (node != null) {
            val args = Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    node.text?.toString().orEmpty() + value
                )
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
    }

    private fun findEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isEnabled) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findEditable(child)
            if (found != null) return found
        }
        return null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        try { server?.close() } catch (_: Exception) {}
        server = null
        clickExecutor.shutdownNow()
        container?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        container = null
        cursorView = null
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // View pequena: mover = só mudar translationX/Y (sem onDraw, sem redesenhar a tela).
    private inner class CursorView : View(this@RemoteAccessibilityService) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val arrow = Path()

        init {
            val d = resources.displayMetrics.density
            arrow.apply {
                moveTo(2f * d, 2f * d); lineTo(2f * d, 26f * d); lineTo(8f * d, 20f * d)
                lineTo(14f * d, 31f * d); lineTo(18f * d, 29f * d); lineTo(12f * d, 18f * d)
                lineTo(22f * d, 17f * d); close()
            }
            paint.strokeWidth = 3f * d
            paint.strokeJoin = Paint.Join.ROUND
        }

        fun moveTo(nx: Float, ny: Float) { translationX = nx; translationY = ny }

        override fun onDraw(canvas: Canvas) {
            paint.style = Paint.Style.STROKE; paint.color = Color.BLACK
            canvas.drawPath(arrow, paint)
            paint.style = Paint.Style.FILL; paint.color = Color.WHITE
            canvas.drawPath(arrow, paint)
        }
    }
}

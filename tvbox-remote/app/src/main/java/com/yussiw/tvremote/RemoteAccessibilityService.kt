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
import java.net.ServerSocket
import java.net.Socket

class RemoteAccessibilityService : AccessibilityService() {
    companion object { const val PORT = 45821 }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager
    private var cursorView: CursorView? = null
    @Volatile private var server: ServerSocket? = null
    @Volatile private var running = false
    private var cursorX = 0f
    private var cursorY = 0f
    private var screenW = 1
    private var screenH = 1
    private val speed = 1.8f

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
        if (cursorView != null) return
        val view = CursorView()
        val params = WindowManager.LayoutParams(
            screenW, screenH, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        cursorView = view
        windowManager.addView(view, params)
        view.update(cursorX, cursorY)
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
                // O serviço pode ser parado enquanto espera uma conexão.
            } finally { running = false }
        }.apply { name = "TVMouseServer"; isDaemon = true }.start()
    }

    private fun handleClient(client: Socket) {
        client.use { socket ->
            try {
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
                main.post {
                    cursorX = (cursorX + dx * speed).coerceIn(0f, (screenW - 2).toFloat())
                    cursorY = (cursorY + dy * speed).coerceIn(0f, (screenH - 2).toFloat())
                    cursorView?.update(cursorX, cursorY)
                }
            }
            // Clique via ACTION_CLICK (acessibilidade): NÃO gera MotionEvent,
            // então não aciona o NavBarEventListener que derruba o system_server.
            "CLICK" -> main.post { clickAtCursor() }
            "TEXT" -> {
                val value = try {
                    String(Base64.decode(parts.getOrNull(1) ?: return, Base64.DEFAULT), Charsets.UTF_8)
                } catch (_: Exception) { return }
                main.post { insertText(value) }
            }
        }
    }

    // ---------- CLIQUE SEM EVENTO DE PONTEIRO ----------

    private fun clickAtCursor() {
        val x = cursorX.toInt()
        val y = cursorY.toInt()

        // Percorre as janelas da mais alta (frente) para a mais baixa.
        val wins = try { windows.sortedByDescending { it.layer } } catch (_: Exception) { emptyList<AccessibilityWindowInfo>() }
        for (w in wins) {
            if (w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val root = w.root ?: continue
            if (tryClickIn(root, x, y)) return
        }

        // Fallback: janela ativa.
        val active = rootInActiveWindow ?: return
        tryClickIn(active, x, y)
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
        cursorView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        cursorView = null
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private inner class CursorView : View(this@RemoteAccessibilityService) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var x = 0f
        private var y = 0f
        private val density = resources.displayMetrics.density

        fun update(nx: Float, ny: Float) { x = nx; y = ny; invalidate() }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.save()
            canvas.translate(x, y)
            val d = density
            val arrow = Path().apply {
                moveTo(1f * d, 1f * d); lineTo(1f * d, 25f * d); lineTo(7f * d, 19f * d)
                lineTo(13f * d, 30f * d); lineTo(17f * d, 28f * d); lineTo(11f * d, 17f * d)
                lineTo(21f * d, 16f * d); close()
            }
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 3f * d
            paint.strokeJoin = Paint.Join.ROUND; paint.color = Color.BLACK
            canvas.drawPath(arrow, paint)
            paint.style = Paint.Style.FILL; paint.color = Color.WHITE
            canvas.drawPath(arrow, paint)
            canvas.restore()
        }
    }
}

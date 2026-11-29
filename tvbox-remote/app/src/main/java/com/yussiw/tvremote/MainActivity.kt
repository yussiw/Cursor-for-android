package com.yussiw.tvremote

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.BufferedWriter
import java.net.Socket
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

class MainActivity : Activity() {
    private val bg = Color.rgb(12, 16, 25)
    private val panel = Color.rgb(24, 31, 45)
    private val accent = Color.rgb(93, 157, 255)
    private val muted = Color.rgb(164, 177, 198)
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var socket: Socket? = null
    @Volatile private var writer: BufferedWriter? = null
    private var status: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        showHome()
    }

    private fun showHome() {
        val root = baseColumn()
        root.addView(header("TV MOUSE", "Mouse e teclado pela rede Wi-Fi"))
        root.addView(space(26))
        root.addView(card().apply {
            addView(label("CONTROLE NO CELULAR", 12f, accent, true))
            addView(label("Use a tela do celular como touchpad e envie texto para a TV Box.", 15f, Color.WHITE).apply { setPadding(0, dp(9), 0, dp(16)) })
            addView(actionButton("Usar como controle") { showController() })
        })
        root.addView(space(14))
        root.addView(card().apply {
            addView(label("RECEPTOR NA TV BOX", 12f, accent, true))
            addView(label("Deixe este aplicativo aberto na TV Box para receber os movimentos e mostrar o ponteiro.", 15f, Color.WHITE).apply { setPadding(0, dp(9), 0, dp(16)) })
            addView(actionButton("Configurar esta TV Box") { showReceiver() })
        })
        root.addView(space(18))
        root.addView(label("Os dois aparelhos precisam estar na mesma rede Wi-Fi.", 13f, muted).apply { gravity = Gravity.CENTER })
        install(root)
    }

    private fun showReceiver() {
        val root = baseColumn()
        root.addView(header("RECEPTOR", "Configure a TV Box uma única vez"))
        root.addView(space(20))
        root.addView(card().apply {
            addView(label("1. Ative o serviço de cursor", 17f, Color.WHITE, true))
            addView(label("Abra Acessibilidade nas configurações e ative “TV Mouse cursor”. Isso permite desenhar o ponteiro por cima dos aplicativos e executar cliques.", 14f, muted).apply { setPadding(0, dp(9), 0, dp(15)) })
            addView(actionButton("Abrir Acessibilidade") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        })
        root.addView(space(14))
        root.addView(card().apply {
            addView(label("2. Conecte o celular", 17f, Color.WHITE, true))
            addView(label("Mantenha este serviço ativado. No celular, escolha “Usar como controle” e informe o IP local desta TV Box. A porta é 45821.", 14f, muted).apply { setPadding(0, dp(9), 0, dp(8)) })
            addView(label("Para descobrir o IP: Configurações da TV Box → Rede → Wi-Fi → detalhes da conexão.", 13f, accent))
            addView(label("O receptor só aceita conexões da rede local.", 12f, muted).apply { setPadding(0, dp(12), 0, 0) })
        })
        root.addView(space(18))
        root.addView(actionButton("Voltar") { showHome() })
        install(root)
    }

    private fun showController() {
        closeConnection()
        val root = baseColumn()
        root.addView(header("CONTROLE", "Conecte-se à sua TV Box"))
        root.addView(space(14))
        val connectionCard = card()
        connectionCard.addView(label("IP da TV Box", 14f, Color.WHITE, true))
        val host = EditText(this).apply {
            setSingleLine(true)
            hint = "Ex.: 192.168.1.64"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setTextColor(Color.WHITE); setHintTextColor(muted); textSize = 16f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(Color.rgb(39, 48, 66), 12)
        }
        connectionCard.addView(host, LinearLayout.LayoutParams(-1, dp(50)))
        status = label("Desconectado", 13f, muted).apply { setPadding(0, dp(10), 0, dp(8)) }
        connectionCard.addView(status)
        connectionCard.addView(actionButton("Conectar") {
            val address = host.text.toString().trim()
            if (address.isBlank()) status?.text = "Informe o IP da TV Box."
            else {
                status?.text = "Conectando..."
                io.execute {
                    try {
                        val s = Socket(address, RemoteAccessibilityService.PORT)
                        s.tcpNoDelay = true // envia cada pacote na hora, sem esperar juntar
                        val out = s.getOutputStream().bufferedWriter(Charsets.UTF_8)
                        socket = s; writer = out
                        runOnUiThread { status?.text = "Conectado a $address" }
                    } catch (_: Exception) {
                        runOnUiThread { status?.text = "Falha ao conectar. Confira o IP e se o receptor está ativo." }
                    }
                }
            }
        })
        root.addView(connectionCard)
        root.addView(space(16))
        root.addView(label("TOUCHPAD", 12f, accent, true))
        root.addView(label("Deslize o dedo para mover. Toque uma vez para clicar.", 13f, muted).apply { setPadding(0, dp(5), 0, dp(8)) })
        root.addView(TouchPadView(), LinearLayout.LayoutParams(dp(260), dp(260)).apply { gravity = Gravity.CENTER })
        root.addView(space(14))
        root.addView(label("TECLADO", 12f, accent, true))
        val text = EditText(this).apply {
            hint = "Digite o texto para enviar à TV"
            setTextColor(Color.WHITE); setHintTextColor(muted); textSize = 15f
            minLines = 2; maxLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(Color.rgb(39, 48, 66), 12)
        }
        root.addView(text, LinearLayout.LayoutParams(-1, dp(94)))
        root.addView(space(8))
        root.addView(actionButton("Enviar texto") {
            val value = text.text.toString()
            if (value.isNotEmpty()) {
                val encoded = android.util.Base64.encodeToString(value.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                send("TEXT|$encoded")
                text.text.clear()
            }
        })
        root.addView(space(8))
        root.addView(actionButton("Desconectar e voltar") { closeConnection(); showHome() })
        install(root)
    }

    private fun install(content: LinearLayout) {
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        setContentView(scroll)
    }

    private fun send(command: String) {
        io.execute {
            try {
                synchronized(this) {
                    val out = writer ?: return@execute
                    out.write(command); out.newLine(); out.flush()
                }
            } catch (_: Exception) {
                runOnUiThread { status?.text = "Conexão perdida. Reconecte ao receptor." }
                closeConnection()
            }
        }
    }

    private fun closeConnection() {
        try { writer?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        writer = null; socket = null
    }

    override fun onDestroy() {
        closeConnection()
        io.shutdownNow()
        super.onDestroy()
    }

    private inner class TouchPadView : View(this@MainActivity) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(31, 42, 61) }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat() }
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var lastX = 0f; private var lastY = 0f
        private var downX = 0f; private var downY = 0f
        private var accX = 0f; private var accY = 0f
        private var lastSend = 0L
        private var moved = false

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val radius = width.coerceAtMost(height) / 2f - dp(5)
            canvas.drawCircle(width / 2f, height / 2f, radius, fill)
            canvas.drawCircle(width / 2f, height / 2f, radius, stroke)
            canvas.drawCircle(width / 2f, height / 2f, dp(4).toFloat(), dot)
        }

        private fun flushMove() {
            if (accX != 0f || accY != 0f) {
                // Locale.US: evita "1,5" (vírgula) em celulares em português.
                send(String.format(Locale.US, "MOVE|%.1f|%.1f", accX, accY))
                accX = 0f; accY = 0f
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x; downY = event.y; lastX = event.x; lastY = event.y
                    moved = false; accX = 0f; accY = 0f
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && (abs(event.x - downX) > slop || abs(event.y - downY) > slop)) moved = true
                    if (moved) {
                        accX += event.x - lastX; accY += event.y - lastY
                        // No máximo ~60 envios por segundo, acumulando o movimento entre eles.
                        if (event.eventTime - lastSend >= 16) {
                            flushMove()
                            lastSend = event.eventTime
                        }
                    }
                    lastX = event.x; lastY = event.y
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) flushMove() else send("CLICK")
                    performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> { flushMove(); return true }
            }
            return true
        }

        override fun performClick(): Boolean { super.performClick(); return true }
    }

    private fun baseColumn() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(24), dp(22), dp(28))
        setBackgroundColor(bg)
    }

    private fun header(title: String, subtitle: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(label(title, 25f, Color.WHITE, true))
        addView(label(subtitle, 14f, muted).apply { setPadding(0, dp(5), 0, 0) })
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = rounded(panel, 20)
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun actionButton(value: String, action: () -> Unit) = Button(this).apply {
        text = value; isAllCaps = false; textSize = 15f; setTextColor(Color.WHITE)
        background = rounded(accent, 14)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}

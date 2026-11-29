package com.yussiw.cursor

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {
    private val bg = Color.rgb(12, 15, 23)
    private val panel = Color.rgb(23, 28, 40)
    private val muted = Color.rgb(153, 164, 184)
    private val accent = Color.rgb(104, 154, 255)
    private val prefs by lazy { getSharedPreferences(CursorPrefs.FILE, MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(28))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = TextView(this).apply {
            text = "↖"
            textSize = 31f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(accent, 18)
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(58), dp(58)))
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        heading.addView(text("CURSOR", 12f, accent, true))
        heading.addView(text("Seu mouse, do seu jeito", 21f, Color.WHITE, true))
        header.addView(heading)
        content.addView(header)
        content.addView(space(20))

        val intro = card()
        intro.addView(text("Controle flutuante", 17f, Color.WHITE, true))
        intro.addView(text("Arraste o pequeno controle circular para mover o ponteiro. Solte e toque no círculo para clicar. Fora dele, a tela continua funcionando normalmente.", 14f, muted, false).apply {
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(9), 0, dp(15))
        })
        val access = Button(this).apply {
            text = "Ativar serviço de acessibilidade"
            isAllCaps = false
            textSize = 14f
            setTextColor(Color.WHITE)
            background = rounded(accent, 14)
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        intro.addView(access, LinearLayout.LayoutParams(-1, dp(48)))
        content.addView(intro)
        content.addView(space(16))

        val customization = card()
        customization.addView(text("Personalização", 18f, Color.WHITE, true))
        customization.addView(text("Ajuste a velocidade e a aparência do ponteiro.", 13f, muted, false).apply {
            setPadding(0, dp(5), 0, dp(14))
        })

        addSlider(customization, "Sensibilidade", "Mais lenta", "Mais rápida",
            (prefs.getFloat(CursorPrefs.SENSITIVITY, 2f) * 10).toInt(), 4, 40, "x") { v ->
            prefs.edit().putFloat(CursorPrefs.SENSITIVITY, v / 10f).apply()
            notifyService()
        }
        addSlider(customization, "Tamanho do cursor", "Pequeno", "Grande",
            prefs.getFloat(CursorPrefs.CURSOR_SIZE, 30f).toInt(), 20, 52, " dp") { v ->
            prefs.edit().putFloat(CursorPrefs.CURSOR_SIZE, v.toFloat()).apply()
            notifyService()
        }
        customization.addView(text("Cor do cursor", 14f, Color.WHITE, true).apply {
            setPadding(0, dp(16), 0, dp(9))
        })
        val colors = listOf(
            "Branco" to Color.WHITE,
            "Azul" to Color.rgb(90, 175, 255),
            "Verde" to Color.rgb(100, 230, 170),
            "Amarelo" to Color.rgb(255, 211, 92),
            "Rosa" to Color.rgb(255, 126, 183)
        )
        val colorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val selectedColor = prefs.getInt(CursorPrefs.CURSOR_COLOR, Color.WHITE)
        colors.forEach { (name, color) ->
            val swatch = TextView(this).apply {
                text = if (selectedColor == color) "✓" else ""
                textSize = 17f
                gravity = Gravity.CENTER
                setTextColor(if (color == Color.WHITE || color == Color.YELLOW) Color.BLACK else Color.WHITE)
                background = rounded(color, 50)
                contentDescription = name
                setOnClickListener {
                    prefs.edit().putInt(CursorPrefs.CURSOR_COLOR, color).apply()
                    notifyService()
                    recreate()
                }
            }
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(swatch, LinearLayout.LayoutParams(dp(38), dp(38)))
                addView(text(name, 10f, muted, false).apply { setPadding(0, dp(5), 0, 0) })
            }
            colorRow.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        customization.addView(colorRow)

        customization.addView(space(8))
        addSlider(customization, "Tamanho do controle", "Compacto", "Amplo",
            prefs.getInt(CursorPrefs.PAD_SIZE, 96), 72, 128, " dp") { v ->
            prefs.edit().putInt(CursorPrefs.PAD_SIZE, v).apply()
            notifyService()
        }
        addSlider(customization, "Transparência do controle", "Mais transparente", "Mais visível",
            prefs.getInt(CursorPrefs.PAD_OPACITY, 42), 10, 90, "%") { v ->
            prefs.edit().putInt(CursorPrefs.PAD_OPACITY, v).apply()
            notifyService()
        }
        content.addView(customization)
        content.addView(space(16))

        val note = text("As alterações são aplicadas automaticamente quando o serviço Cursor está ativo.", 12f, muted, false).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(5), dp(12), dp(8))
        }
        content.addView(note)
        setContentView(root)
    }

    private fun addSlider(parent: LinearLayout, title: String, low: String, high: String,
                          current: Int, min: Int, max: Int, suffix: String, save: (Int) -> Unit) {
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(5))
        }
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        line.addView(text(title, 14f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        val value = text("$current$suffix", 13f, accent, true)
        line.addView(value)
        block.addView(line)
        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = (current - min).coerceIn(0, max - min)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val v = min + progress
                    value.text = "$v$suffix"
                    if (fromUser) save(v)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        block.addView(seek)
        val labels = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        labels.addView(text(low, 11f, muted, false), LinearLayout.LayoutParams(0, -2, 1f))
        labels.addView(text(high, 11f, muted, false).apply { gravity = Gravity.END })
        block.addView(labels)
        parent.addView(block)
    }

    private fun notifyService() {
        sendBroadcast(Intent(CursorPrefs.ACTION_CHANGED).setPackage(packageName))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = rounded(panel, 20)
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}

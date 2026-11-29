package com.yussiw.cursor

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        val title = TextView(this).apply {
            text = "Cursor"
            textSize = 28f
            gravity = Gravity.CENTER
        }
        val info = TextView(this).apply {
            text = "Use o pequeno círculo flutuante para mover o cursor. Arraste dentro dele para movimentar; toque nele para clicar. O restante da tela continua recebendo toques normalmente."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }
        val settings = Button(this).apply {
            text = "Ativar acessibilidade"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val help = TextView(this).apply {
            text = "O controle fica no canto inferior direito. O cursor pode ser movido sobre qualquer parte da tela, enquanto os toques fora do círculo continuam funcionando normalmente."
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 0)
        }
        root.addView(title)
        root.addView(info)
        root.addView(settings)
        root.addView(help)
        setContentView(root)
    }
}

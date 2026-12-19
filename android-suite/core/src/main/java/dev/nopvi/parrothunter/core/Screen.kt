package dev.nopvi.parrothunter.core

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import java.util.concurrent.Executors

open class Screen : Activity() {
    protected lateinit var body: LinearLayout
    protected lateinit var output: TextView
    private val worker = Executors.newSingleThreadExecutor()
    protected val accent = Color.rgb(35, 224, 210)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(6, 15, 22)
        window.navigationBarColor = Color.rgb(6, 15, 22)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.rgb(6, 15, 22)); isFillViewport = true }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 44, 24, 32) }
        output = TextView(this).apply { setTextColor(Color.LTGRAY); textSize = 13f; setTextIsSelectable(true); typeface = android.graphics.Typeface.MONOSPACE }
        scroll.addView(body)
        setContentView(scroll)
    }
    protected fun heading(text: String) {
        body.addView(TextView(this).apply { this.text = text; setTextColor(accent); textSize = 26f; setPadding(0, 12, 0, 18) })
    }
    protected fun note(text: String): TextView = TextView(this).apply {
        this.text = text; setTextColor(Color.LTGRAY); textSize = 14f; setPadding(0, 8, 0, 12); body.addView(this)
    }
    protected fun field(hint: String, value: String = ""): EditText = EditText(this).apply {
        this.hint = hint; setText(value); setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); isSingleLine = true
        body.addView(this)
    }
    protected fun button(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label; isAllCaps = false; setOnClickListener { action() }; body.addView(this)
    }
    protected fun showOutput() { if (output.parent == null) body.addView(output) }
    protected fun confirm(message: String, action: () -> Unit) {
        AlertDialog.Builder(this).setTitle("Confirm action").setMessage(message)
            .setNegativeButton("Cancel", null).setPositiveButton("Continue") { _, _ -> action() }.show()
    }
    protected fun task(label: String, action: () -> String) {
        output.text = "$label…"
        worker.submit {
            val result = runCatching(action).getOrElse { "Error: ${it.message}" }
            runOnUiThread { if (!isDestroyed) output.text = result }
        }
    }
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}

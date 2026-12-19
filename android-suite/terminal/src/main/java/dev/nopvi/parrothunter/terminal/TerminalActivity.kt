package dev.nopvi.parrothunter.terminal

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.termux.view.TerminalView
import java.util.concurrent.Executors

class TerminalActivity : Activity() {
    private lateinit var terminal: ParrotSession
    private lateinit var status: TextView
    private val worker = Executors.newSingleThreadExecutor()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        terminal = ParrotSession(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(android.graphics.Color.rgb(6, 15, 22)) }
        status = TextView(this).apply { text = "Starting terminal…"; setTextColor(0xff23e0d2.toInt()); setPadding(16, 10, 16, 10) }
        val view = TerminalView(this, null).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) }
        val close = Button(this).apply { text = "Close terminal"; setOnClickListener { finish() } }
        root.addView(status); root.addView(view); root.addView(close); setContentView(root)
        terminal.attach(view)
        terminal.start { message -> runOnUiThread { status.text = message } }
    }
    override fun onDestroy() { terminal.close(); worker.shutdownNow(); super.onDestroy() }
}

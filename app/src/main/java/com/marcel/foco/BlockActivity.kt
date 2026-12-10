package com.marcel.foco

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView

/** Pantalla que aparece cuando intentas abrir una app bloqueada. */
class BlockActivity : Activity() {

    private val store by lazy { Store(this) }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var timer: TextView
    private lateinit var appName: TextView
    private lateinit var quote: TextView
    private lateinit var attempts: TextView

    private val tick = object : Runnable {
        override fun run() {
            store.settle()
            val left = store.blockRemainingMs()
            if (left <= 0L) {
                finish()
                return
            }
            timer.text = Store.format(left)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_block)
        timer = findViewById(R.id.block_timer)
        appName = findViewById(R.id.block_app)
        quote = findViewById(R.id.block_quote)
        attempts = findViewById(R.id.block_attempts)
        findViewById<Button>(R.id.block_home).setOnClickListener { goHome() }
        findViewById<Button>(R.id.block_open).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }
        showApp(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        showApp(intent)
    }

    private fun showApp(intent: Intent?) {
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE)
        val label = try {
            if (pkg == null) null
            else packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
        appName.text = if (label != null) getString(R.string.block_app, label) else ""
        quote.text = resources.getStringArray(R.array.quotes).random()
        attempts.text = getString(R.string.block_attempts, store.attempts)
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        goHome()
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "package"
    }
}

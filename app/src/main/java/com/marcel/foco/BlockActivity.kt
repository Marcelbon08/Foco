package com.marcel.foco

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView

/**
 * Ventanita que aparece al abrir una app bloqueada.
 * Muestra el tiempo que falta y te lleva a Foco (sola tras unos segundos).
 */
class BlockActivity : Activity() {

    private val store by lazy { Store(this) }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var timer: TextView
    private lateinit var appName: TextView
    private lateinit var icon: ImageView
    private lateinit var quote: TextView
    private lateinit var attempts: TextView
    private lateinit var redirect: TextView
    private var redirectAt = 0L

    private val tick = object : Runnable {
        override fun run() {
            store.settle()
            val left = store.blockRemainingMs()
            if (left <= 0L) {
                finish()
                return
            }
            timer.text = Store.format(left)

            val secs = ((redirectAt - SystemClock.elapsedRealtime() + 999) / 1000).toInt()
            if (secs <= 0) {
                openFoco()
                return
            }
            redirect.text = getString(R.string.block_redirect, secs)
            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_block)
        setFinishOnTouchOutside(false)
        timer = findViewById(R.id.block_timer)
        appName = findViewById(R.id.block_app)
        icon = findViewById(R.id.block_icon)
        quote = findViewById(R.id.block_quote)
        attempts = findViewById(R.id.block_attempts)
        redirect = findViewById(R.id.block_redirect)
        findViewById<Button>(R.id.block_open).setOnClickListener { openFoco() }
        findViewById<Button>(R.id.block_home).setOnClickListener { goHome() }
        showApp(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        showApp(intent)
    }

    private fun showApp(intent: Intent?) {
        redirectAt = SystemClock.elapsedRealtime() + REDIRECT_MS
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE)
        try {
            if (pkg != null) {
                val info = packageManager.getApplicationInfo(pkg, 0)
                appName.text = getString(R.string.block_app, packageManager.getApplicationLabel(info))
                icon.setImageDrawable(packageManager.getApplicationIcon(info))
            } else {
                appName.setText(R.string.block_title)
                icon.setImageResource(R.mipmap.ic_launcher)
            }
        } catch (e: PackageManager.NameNotFoundException) {
            appName.setText(R.string.block_title)
            icon.setImageResource(R.mipmap.ic_launcher)
        }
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

    private fun openFoco() {
        handler.removeCallbacks(tick)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        finish()
    }

    private fun goHome() {
        handler.removeCallbacks(tick)
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "package"
        private const val REDIRECT_MS = 4000L
    }
}

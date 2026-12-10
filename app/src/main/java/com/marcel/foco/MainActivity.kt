package com.marcel.foco

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val store by lazy { Store(this) }
    private val handler = Handler(Looper.getMainLooper())
    private val selected = mutableSetOf<String>()

    private lateinit var permissionCard: View
    private lateinit var setupGroup: View
    private lateinit var sessionGroup: View
    private lateinit var countdown: TextView
    private lateinit var sessionNote: TextView
    private lateinit var stopButton: Button
    private lateinit var minutesLabel: TextView
    private lateinit var minutesBar: SeekBar
    private lateinit var strictBox: CheckBox
    private lateinit var settingsBox: CheckBox
    private lateinit var appList: LinearLayout

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        permissionCard = findViewById(R.id.permission_card)
        setupGroup = findViewById(R.id.setup_group)
        sessionGroup = findViewById(R.id.session_group)
        countdown = findViewById(R.id.countdown)
        sessionNote = findViewById(R.id.session_note)
        stopButton = findViewById(R.id.stop_button)
        minutesLabel = findViewById(R.id.minutes_label)
        minutesBar = findViewById(R.id.minutes_bar)
        strictBox = findViewById(R.id.strict_box)
        settingsBox = findViewById(R.id.settings_box)
        appList = findViewById(R.id.app_list)

        selected.addAll(store.blockedApps)

        findViewById<Button>(R.id.permission_button).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        // De 5 a 180 minutos, en pasos de 5
        minutesBar.max = 35
        minutesBar.progress = (store.lastMinutes / 5 - 1).coerceIn(0, 35)
        updateMinutesLabel()
        minutesBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) = updateMinutesLabel()
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })

        strictBox.isChecked = store.strict
        settingsBox.isChecked = store.blockSettings
        settingsBox.isEnabled = strictBox.isChecked
        strictBox.setOnCheckedChangeListener { _, checked -> settingsBox.isEnabled = checked }

        findViewById<Button>(R.id.start_button).setOnClickListener { onStartClicked() }
        stopButton.setOnClickListener {
            store.sessionEnd = 0L
            refresh()
        }

        loadApps()
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private fun minutes(): Int = (minutesBar.progress + 1) * 5

    private fun updateMinutesLabel() {
        val m = minutes()
        minutesLabel.text = if (m >= 60) {
            getString(R.string.minutes_hours, m / 60, m % 60)
        } else {
            getString(R.string.minutes_only, m)
        }
    }

    private fun loadApps() {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val size = (32 * resources.displayMetrics.density).toInt()
        val pad = (12 * resources.displayMetrics.density).toInt()

        val apps = pm.queryIntentActivities(launcher, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }

        appList.removeAllViews()
        for (info in apps) {
            val pkg = info.activityInfo.packageName
            val box = CheckBox(this)
            box.text = info.loadLabel(pm)
            box.textSize = 16f
            box.compoundDrawablePadding = pad
            box.setPadding(pad, pad / 2, 0, pad / 2)
            val icon = info.loadIcon(pm)
            icon.setBounds(0, 0, size, size)
            box.setCompoundDrawablesRelative(icon, null, null, null)
            box.isChecked = pkg in selected
            box.setOnCheckedChangeListener { _, checked ->
                if (checked) selected.add(pkg) else selected.remove(pkg)
            }
            appList.addView(box)
        }
    }

    private fun onStartClicked() {
        if (!isServiceEnabled()) {
            Toast.makeText(this, R.string.need_permission, Toast.LENGTH_LONG).show()
            return
        }
        if (selected.isEmpty()) {
            Toast.makeText(this, R.string.need_apps, Toast.LENGTH_LONG).show()
            return
        }
        if (strictBox.isChecked) {
            AlertDialog.Builder(this)
                .setTitle(R.string.confirm_title)
                .setMessage(getString(R.string.confirm_message, minutesLabel.text))
                .setPositiveButton(R.string.confirm_yes) { _, _ -> startSession() }
                .setNegativeButton(R.string.confirm_no, null)
                .show()
        } else {
            startSession()
        }
    }

    private fun startSession() {
        val m = minutes()
        store.blockedApps = selected.toSet()
        store.strict = strictBox.isChecked
        store.blockSettings = strictBox.isChecked && settingsBox.isChecked
        store.lastMinutes = m
        store.sessionEnd = System.currentTimeMillis() + m * 60_000L
        refresh()
    }

    private fun refresh() {
        permissionCard.visibility = if (isServiceEnabled()) View.GONE else View.VISIBLE
        val left = store.remainingMs()
        if (left > 0L) {
            setupGroup.visibility = View.GONE
            sessionGroup.visibility = View.VISIBLE
            countdown.text = Store.format(left)
            stopButton.visibility = if (store.strict) View.GONE else View.VISIBLE
            sessionNote.setText(if (store.strict) R.string.session_strict else R.string.session_normal)
        } else {
            setupGroup.visibility = View.VISIBLE
            sessionGroup.visibility = View.GONE
        }
    }

    private fun isServiceEnabled(): Boolean {
        val expected = ComponentName(this, BlockerService::class.java)
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
    }
}

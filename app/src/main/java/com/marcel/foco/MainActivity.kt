package com.marcel.foco

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private class AppRow(val pkg: String, val label: String, val box: CheckBox)

    private val store by lazy { Store(this) }
    private val handler = Handler(Looper.getMainLooper())
    private val selected = mutableSetOf<String>()
    private val rows = mutableListOf<AppRow>()

    private lateinit var permissionCard: View
    private lateinit var setupGroup: View
    private lateinit var sessionGroup: View
    private lateinit var sessionTitle: TextView
    private lateinit var countdown: TextView
    private lateinit var sessionNote: TextView
    private lateinit var stopButton: Button
    private lateinit var emergencyButton: Button
    private lateinit var pauseButton: Button
    private lateinit var resumeButton: Button
    private lateinit var weekChart: TextView
    private lateinit var hoursPicker: NumberPicker
    private lateinit var minutesPicker: NumberPicker
    private lateinit var strictBox: CheckBox
    private lateinit var settingsBox: CheckBox
    private lateinit var appList: LinearLayout
    private lateinit var selectedCount: TextView
    private lateinit var scheduleList: LinearLayout
    private lateinit var statToday: TextView
    private lateinit var statStreak: TextView
    private lateinit var statTotal: TextView

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(if (useDarkTheme()) R.style.Theme_Foco_Dark else R.style.Theme_Foco)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val themeButton = findViewById<Button>(R.id.theme_button)
        themeButton.text = resources.getStringArray(R.array.theme_names)[store.themeMode.coerceIn(0, 2)]
        themeButton.setOnClickListener {
            store.themeMode = (store.themeMode + 1) % 3
            recreate()
        }

        permissionCard = findViewById(R.id.permission_card)
        setupGroup = findViewById(R.id.setup_group)
        sessionGroup = findViewById(R.id.session_group)
        sessionTitle = findViewById(R.id.session_title)
        countdown = findViewById(R.id.countdown)
        sessionNote = findViewById(R.id.session_note)
        stopButton = findViewById(R.id.stop_button)
        emergencyButton = findViewById(R.id.emergency_button)
        pauseButton = findViewById(R.id.pause_button)
        resumeButton = findViewById(R.id.resume_button)
        weekChart = findViewById(R.id.week_chart)
        hoursPicker = findViewById(R.id.hours_picker)
        minutesPicker = findViewById(R.id.minutes_picker)
        strictBox = findViewById(R.id.strict_box)
        settingsBox = findViewById(R.id.settings_box)
        appList = findViewById(R.id.app_list)
        selectedCount = findViewById(R.id.selected_count)
        scheduleList = findViewById(R.id.schedule_list)
        statToday = findViewById(R.id.stat_today)
        statStreak = findViewById(R.id.stat_streak)
        statTotal = findViewById(R.id.stat_total)

        selected.addAll(store.blockedApps)

        findViewById<Button>(R.id.permission_button).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        // Duración: de 0 a 12 horas + minutos de 5 en 5
        hoursPicker.minValue = 0
        hoursPicker.maxValue = MAX_HOURS
        minutesPicker.minValue = 0
        minutesPicker.maxValue = 11
        minutesPicker.displayedValues = Array(12) { "%02d".format(it * 5) }
        val last = store.lastMinutes
        hoursPicker.value = (last / 60).coerceIn(0, MAX_HOURS)
        minutesPicker.value = ((last % 60) / 5).coerceIn(0, 11)

        // Atajos de duración
        mapOf(
            R.id.preset_25 to 25,
            R.id.preset_60 to 60,
            R.id.preset_120 to 120,
            R.id.preset_240 to 240,
        ).forEach { (id, minutes) ->
            findViewById<Button>(id).setOnClickListener {
                hoursPicker.value = minutes / 60
                minutesPicker.value = (minutes % 60) / 5
            }
        }

        strictBox.isChecked = store.strict
        settingsBox.isChecked = store.blockSettings
        settingsBox.isEnabled = strictBox.isChecked
        strictBox.setOnCheckedChangeListener { _, checked -> settingsBox.isEnabled = checked }

        findViewById<Button>(R.id.start_button).setOnClickListener { onStartClicked() }
        stopButton.setOnClickListener {
            store.stopNow()
            refresh()
        }
        emergencyButton.setOnClickListener { askEmergency() }
        pauseButton.setOnClickListener { askPause() }
        resumeButton.setOnClickListener {
            store.resume()
            refresh()
        }

        findViewById<Button>(R.id.add_schedule).setOnClickListener { addSchedule() }
        findViewById<Button>(R.id.select_social).setOnClickListener { selectSocial() }
        findViewById<EditText>(R.id.search).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = filterApps(s?.toString().orEmpty())
        })

        loadApps()
        renderSchedules()
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private fun useDarkTheme(): Boolean = when (store.themeMode) {
        1 -> false
        2 -> true
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun themeColor(attr: Int): Int {
        val a = theme.obtainStyledAttributes(intArrayOf(attr))
        val color = a.getColor(0, 0)
        a.recycle()
        return color
    }

    private fun minutes(): Int = hoursPicker.value * 60 + minutesPicker.value * 5

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_LONG).show()

    // ---------- Apps ----------

    private fun loadApps() {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val size = (32 * resources.displayMetrics.density).toInt()
        val pad = (12 * resources.displayMetrics.density).toInt()

        val apps = pm.queryIntentActivities(launcher, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { it to it.loadLabel(pm).toString() }
            // Primero las que ya tenías marcadas, luego por orden alfabético
            .sortedWith(
                compareBy<Pair<android.content.pm.ResolveInfo, String>>(
                    { it.first.activityInfo.packageName !in selected },
                    { it.second.lowercase() }
                )
            )

        appList.removeAllViews()
        rows.clear()
        for ((info, label) in apps) {
            val pkg = info.activityInfo.packageName
            val box = CheckBox(this)
            box.text = label
            box.textSize = 16f
            box.compoundDrawablePadding = pad
            box.setPadding(pad, pad / 2, 0, pad / 2)
            val icon = info.loadIcon(pm)
            icon.setBounds(0, 0, size, size)
            box.setCompoundDrawablesRelative(icon, null, null, null)
            box.isChecked = pkg in selected
            box.setOnCheckedChangeListener { _, checked ->
                if (checked) selected.add(pkg) else selected.remove(pkg)
                store.blockedApps = selected.toSet()
                updateSelectedCount()
            }
            appList.addView(box)
            rows.add(AppRow(pkg, label.lowercase(), box))
        }
        updateSelectedCount()
    }

    private fun filterApps(query: String) {
        val q = query.trim().lowercase()
        for (row in rows) {
            row.box.visibility = if (q.isEmpty() || q in row.label) View.VISIBLE else View.GONE
        }
    }

    private fun selectSocial() {
        var n = 0
        for (row in rows) {
            if (row.pkg in SOCIAL_APPS && !row.box.isChecked) {
                row.box.isChecked = true
                n++
            }
        }
        Toast.makeText(this, getString(R.string.social_added, n), Toast.LENGTH_SHORT).show()
    }

    private fun updateSelectedCount() {
        selectedCount.text = getString(R.string.selected_count, selected.size)
    }

    // ---------- Horarios ----------

    private fun renderSchedules() {
        scheduleList.removeAllViews()
        val list = store.schedules
        if (list.isEmpty()) {
            val empty = TextView(this)
            empty.setText(R.string.no_schedules)
            empty.setTextColor(themeColor(R.attr.fcMuted))
            empty.textSize = 15f
            scheduleList.addView(empty)
            return
        }
        val dayLetters = resources.getStringArray(R.array.day_letters)
        for (s in list) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL

            val text = TextView(this)
            val days = (0..6).filter { s.hasDay(it) }.joinToString(" ") { dayLetters[it] }
            text.text = getString(
                R.string.schedule_row,
                Store.formatClock(s.start),
                Store.formatClock(s.end),
                days
            )
            text.textSize = 16f
            text.setTextColor(themeColor(R.attr.fcInk))
            row.addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val delete = Button(this, null, android.R.attr.borderlessButtonStyle)
            delete.setText(R.string.delete)
            delete.setOnClickListener {
                store.schedules = store.schedules.filter { it.id != s.id }
                renderSchedules()
            }
            row.addView(delete)
            scheduleList.addView(row)
        }
    }

    private fun addSchedule() {
        val startDialog = TimePickerDialog(this, { _, h1, m1 ->
            val endDialog = TimePickerDialog(this, { _, h2, m2 ->
                val start = h1 * 60 + m1
                val end = h2 * 60 + m2
                if (start == end) {
                    toast(R.string.schedule_same_time)
                } else {
                    askDays(start, end)
                }
            }, (h1 + 2) % 24, m1, true)
            endDialog.setTitle(R.string.schedule_end)
            endDialog.show()
        }, 17, 0, true)
        startDialog.setTitle(R.string.schedule_start)
        startDialog.show()
    }

    private fun askDays(start: Int, end: Int) {
        val names = resources.getStringArray(R.array.day_names)
        val checked = BooleanArray(7) { it < 5 } // de lunes a viernes por defecto
        AlertDialog.Builder(this)
            .setTitle(R.string.schedule_days)
            .setMultiChoiceItems(names, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton(R.string.save) { _, _ ->
                var mask = 0
                checked.forEachIndexed { i, c -> if (c) mask = mask or (1 shl i) }
                if (mask == 0) {
                    toast(R.string.schedule_no_days)
                } else {
                    store.schedules = store.schedules + Schedule(System.currentTimeMillis(), mask, start, end)
                    renderSchedules()
                    if (!isServiceEnabled()) toast(R.string.need_permission)
                    refresh()
                }
            }
            .setNegativeButton(R.string.confirm_no, null)
            .show()
    }

    // ---------- Sesión ----------

    private fun onStartClicked() {
        if (!isServiceEnabled()) {
            toast(R.string.need_permission)
            return
        }
        if (selected.isEmpty()) {
            toast(R.string.need_apps)
            return
        }
        val m = minutes()
        if (m <= 0) {
            toast(R.string.need_time)
            return
        }
        if (strictBox.isChecked) {
            AlertDialog.Builder(this)
                .setTitle(R.string.confirm_title)
                .setMessage(getString(R.string.confirm_message, Store.formatMinutes(m)))
                .setPositiveButton(R.string.confirm_yes) { _, _ -> startSession(m) }
                .setNegativeButton(R.string.confirm_no, null)
                .show()
        } else {
            startSession(m)
        }
    }

    private fun startSession(m: Int) {
        store.blockedApps = selected.toSet()
        store.strict = strictBox.isChecked
        store.blockSettings = strictBox.isChecked && settingsBox.isChecked
        store.lastMinutes = m
        store.startSession(m)
        refresh()
    }

    private fun askPause() {
        if (!store.canPause()) {
            toast(R.string.pause_none)
            return
        }
        val minutes = intArrayOf(10, 15, 30, 45, 60)
        AlertDialog.Builder(this)
            .setTitle(R.string.pause_title)
            .setMessage(getString(R.string.pause_message, store.pausesLeft()))
            .setItems(resources.getStringArray(R.array.pause_options)) { _, which ->
                store.pause(minutes[which])
                refresh()
            }
            .setNegativeButton(R.string.confirm_no, null)
            .show()
    }

    private fun renderWeek() {
        val week = store.lastWeek()
        val max = maxOf(60, week.maxOf { it.second })
        val letters = resources.getStringArray(R.array.day_letters)
        weekChart.text = week.joinToString("\n") { (cal, minutes) ->
            val bar = "█".repeat(minutes * 12 / max).ifEmpty { if (minutes > 0) "▏" else "·" }
            "${letters[Schedule.dayIndex(cal)]} $bar ${Store.formatMinutes(minutes)}"
        }
    }

    private fun askEmergency() {
        val phrase = getString(R.string.emergency_phrase)
        val input = EditText(this)
        input.hint = phrase
        val pad = (20 * resources.displayMetrics.density).toInt()
        val frame = FrameLayout(this)
        frame.setPadding(pad, pad / 2, pad, 0)
        frame.addView(input)

        AlertDialog.Builder(this)
            .setTitle(R.string.emergency_title)
            .setMessage(getString(R.string.emergency_message, phrase))
            .setView(frame)
            .setPositiveButton(R.string.emergency_unlock) { _, _ ->
                if (input.text.toString().trim().equals(phrase, ignoreCase = true)) {
                    store.emergencyUnlock()
                    refresh()
                } else {
                    toast(R.string.emergency_wrong)
                }
            }
            .setNegativeButton(R.string.confirm_no, null)
            .show()
    }

    private fun refresh() {
        store.settle()
        permissionCard.visibility = if (isServiceEnabled()) View.GONE else View.VISIBLE

        statToday.text = Store.formatMinutes(store.todayMinutes())
        val streak = store.streak()
        statStreak.text = resources.getQuantityString(R.plurals.days, streak, streak)
        statTotal.text = Store.formatMinutes(store.totalMinutes())
        renderWeek()

        val left = store.blockRemainingMs()
        if (left > 0L) {
            val bySchedule = store.scheduleEnd() > 0L
            val strictNow = store.isStrictNow()
            setupGroup.visibility = View.GONE
            sessionGroup.visibility = View.VISIBLE
            val paused = store.isPaused()
            val manualActive = store.manualRemainingMs() > 0L
            sessionTitle.setText(
                when {
                    paused -> R.string.session_paused
                    bySchedule -> R.string.session_schedule
                    else -> R.string.session_title
                }
            )
            countdown.text = Store.format(left)
            sessionNote.text = if (paused) {
                getString(R.string.paused_note, Store.format(store.pauseRemainingMs()))
            } else {
                getString(
                    if (strictNow) R.string.session_strict else R.string.session_normal,
                    store.attempts
                )
            }
            pauseButton.visibility = if (manualActive && !paused) View.VISIBLE else View.GONE
            resumeButton.visibility = if (paused) View.VISIBLE else View.GONE
            stopButton.visibility = if (strictNow || paused) View.GONE else View.VISIBLE
            emergencyButton.visibility = if (strictNow) View.VISIBLE else View.GONE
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

    companion object {
        private const val MAX_HOURS = 12

        private val SOCIAL_APPS = setOf(
            "com.zhiliaoapp.musically",      // TikTok
            "com.ss.android.ugc.trill",      // TikTok (otras regiones)
            "com.instagram.android",
            "com.instagram.barcelona",       // Threads
            "com.google.android.youtube",
            "com.twitter.android",           // X
            "com.snapchat.android",
            "com.facebook.katana",
            "com.reddit.frontpage",
            "com.discord",
            "tv.twitch.android.app",
            "com.pinterest",
            "com.bereal.ft",
        )
    }
}

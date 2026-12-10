package com.marcel.foco

import android.content.Context

/** Guarda la configuración y la sesión actual (sobrevive a cerrar la app y a reiniciar). */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("foco", Context.MODE_PRIVATE)

    var blockedApps: Set<String>
        get() = prefs.getStringSet("apps", emptySet())!!.toSet()
        set(value) = prefs.edit().putStringSet("apps", value).apply()

    var sessionEnd: Long
        get() = prefs.getLong("end", 0L)
        set(value) = prefs.edit().putLong("end", value).apply()

    var strict: Boolean
        get() = prefs.getBoolean("strict", true)
        set(value) = prefs.edit().putBoolean("strict", value).apply()

    var blockSettings: Boolean
        get() = prefs.getBoolean("blockSettings", false)
        set(value) = prefs.edit().putBoolean("blockSettings", value).apply()

    var lastMinutes: Int
        get() = prefs.getInt("minutes", 25)
        set(value) = prefs.edit().putInt("minutes", value).apply()

    fun remainingMs(): Long = (sessionEnd - System.currentTimeMillis()).coerceAtLeast(0L)

    fun isActive(): Boolean = remainingMs() > 0L

    companion object {
        fun format(ms: Long): String {
            val total = (ms + 999) / 1000
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        }
    }
}

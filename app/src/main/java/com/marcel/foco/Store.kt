package com.marcel.foco

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Horario automático: días (bit 0 = lunes … bit 6 = domingo) y minutos desde medianoche. */
data class Schedule(val id: Long, val days: Int, val start: Int, val end: Int) {

    fun encode(): String = "$id|$days|$start|$end"

    fun hasDay(day: Int): Boolean = days and (1 shl day) != 0

    /** Si el horario está activo ahora, devuelve cuándo acaba (ms). Si no, null. */
    fun activeEnd(now: Calendar): Long? {
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val today = dayIndex(now)
        val yesterday = (today + 6) % 7
        if (start < end) {
            if (hasDay(today) && minute >= start && minute < end) return at(now, 0, end)
        } else if (start > end) {
            // Cruza la medianoche (p. ej. 22:00 – 07:00)
            if (hasDay(today) && minute >= start) return at(now, 1, end)
            if (hasDay(yesterday) && minute < end) return at(now, 0, end)
        }
        return null
    }

    companion object {
        fun decode(s: String): Schedule? {
            val p = s.split('|')
            if (p.size != 4) return null
            return try {
                Schedule(p[0].toLong(), p[1].toInt(), p[2].toInt(), p[3].toInt())
            } catch (e: NumberFormatException) {
                null
            }
        }

        /** Lunes = 0 … domingo = 6 */
        fun dayIndex(cal: Calendar): Int = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

        private fun at(now: Calendar, addDays: Int, minuteOfDay: Int): Long {
            val c = now.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, addDays)
            c.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            c.set(Calendar.MINUTE, minuteOfDay % 60)
            c.set(Calendar.SECOND, 0)
            c.set(Calendar.MILLISECOND, 0)
            return c.timeInMillis
        }
    }
}

/** Guarda la configuración, la sesión actual y las estadísticas. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("foco", Context.MODE_PRIVATE)

    // ---------- Configuración ----------

    var blockedApps: Set<String>
        get() = prefs.getStringSet("apps", emptySet())!!.toSet()
        set(value) = prefs.edit().putStringSet("apps", value).apply()

    var strict: Boolean
        get() = prefs.getBoolean("strict", true)
        set(value) = prefs.edit().putBoolean("strict", value).apply()

    var blockSettings: Boolean
        get() = prefs.getBoolean("blockSettings", false)
        set(value) = prefs.edit().putBoolean("blockSettings", value).apply()

    /** 0 = como el sistema, 1 = claro, 2 = negro */
    var themeMode: Int
        get() = prefs.getInt("theme", 0)
        set(value) = prefs.edit().putInt("theme", value).apply()

    var lastMinutes: Int
        get() = prefs.getInt("minutes", 60)
        set(value) = prefs.edit().putInt("minutes", value).apply()

    var schedules: List<Schedule>
        get() = prefs.getStringSet("schedules", emptySet())!!
            .mapNotNull { Schedule.decode(it) }
            .sortedBy { it.start }
        set(value) = prefs.edit().putStringSet("schedules", value.map { it.encode() }.toSet()).apply()

    // ---------- Sesión manual ----------

    var sessionStart: Long
        get() = prefs.getLong("start", 0L)
        set(value) = prefs.edit().putLong("start", value).apply()

    var sessionEnd: Long
        get() = prefs.getLong("end", 0L)
        set(value) = prefs.edit().putLong("end", value).apply()

    var attempts: Int
        get() = prefs.getInt("attempts", 0)
        set(value) = prefs.edit().putInt("attempts", value).apply()

    private var scheduleSkipUntil: Long
        get() = prefs.getLong("skipUntil", 0L)
        set(value) = prefs.edit().putLong("skipUntil", value).apply()

    fun startSession(minutes: Int) {
        val now = System.currentTimeMillis()
        sessionStart = now
        sessionEnd = now + minutes * 60_000L
        attempts = 0
    }

    fun manualRemainingMs(): Long = (sessionEnd - System.currentTimeMillis()).coerceAtLeast(0L)

    /** Fin del horario automático activo ahora mismo, o 0 si no hay ninguno. */
    fun scheduleEnd(): Long {
        val now = System.currentTimeMillis()
        if (now < scheduleSkipUntil) return 0L
        val cal = Calendar.getInstance()
        return schedules.mapNotNull { it.activeEnd(cal) }.maxOrNull() ?: 0L
    }

    fun blockRemainingMs(): Long {
        val now = System.currentTimeMillis()
        val end = maxOf(sessionEnd, scheduleEnd())
        return (end - now).coerceAtLeast(0L)
    }

    fun isBlocking(): Boolean = blockRemainingMs() > 0L

    /** Los horarios siempre son estrictos; las sesiones manuales, solo si lo elegiste. */
    fun isStrictNow(): Boolean = scheduleEnd() > 0L || (manualRemainingMs() > 0L && strict)

    fun blocksSettingsNow(): Boolean = isStrictNow() && blockSettings

    /** Si la sesión ya acabó, suma el tiempo a las estadísticas. */
    fun settle() {
        val end = sessionEnd
        if (end > 0L && System.currentTimeMillis() >= end) {
            credit(sessionStart, end)
            sessionEnd = 0L
        }
    }

    /** Parar ahora (modo normal). Cuenta el tiempo estudiado hasta ahora. */
    fun stopNow() {
        if (sessionEnd > 0L) credit(sessionStart, System.currentTimeMillis())
        sessionEnd = 0L
    }

    /** Desbloqueo de emergencia: para la sesión y salta el horario actual. */
    fun emergencyUnlock() {
        stopNow()
        val se = scheduleEnd()
        if (se > 0L) scheduleSkipUntil = se
        prefs.edit().putInt("emergencies", prefs.getInt("emergencies", 0) + 1).apply()
    }

    // ---------- Estadísticas ----------

    private fun credit(start: Long, end: Long) {
        if (start <= 0L || end <= start) return
        val minutes = ((end - start) / 60_000L).toInt()
        if (minutes <= 0) return
        val key = "day_" + dayKey(end)
        prefs.edit()
            .putInt(key, prefs.getInt(key, 0) + minutes)
            .putInt("total", prefs.getInt("total", 0) + minutes)
            .putInt("sessions", prefs.getInt("sessions", 0) + 1)
            .apply()
    }

    private fun minutesOn(cal: Calendar): Int = prefs.getInt("day_" + dayKey(cal.timeInMillis), 0)

    fun todayMinutes(): Int = minutesOn(Calendar.getInstance())

    fun totalMinutes(): Int = prefs.getInt("total", 0)

    fun sessionsCount(): Int = prefs.getInt("sessions", 0)

    /** Días seguidos estudiando (hoy cuenta si ya has estudiado; si no, desde ayer). */
    fun streak(): Int {
        val cal = Calendar.getInstance()
        if (minutesOn(cal) == 0) cal.add(Calendar.DAY_OF_YEAR, -1)
        var n = 0
        while (n < 3650 && minutesOn(cal) > 0) {
            n++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return n
    }

    companion object {
        private fun dayKey(ms: Long): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

        fun format(ms: Long): String {
            val total = (ms + 999) / 1000
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        }

        fun formatMinutes(minutes: Int): String = when {
            minutes < 60 -> "$minutes min"
            minutes % 60 == 0 -> "${minutes / 60} h"
            else -> "${minutes / 60} h ${minutes % 60} min"
        }

        fun formatClock(minuteOfDay: Int): String =
            "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)
    }
}

package com.tourisain.timefan

import android.content.Context
import android.content.SharedPreferences
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.max

data class FocusDay(val seconds: Long, val sessions: Int)

data class YearSummary(
    val seconds: Long,
    val sessions: Int,
    val activeDays: Int,
)

data class WeekSummary(
    val seconds: Long,
    val sessions: Int,
    val streak: Int,
)

data class Milestone(
    val id: String,
    val seal: String,
    val title: String,
    val detail: String,
)

/**
 * A quiet, local-only ledger. There are no points, currencies or pop-ups: only
 * days, streaks and a handful of ink seals that are revealed in the annual ring.
 */
object AchievementStore {
    private const val PREFS = "timefan_achievements"
    private const val KEY_TOTAL_SECONDS = "total_seconds"
    private const val KEY_TOTAL_SESSIONS = "total_sessions"
    private const val KEY_STREAK = "current_streak"
    private const val KEY_LONGEST = "longest_streak"
    private const val KEY_LAST_DAY = "last_day"
    private const val KEY_DAYS = "days"
    private const val KEY_UNLOCKS = "unlocks"

    private val dayFormat = DateTimeFormatter.BASIC_ISO_DATE
    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private var initialized = false

    private val days = LinkedHashMap<String, FocusDay>()
    private val unlockTimes = LinkedHashMap<String, Long>()
    private var pendingPulse = 0

    var totalSeconds: Long = 0L
        private set
    var totalSessions: Int = 0
        private set
    var currentStreak: Int = 0
        private set
    var longestStreak: Int = 0
        private set
    private var lastDay: String? = null

    val milestones: List<Milestone> = listOf(
        Milestone("first", "初", "初次落笔", "完成第 1 个番茄"),
        Milestone("four", "四", "四轮完整", "完成 4 个番茄"),
        Milestone("seven", "七", "七日有光", "连续 7 天专注"),
        Milestone("hours", "廿", "二十五小时", "累计专注 25 小时"),
        Milestone("hundred", "百", "百枚番茄", "累计完成 100 个番茄"),
        Milestone("deep", "静", "沉静四小时", "单日专注 4 小时"),
    )

    fun init(context: Context) {
        if (initialized) return
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        load()
        initialized = true
    }

    fun recordFocus(focusSeconds: Long) {
        if (!initialized) return
        val seconds = max(1L, focusSeconds)
        val today = LocalDate.now()
        val key = today.format(dayFormat)
        val previous = days[key] ?: FocusDay(0L, 0)
        val updated = FocusDay(previous.seconds + seconds, previous.sessions + 1)
        days[key] = updated
        totalSeconds += seconds
        totalSessions += 1

        val last = lastDay?.let { runCatching { LocalDate.parse(it, dayFormat) }.getOrNull() }
        if (last == null) {
            currentStreak = 1
        } else if (last != today) {
            val gap = ChronoUnit.DAYS.between(last, today)
            currentStreak = if (gap in 1L..2L) currentStreak + 1 else 1
        }
        lastDay = key
        longestStreak = max(longestStreak, currentStreak)

        val unlocked = evaluate(today, updated)
        if (unlocked > 0) pendingPulse += unlocked
        prune(today)
        persist()
    }

    fun unlockedAt(id: String): Long? = unlockTimes[id]

    fun isUnlocked(id: String): Boolean = unlockTimes.containsKey(id)

    fun displayStreak(): Int {
        val last = lastDay?.let { runCatching { LocalDate.parse(it, dayFormat) }.getOrNull() } ?: return 0
        val gap = ChronoUnit.DAYS.between(last, LocalDate.now())
        return when {
            gap < 0L -> 0
            gap > 2L -> 0
            else -> currentStreak
        }
    }

    fun consumePendingPulse(): Boolean {
        if (pendingPulse <= 0) return false
        pendingPulse = 0
        return true
    }

    fun yearSummary(year: Int = LocalDate.now().year): YearSummary {
        val prefix = year.toString()
        var seconds = 0L
        var sessions = 0
        var active = 0
        for ((key, record) in days) {
            if (!key.startsWith(prefix)) continue
            if (record.sessions <= 0) continue
            seconds += record.seconds
            sessions += record.sessions
            active += 1
        }
        return YearSummary(seconds, sessions, active)
    }

    fun weekSummary(): WeekSummary {
        val today = LocalDate.now()
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var seconds = 0L
        var sessions = 0
        for (i in 0..6) {
            val day = monday.plusDays(i.toLong())
            val record = days[day.format(dayFormat)] ?: continue
            seconds += record.seconds
            sessions += record.sessions
        }
        return WeekSummary(seconds, sessions, displayStreak())
    }

    fun daysForYear(year: Int = LocalDate.now().year): Map<String, FocusDay> {
        val prefix = year.toString()
        return days.filterKeys { it.startsWith(prefix) }
    }

    fun daysInYear(year: Int): Int = if (Year.isLeap(year.toLong())) 366 else 365

    private fun evaluate(today: LocalDate, todayRecord: FocusDay): Int {
        var newUnlocks = 0
        fun unlock(id: String, condition: Boolean) {
            if (!condition || unlockTimes.containsKey(id)) return
            unlockTimes[id] = System.currentTimeMillis()
            newUnlocks += 1
        }
        unlock("first", totalSessions >= 1)
        unlock("four", totalSessions >= 4)
        unlock("seven", currentStreak >= 7)
        unlock("hours", totalSeconds >= 25L * 3600L)
        unlock("hundred", totalSessions >= 100)
        unlock("deep", todayRecord.seconds >= 4L * 3600L)
        return newUnlocks
    }

    private fun prune(today: LocalDate) {
        val cutoff = today.minusDays(400)
        val iterator = days.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val date = runCatching { LocalDate.parse(entry.key, dayFormat) }.getOrNull()
            if (date != null && date.isBefore(cutoff)) iterator.remove()
        }
    }

    private fun load() {
        totalSeconds = prefs.getLong(KEY_TOTAL_SECONDS, 0L)
        totalSessions = prefs.getInt(KEY_TOTAL_SESSIONS, 0)
        currentStreak = prefs.getInt(KEY_STREAK, 0)
        longestStreak = prefs.getInt(KEY_LONGEST, 0)
        lastDay = prefs.getString(KEY_LAST_DAY, null)
        days.clear()
        prefs.getString(KEY_DAYS, null)?.split('|')?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 3) {
                val key = parts[0]
                val seconds = parts[1].toLongOrNull() ?: return@forEach
                val sessions = parts[2].toIntOrNull() ?: return@forEach
                if (key.length == 8) days[key] = FocusDay(seconds, sessions)
            }
        }
        unlockTimes.clear()
        prefs.getString(KEY_UNLOCKS, null)?.split('|')?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val id = parts[0]
                val at = parts[1].toLongOrNull() ?: return@forEach
                unlockTimes[id] = at
            }
        }
    }

    private fun persist() {
        val dayString = days.entries.joinToString("|") {
            "${it.key}:${it.value.seconds}:${it.value.sessions}"
        }
        val unlockString = unlockTimes.entries.joinToString("|") {
            "${it.key}:${it.value}"
        }
        prefs.edit()
            .putLong(KEY_TOTAL_SECONDS, totalSeconds)
            .putInt(KEY_TOTAL_SESSIONS, totalSessions)
            .putInt(KEY_STREAK, currentStreak)
            .putInt(KEY_LONGEST, longestStreak)
            .putString(KEY_LAST_DAY, lastDay)
            .putString(KEY_DAYS, dayString)
            .putString(KEY_UNLOCKS, unlockString)
            .apply()
    }
}

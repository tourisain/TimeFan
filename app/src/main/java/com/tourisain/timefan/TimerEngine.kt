package com.tourisain.timefan

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class TimerMode {
    FOCUS,
    SHORT_BREAK,
    LONG_BREAK;

    val isBreak: Boolean get() = this != FOCUS
}

enum class TimerPhase {
    IDLE,
    RUNNING,
    PAUSED
}

data class TimerSettings(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val autoStart: Boolean = false,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val dailyGoal: Int = 8,
) {
    fun sanitized(): TimerSettings = copy(
        focusMinutes = focusMinutes.coerceIn(1, 180),
        shortBreakMinutes = shortBreakMinutes.coerceIn(1, 60),
        longBreakMinutes = longBreakMinutes.coerceIn(1, 120),
        dailyGoal = dailyGoal.coerceIn(1, 24),
    )
}

data class TimerState(
    val mode: TimerMode = TimerMode.FOCUS,
    val phase: TimerPhase = TimerPhase.IDLE,
    val totalMs: Long = 25 * 60_000L,
    val remainingMs: Long = totalMs,
    val endAtWall: Long = 0L,
    val cycleCount: Int = 0,
    val todayFocusSeconds: Long = 0L,
    val todaySessions: Int = 0,
    val todayKey: String = "",
    val settings: TimerSettings = TimerSettings(),
) {
    val isRunning: Boolean get() = phase == TimerPhase.RUNNING

    val progress: Float
        get() = if (totalMs <= 0L) 0f else
            (1f - remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

    val displaySeconds: Long
        get() = max(0L, ceil(remainingMs / 1000.0).toLong())

    val totalMinutes: Int
        get() = max(1, (totalMs / 60_000L).toInt())

    val modeTitle: String
        get() = when (mode) {
            TimerMode.FOCUS -> "专注"
            TimerMode.SHORT_BREAK -> "短休息"
            TimerMode.LONG_BREAK -> "长休息"
        }

    val completedThisCycle: Int get() = cycleCount.coerceIn(0, 4)
}

/**
 * Single source of truth for the timer. All callbacks are delivered on the
 * main thread. The service keeps the process alive while a timer is running;
 * the activity only observes this object.
 */
object TimerEngine {
    interface Listener {
        fun onTimerStateChanged(state: TimerState)
    }

    private const val PREFS = "timefan_state"
    private const val KEY_MODE = "mode"
    private const val KEY_PHASE = "phase"
    private const val KEY_TOTAL = "total_ms"
    private const val KEY_REMAINING = "remaining_ms"
    private const val KEY_END_AT = "end_at_wall"
    private const val KEY_CYCLE = "cycle_count"
    private const val KEY_TODAY_KEY = "today_key"
    private const val KEY_TODAY_FOCUS = "today_focus_seconds"
    private const val KEY_TODAY_SESSIONS = "today_sessions"
    private const val KEY_FOCUS_MIN = "focus_minutes"
    private const val KEY_SHORT_MIN = "short_minutes"
    private const val KEY_LONG_MIN = "long_minutes"
    private const val KEY_AUTO_START = "auto_start"
    private const val KEY_SOUND = "sound"
    private const val KEY_HAPTICS = "haptics"
    private const val KEY_GOAL = "daily_goal"

    private val listeners = CopyOnWriteArrayList<Listener>()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private var initialized = false
    private var tickScheduled = false

    private var _state = TimerState()
    val state: TimerState get() = _state

    var appVisible: Boolean = false

    private val ticker = object : Runnable {
        override fun run() {
            tickScheduled = false
            if (_state.phase != TimerPhase.RUNNING) return
            val remaining = _state.endAtWall - System.currentTimeMillis()
            if (remaining <= 0L) {
                _state = _state.copy(remainingMs = 0L)
                advance(
                    playSound = true,
                    postNotification = true,
                    autoStart = _state.settings.autoStart,
                )
            } else {
                _state = _state.copy(remainingMs = remaining)
                publish()
                scheduleTick()
            }
        }
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        initialized = true
        restore()
    }

    fun addListener(listener: Listener) {
        if (!listeners.contains(listener)) listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun currentDurationMinutes(mode: TimerMode, settings: TimerSettings = _state.settings): Int =
        when (mode) {
            TimerMode.FOCUS -> settings.focusMinutes
            TimerMode.SHORT_BREAK -> settings.shortBreakMinutes
            TimerMode.LONG_BREAK -> settings.longBreakMinutes
        }

    private fun durationMs(mode: TimerMode, settings: TimerSettings): Long =
        currentDurationMinutes(mode, settings) * 60_000L

    fun start() {
        ensureToday()
        if (_state.phase == TimerPhase.RUNNING) return
        val remaining = if (_state.remainingMs <= 0L) _state.totalMs else _state.remainingMs
        _state = _state.copy(
            phase = TimerPhase.RUNNING,
            endAtWall = System.currentTimeMillis() + remaining,
            remainingMs = remaining,
        )
        persistSession()
        publish()
        scheduleTick()
    }

    fun pause() {
        if (_state.phase != TimerPhase.RUNNING) return
        val remaining = _state.endAtWall - System.currentTimeMillis()
        cancelTick()
        if (remaining <= 0L) {
            _state = _state.copy(remainingMs = 0L)
            advance(playSound = true, postNotification = true, autoStart = false)
        } else {
            _state = _state.copy(
                phase = TimerPhase.PAUSED,
                remainingMs = remaining,
                endAtWall = 0L,
            )
            persistSession()
            publish()
        }
    }

    fun toggle() {
        if (_state.phase == TimerPhase.RUNNING) pause() else start()
    }

    fun reset() {
        cancelTick()
        val total = durationMs(_state.mode, _state.settings)
        _state = _state.copy(
            phase = TimerPhase.IDLE,
            totalMs = total,
            remainingMs = total,
            endAtWall = 0L,
        )
        persistSession()
        publish()
    }

    fun skip() {
        cancelTick()
        val next = when (_state.mode) {
            TimerMode.FOCUS ->
                if (_state.cycleCount >= 4) TimerMode.LONG_BREAK else TimerMode.SHORT_BREAK
            TimerMode.SHORT_BREAK -> TimerMode.FOCUS
            TimerMode.LONG_BREAK -> TimerMode.FOCUS
        }
        val cycle = if (_state.mode == TimerMode.LONG_BREAK) 0 else _state.cycleCount
        val total = durationMs(next, _state.settings)
        _state = _state.copy(
            mode = next,
            phase = TimerPhase.IDLE,
            totalMs = total,
            remainingMs = total,
            endAtWall = 0L,
            cycleCount = cycle,
        )
        persistSession()
        publish()
    }

    fun selectMode(mode: TimerMode) {
        if (_state.phase == TimerPhase.RUNNING) {
            cancelTick()
        }
        val cycle = if (mode == TimerMode.FOCUS && _state.cycleCount >= 4) 0 else _state.cycleCount
        val total = durationMs(mode, _state.settings)
        _state = _state.copy(
            mode = mode,
            phase = TimerPhase.IDLE,
            totalMs = total,
            remainingMs = total,
            endAtWall = 0L,
            cycleCount = cycle,
        )
        persistSession()
        publish()
    }

    fun updateSettings(newSettings: TimerSettings) {
        val settings = newSettings.sanitized()
        val idle = _state.phase == TimerPhase.IDLE
        val total = if (idle) durationMs(_state.mode, settings) else _state.totalMs
        _state = _state.copy(
            settings = settings,
            totalMs = total,
            remainingMs = if (idle) total else _state.remainingMs,
            endAtWall = if (idle) 0L else _state.endAtWall,
        )
        persistSession()
        persistSettings()
        publish()
    }

    fun ensureToday() {
        if (!initialized) return
        val key = todayKey()
        if (_state.todayKey != key) {
            _state = _state.copy(
                todayKey = key,
                todayFocusSeconds = 0L,
                todaySessions = 0,
                cycleCount = 0,
            )
            persistSession()
            publish()
        }
    }

    private fun advance(playSound: Boolean, postNotification: Boolean, autoStart: Boolean) {
        val nowKey = todayKey()
        if (_state.todayKey != nowKey) {
            _state = _state.copy(
                todayKey = nowKey,
                todayFocusSeconds = 0L,
                todaySessions = 0,
                cycleCount = 0,
            )
        }
        val completedMode = _state.mode
        val completedSeconds = max(1L, _state.totalMs / 1000L)
        var cycle = _state.cycleCount
        val nextMode: TimerMode
        if (completedMode == TimerMode.FOCUS) {
            cycle = min(4, cycle + 1)
            nextMode = if (cycle >= 4) TimerMode.LONG_BREAK else TimerMode.SHORT_BREAK
        } else {
            if (completedMode == TimerMode.LONG_BREAK) cycle = 0
            nextMode = TimerMode.FOCUS
        }

        val focusSeconds = if (completedMode == TimerMode.FOCUS) {
            _state.todayFocusSeconds + completedSeconds
        } else {
            _state.todayFocusSeconds
        }
        val sessions = if (completedMode == TimerMode.FOCUS) {
            _state.todaySessions + 1
        } else {
            _state.todaySessions
        }

        val total = durationMs(nextMode, _state.settings)
        val willAutoStart = autoStart
        _state = _state.copy(
            mode = nextMode,
            phase = if (willAutoStart) TimerPhase.RUNNING else TimerPhase.IDLE,
            totalMs = total,
            remainingMs = total,
            endAtWall = if (willAutoStart) System.currentTimeMillis() + total else 0L,
            cycleCount = cycle,
            todayFocusSeconds = focusSeconds,
            todaySessions = sessions,
        )
        persistSession()
        if (completedMode == TimerMode.FOCUS) {
            AchievementStore.recordFocus(completedSeconds)
        }

        val foreground = appVisible
        val canNotify = TimerNotifications.notificationsEnabled(appContext)
        val localSound = foreground || !canNotify
        if (playSound && _state.settings.sound && localSound) SoundPlayer.play()
        if (playSound && _state.settings.haptics) Haptics.success(appContext)
        if (postNotification) {
            TimerNotifications.showCompletion(
                appContext,
                completedMode,
                nextMode,
                willAutoStart,
                silent = foreground || !_state.settings.sound || !canNotify,
            )
        }

        if (willAutoStart) scheduleTick() else cancelTick()
        publish()
    }

    private fun publish() {
        val snapshot = _state
        AmbientSound.sync(snapshot)
        for (listener in listeners) {
            listener.onTimerStateChanged(snapshot)
        }
    }

    private fun scheduleTick() {
        if (!tickScheduled && _state.phase == TimerPhase.RUNNING) {
            tickScheduled = true
            handler.postDelayed(ticker, 160L)
        }
    }

    private fun cancelTick() {
        tickScheduled = false
        handler.removeCallbacks(ticker)
    }

    private fun restore() {
        val settings = TimerSettings(
            focusMinutes = prefs.getInt(KEY_FOCUS_MIN, 25),
            shortBreakMinutes = prefs.getInt(KEY_SHORT_MIN, 5),
            longBreakMinutes = prefs.getInt(KEY_LONG_MIN, 15),
            autoStart = prefs.getBoolean(KEY_AUTO_START, false),
            sound = prefs.getBoolean(KEY_SOUND, true),
            haptics = prefs.getBoolean(KEY_HAPTICS, true),
            dailyGoal = prefs.getInt(KEY_GOAL, 8),
        ).sanitized()

        val mode = runCatching {
            TimerMode.valueOf(prefs.getString(KEY_MODE, TimerMode.FOCUS.name)!!)
        }.getOrDefault(TimerMode.FOCUS)
        val phase = runCatching {
            TimerPhase.valueOf(prefs.getString(KEY_PHASE, TimerPhase.IDLE.name)!!)
        }.getOrDefault(TimerPhase.IDLE)
        val total = prefs.getLong(KEY_TOTAL, durationMs(mode, settings)).coerceAtLeast(60_000L)
        val endAt = prefs.getLong(KEY_END_AT, 0L)
        var remaining = prefs.getLong(KEY_REMAINING, total).coerceIn(0L, total)
        val cycle = prefs.getInt(KEY_CYCLE, 0).coerceIn(0, 4)
        val key = todayKey()
        val savedKey = prefs.getString(KEY_TODAY_KEY, key) ?: key
        val todayFocus = if (savedKey == key) prefs.getLong(KEY_TODAY_FOCUS, 0L) else 0L
        val todaySessions = if (savedKey == key) prefs.getInt(KEY_TODAY_SESSIONS, 0) else 0

        _state = TimerState(
            mode = mode,
            phase = phase,
            totalMs = total,
            remainingMs = remaining,
            endAtWall = endAt,
            cycleCount = cycle,
            todayFocusSeconds = todayFocus,
            todaySessions = todaySessions,
            todayKey = key,
            settings = settings,
        )

        if (phase == TimerPhase.RUNNING) {
            val now = System.currentTimeMillis()
            if (endAt > now) {
                remaining = endAt - now
                _state = _state.copy(remainingMs = remaining)
                scheduleTick()
            } else {
                _state = _state.copy(remainingMs = 0L)
                advance(playSound = false, postNotification = false, autoStart = false)
            }
        } else if (phase == TimerPhase.PAUSED && remaining <= 0L) {
            _state = _state.copy(
                phase = TimerPhase.IDLE,
                remainingMs = total,
            )
        }
        persistSession()
    }

    private fun persistSession() {
        if (!initialized) return
        prefs.edit()
            .putString(KEY_MODE, _state.mode.name)
            .putString(KEY_PHASE, _state.phase.name)
            .putLong(KEY_TOTAL, _state.totalMs)
            .putLong(KEY_REMAINING, _state.remainingMs)
            .putLong(KEY_END_AT, _state.endAtWall)
            .putInt(KEY_CYCLE, _state.cycleCount)
            .putString(KEY_TODAY_KEY, _state.todayKey)
            .putLong(KEY_TODAY_FOCUS, _state.todayFocusSeconds)
            .putInt(KEY_TODAY_SESSIONS, _state.todaySessions)
            .apply()
    }

    private fun persistSettings() {
        if (!initialized) return
        prefs.edit()
            .putInt(KEY_FOCUS_MIN, _state.settings.focusMinutes)
            .putInt(KEY_SHORT_MIN, _state.settings.shortBreakMinutes)
            .putInt(KEY_LONG_MIN, _state.settings.longBreakMinutes)
            .putBoolean(KEY_AUTO_START, _state.settings.autoStart)
            .putBoolean(KEY_SOUND, _state.settings.sound)
            .putBoolean(KEY_HAPTICS, _state.settings.haptics)
            .putInt(KEY_GOAL, _state.settings.dailyGoal)
            .apply()
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    /**
     * Called after a process restart so a finished timer is not lost. This is
     * intentionally quiet: no chime or completion notification when the user
     * simply opens the app.
     */
    fun refreshFromDisk() {
        if (!initialized) return
        ensureToday()
        publish()
    }
}
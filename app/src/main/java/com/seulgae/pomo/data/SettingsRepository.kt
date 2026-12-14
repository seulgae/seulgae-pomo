package com.seulgae.pomo.data

import android.content.Context
import android.provider.Settings.Global
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.seulgae.pomo.pomodoro.Phase
import com.seulgae.pomo.pomodoro.PomodoroConfig
import com.seulgae.pomo.pomodoro.PomodoroEngine
import com.seulgae.pomo.pomodoro.PomodoroState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "seulgae_pomo")

class SettingsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val store = appContext.dataStore

    private object K {
        val focus = intPreferencesKey("focus_min")
        val shortBreak = intPreferencesKey("short_break_min")
        val longBreak = intPreferencesKey("long_break_min")
        val every = intPreferencesKey("long_break_every")
        val use24h = booleanPreferencesKey("use_24h")
        val showSeconds = booleanPreferencesKey("show_seconds")
        val brightness = floatPreferencesKey("brightness")
        val dimAtNight = booleanPreferencesKey("dim_at_night")
        val chargingOnly = booleanPreferencesKey("keep_on_only_when_charging")
        val followSystem = booleanPreferencesKey("follow_system_brightness")

        val phase = stringPreferencesKey("p_phase")
        val running = booleanPreferencesKey("p_running")
        val endAt = longPreferencesKey("p_end_at")
        val remaining = longPreferencesKey("p_remaining")
        val completed = intPreferencesKey("p_completed")
        val bootCount = intPreferencesKey("p_boot_count")

        val todayDate = stringPreferencesKey("today_date")
        val todayCount = intPreferencesKey("today_count")
    }

    val settings: Flow<Settings> = store.data.map { it.toSettings() }

    suspend fun update(transform: (Settings) -> Settings) {
        store.edit { p ->
            val s = transform(p.toSettings())
            p[K.focus] = s.pomodoro.focusMin.coerceIn(1, 180)
            p[K.shortBreak] = s.pomodoro.shortBreakMin.coerceIn(1, 60)
            p[K.longBreak] = s.pomodoro.longBreakMin.coerceIn(1, 120)
            p[K.every] = s.pomodoro.longBreakEvery.coerceIn(1, 12)
            p[K.use24h] = s.use24h
            p[K.showSeconds] = s.showSeconds
            p[K.brightness] = s.brightness.coerceIn(0.01f, 1f)
            p[K.dimAtNight] = s.dimAtNight
            p[K.chargingOnly] = s.keepOnOnlyWhenCharging
            p[K.followSystem] = s.followSystemBrightness
        }
    }

    /**
     * 저장된 뽀모도로 상태. 실행 중 시각은 부팅 후 경과 시간(elapsedRealtime) 기준이라
     * 재부팅되면 의미가 없어진다. 부팅 횟수가 바뀌었으면 현재 단계를 처음부터(정지) 돌려준다.
     */
    val pomodoroState: Flow<PomodoroState?> = store.data.map { p ->
        val phase = p[K.phase]?.let { runCatching { Phase.valueOf(it) }.getOrNull() } ?: return@map null
        val state = PomodoroState(
            phase = phase,
            running = p[K.running] ?: false,
            endAtMs = p[K.endAt],
            remainingMs = p[K.remaining] ?: 0L,
            completedFocus = p[K.completed] ?: 0,
        )
        if (state.running && p[K.bootCount] != currentBootCount()) {
            PomodoroEngine(p.toSettings().pomodoro).reset(state)
        } else {
            state
        }
    }

    suspend fun savePomodoroState(s: PomodoroState) {
        store.edit { p -> p.writeState(s) }
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.writeState(s: PomodoroState) {
        this[K.phase] = s.phase.name
        this[K.running] = s.running
        if (s.endAtMs != null) this[K.endAt] = s.endAtMs else remove(K.endAt)
        this[K.remaining] = s.remainingMs
        this[K.completed] = s.completedFocus
        this[K.bootCount] = currentBootCount()
    }

    suspend fun currentSettings(): Settings = settings.first()

    /** [today]가 바뀔 때(자정, 화면 복귀)도 다시 계산되도록 날짜를 바깥에서 받는다. */
    fun todayCount(today: Flow<LocalDate>): Flow<Int> = combine(store.data, today) { p, date ->
        TodayCounter.countFor(p.storedDate(), p[K.todayCount] ?: 0, date)
    }

    /** 다음 단계 저장과 완료 횟수 증가를 한 트랜잭션으로 처리한다. [focusEndedAtWallMs]가 null이면 횟수는 그대로. */
    suspend fun completePhase(next: PomodoroState, focusEndedAtWallMs: Long?, zone: ZoneId) {
        store.edit { p ->
            p.writeState(next)
            if (focusEndedAtWallMs != null) {
                val day = Instant.ofEpochMilli(focusEndedAtWallMs).atZone(zone).toLocalDate()
                val (date, count) = TodayCounter.increment(p.storedDate(), p[K.todayCount] ?: 0, day)
                p[K.todayDate] = date.toString()
                p[K.todayCount] = count
            }
        }
    }

    private fun Preferences.storedDate(): LocalDate? =
        this[K.todayDate]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun Preferences.toSettings(): Settings {
        val d = Settings()
        return Settings(
            pomodoro = PomodoroConfig(
                focusMin = this[K.focus] ?: d.pomodoro.focusMin,
                shortBreakMin = this[K.shortBreak] ?: d.pomodoro.shortBreakMin,
                longBreakMin = this[K.longBreak] ?: d.pomodoro.longBreakMin,
                longBreakEvery = this[K.every] ?: d.pomodoro.longBreakEvery,
            ),
            use24h = this[K.use24h] ?: d.use24h,
            showSeconds = this[K.showSeconds] ?: d.showSeconds,
            brightness = this[K.brightness] ?: d.brightness,
            dimAtNight = this[K.dimAtNight] ?: d.dimAtNight,
            keepOnOnlyWhenCharging = this[K.chargingOnly] ?: d.keepOnOnlyWhenCharging,
            followSystemBrightness = this[K.followSystem] ?: d.followSystemBrightness,
        )
    }

    private fun currentBootCount(): Int =
        runCatching { Global.getInt(appContext.contentResolver, Global.BOOT_COUNT) }.getOrDefault(-1)
}

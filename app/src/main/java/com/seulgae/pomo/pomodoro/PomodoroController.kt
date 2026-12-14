package com.seulgae.pomo.pomodoro

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.seulgae.pomo.data.SettingsRepository
import com.seulgae.pomo.data.completionWallTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

/**
 * 뽀모도로 동작. 실행 중에는 종료 시각에 정확 알람 1개만 걸어 두고 앱은 아무것도 하지 않는다.
 * 포그라운드 서비스, 주기 작업, WakeLock을 쓰지 않는다.
 */
class PomodoroController(context: Context) {
    private val ctx = context.applicationContext
    private val repo = SettingsRepository(ctx)
    private val notifier = Notifier(ctx)
    private val alarms = ctx.getSystemService(AlarmManager::class.java)

    private fun now() = SystemClock.elapsedRealtime()

    private suspend fun engine() = PomodoroEngine(repo.currentSettings().pomodoro)

    suspend fun current(): PomodoroState = repo.pomodoroState.first() ?: engine().initial()

    suspend fun start() = mutate { e, s -> e.start(s, now()) }
    suspend fun pause() = mutate { e, s -> e.pause(s, now()) }
    suspend fun skip() = mutate { e, s -> e.skip(s) }
    suspend fun reset() = mutate { e, s -> e.reset(s) }

    /** 설정이 바뀌었을 때, 정지 중이고 아직 시작하지 않은 단계만 새 길이로 맞춘다. */
    suspend fun onConfigChanged(previous: PomodoroConfig) =
        mutate { e, s -> e.resizeIfUntouched(s, PomodoroEngine(previous)) }

    /**
     * 종료 시각이 지났으면 다음 단계로 넘기고 알림/진동/기록을 처리한다.
     * 알람 수신 시와, 알람이 늦거나 누락됐을 때를 대비해 앱을 열 때 호출한다.
     */
    suspend fun completeIfElapsed() {
        lock.withLock {
            val s = current()
            val nowElapsed = now()
            val next = engine().onElapsed(s, nowElapsed)
            if (next == s) return
            val focusEndedAt = if (s.phase == Phase.FOCUS) {
                completionWallTime(System.currentTimeMillis(), nowElapsed, s.endAtMs ?: nowElapsed)
            } else {
                null
            }
            repo.completePhase(next, focusEndedAt, ZoneId.systemDefault())
            cancelAlarm()
            notifier.showEnded(s.phase)
            // 알림 채널이 진동을 담당한다. 알림이 막혀 있을 때만 직접 진동한다.
            if (!notifier.canAlert()) vibrate()
        }
    }

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    private suspend fun mutate(change: (PomodoroEngine, PomodoroState) -> PomodoroState) {
        completeIfElapsed()
        lock.withLock {
            val s = current()
            val next = change(engine(), s)
            if (next == s) return
            repo.savePomodoroState(next)
            if (next.running) {
                scheduleAlarm(next.endAtMs!!)
                notifier.showRunning(next)
            } else {
                cancelAlarm()
                notifier.clearRunning()
            }
        }
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        ctx,
        REQUEST_CODE,
        Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun scheduleAlarm(endAtElapsed: Long) {
        val pi = alarmIntent()
        try {
            if (canScheduleExact()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, endAtElapsed, pi)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, endAtElapsed, pi)
            }
        } catch (_: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, endAtElapsed, pi)
        }
    }

    private fun cancelAlarm() = alarms.cancel(alarmIntent())

    private fun vibrate() {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Vibrator::class.java)
        }
        if (vibrator?.hasVibrator() != true) return
        val effect = VibrationEffect.createWaveform(Notifier.VIBRATION, -1)
        // 백그라운드에서 울리려면 알람 용도로 표시해야 한다(용도 없는 진동은 무시됨).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    companion object {
        private const val REQUEST_CODE = 1001
        private val lock = Mutex()
    }
}

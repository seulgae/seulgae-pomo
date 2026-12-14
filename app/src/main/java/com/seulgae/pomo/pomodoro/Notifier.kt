package com.seulgae.pomo.pomodoro

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.seulgae.pomo.MainActivity
import com.seulgae.pomo.R
import java.util.Locale

fun phaseEndedText(endedPhase: Phase, ko: Boolean): String = when (endedPhase) {
    Phase.FOCUS -> if (ko) "집중 끝! 잠깐 쉬어요" else "Focus done! Take a break"
    Phase.SHORT_BREAK, Phase.LONG_BREAK -> if (ko) "휴식 끝! 다시 집중해요" else "Break over! Back to focus"
}

fun phaseLabel(phase: Phase, ko: Boolean): String = when (phase) {
    Phase.FOCUS -> if (ko) "집중" else "Focus"
    Phase.SHORT_BREAK -> if (ko) "휴식" else "Break"
    Phase.LONG_BREAK -> if (ko) "긴 휴식" else "Long break"
}

fun isKorean(): Boolean = Locale.getDefault().language == "ko"

/**
 * 알림. 진행 중 알림은 시스템이 그리는 카운트다운 크로노미터라서 앱이 매초 깨어날 필요가 없다.
 * 알림 권한이 없으면 조용히 생략한다.
 */
class Notifier(context: Context) {
    private val ctx = context.applicationContext
    private val nm = NotificationManagerCompat.from(ctx)

    fun ensureChannels() {
        val ko = isKorean()
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CH_PROGRESS, if (ko) "진행 중 타이머" else "Running timer", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CH_DONE, if (ko) "타이머 종료" else "Timer finished", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = VIBRATION
            },
        )
    }

    fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** 종료 알림이 실제로 보이고 울릴 수 있는지(권한, 앱 알림, 채널 모두 켜짐). */
    fun canAlert(): Boolean {
        if (!canPost() || !nm.areNotificationsEnabled()) return false
        val channel = nm.getNotificationChannel(CH_DONE) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun showRunning(state: PomodoroState) {
        val end = state.endAtMs ?: return
        if (!canPost()) return
        ensureChannels()
        val ko = isKorean()
        val wallEnd = System.currentTimeMillis() + (end - SystemClock.elapsedRealtime())
        val n = NotificationCompat.Builder(ctx, CH_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(phaseLabel(state.phase, ko))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(wallEnd)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter((end - SystemClock.elapsedRealtime()).coerceAtLeast(1))
            .setContentIntent(openApp())
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .build()
        post(ID_PROGRESS, n)
    }

    fun clearRunning() = nm.cancel(ID_PROGRESS)

    fun showEnded(endedPhase: Phase) {
        clearRunning()
        if (!canPost()) return
        ensureChannels()
        val n = NotificationCompat.Builder(ctx, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(phaseEndedText(endedPhase, isKorean()))
            .setAutoCancel(true)
            .setVibrate(VIBRATION)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(openApp())
            .build()
        post(ID_DONE, n)
    }

    private fun post(id: Int, n: android.app.Notification) {
        try {
            nm.notify(id, n)
        } catch (_: SecurityException) {
            // 권한이 회수된 경우: 알림 없이 진행
        }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        ctx,
        0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CH_PROGRESS = "progress"
        const val CH_DONE = "done"
        const val ID_PROGRESS = 1
        const val ID_DONE = 2
        val VIBRATION = longArrayOf(0, 400, 200, 400)
    }
}

package com.seulgae.pomo.pomodoro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 종료 시각 알람을 받아 단계를 넘기고 알림을 띄운다. 짧게 처리하고 바로 끝낸다. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PomodoroController(context).completeIfElapsed()
            } catch (e: Exception) {
                android.util.Log.w("SeulgaePomo", "failed to complete phase", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.seulgae.pomo.POMODORO_END"
    }
}

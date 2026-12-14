package com.seulgae.pomo.data

import com.seulgae.pomo.pomodoro.PomodoroConfig

data class Settings(
    val pomodoro: PomodoroConfig = PomodoroConfig(),
    val use24h: Boolean = true,
    val showSeconds: Boolean = false,
    /** 시계 화면 밝기(0.01~1.0). 기본은 낮게. */
    val brightness: Float = 0.1f,
    /** 밤(22:00~07:00)에는 밝기를 최저로. */
    val dimAtNight: Boolean = false,
    /** 충전 중일 때만 시계 화면을 계속 켜 둔다. */
    val keepOnOnlyWhenCharging: Boolean = false,
    /** 앱이 밝기를 정하지 않고 폰 밝기(자동 밝기 포함)를 따른다. */
    val followSystemBrightness: Boolean = false,
)

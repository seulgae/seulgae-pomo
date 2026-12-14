package com.seulgae.pomo.clock

/**
 * 다음 화면 갱신까지 기다릴 시간. 초 표시가 꺼져 있으면 다음 분 경계, 켜져 있으면 다음 초 경계.
 * 고정 주기로 깨우지 않고 표시가 실제로 바뀌는 순간에만 한 번 깨운다.
 * [nowMs]는 벽시계 시각(epoch ms). 시간대 오프셋은 분 단위이므로 경계 계산에 영향이 없다.
 */
fun nextTickDelayMs(nowMs: Long, showSeconds: Boolean): Long {
    val period = if (showSeconds) 1_000L else 60_000L
    return period - Math.floorMod(nowMs, period)
}

fun formatTime(hour: Int, minute: Int, second: Int, use24h: Boolean, showSeconds: Boolean): String {
    val hm = if (use24h) {
        "%02d:%02d".format(hour, minute)
    } else {
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        "%d:%02d".format(h12, minute)
    }
    return if (showSeconds) "$hm:%02d".format(second) else hm
}

/** 번인 방지용 위치 오프셋. 같은 10분 구간 안에서는 같은 값이라 추가 갱신을 만들지 않는다. */
fun pixelShift(minuteOfDay: Int, rangePx: Int): Pair<Int, Int> {
    if (rangePx <= 0) return 0 to 0
    val block = minuteOfDay / 10
    val span = rangePx * 2 + 1
    val x = Math.floorMod(block * 7919 + 13, span) - rangePx
    val y = Math.floorMod(block * 104729 + 71, span) - rangePx
    return x to y
}

const val MIN_BRIGHTNESS = 0.01f

/** 창 밝기를 지정하지 않음(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) = 폰 밝기를 따름. */
const val FOLLOW_SYSTEM_BRIGHTNESS = -1f

/**
 * 시계 화면 밝기. 밤(22:00~06:59)에 "밤에 어둡게"가 켜져 있으면 최저 밝기.
 * 그 외에 [followSystem]이면 폰 밝기를 그대로 쓴다.
 */
fun clockBrightness(base: Float, dimAtNight: Boolean, hour: Int, followSystem: Boolean = false): Float {
    val night = hour >= 22 || hour < 7
    return when {
        dimAtNight && night -> MIN_BRIGHTNESS
        followSystem -> FOLLOW_SYSTEM_BRIGHTNESS
        else -> base.coerceIn(MIN_BRIGHTNESS, 1f)
    }
}

/** 화면 높이 대비 위로 쓴 비율만큼 밝기를 바꾼다(아래로 쓸면 음수). */
fun adjustBrightness(current: Float, dragUpFraction: Float): Float =
    (current + dragUpFraction).coerceIn(MIN_BRIGHTNESS, 1f)

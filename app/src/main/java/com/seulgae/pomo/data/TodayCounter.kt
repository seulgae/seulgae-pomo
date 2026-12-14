package com.seulgae.pomo.data

import java.time.LocalDate

/** "오늘 완료한 뽀모도로 수". 저장된 날짜가 오늘이 아니면 0부터 다시 센다. */
object TodayCounter {
    fun countFor(storedDate: LocalDate?, storedCount: Int, today: LocalDate): Int =
        if (storedDate == today) storedCount else 0

    fun increment(storedDate: LocalDate?, storedCount: Int, today: LocalDate): Pair<LocalDate, Int> =
        today to countFor(storedDate, storedCount, today) + 1
}

/** 다음 자정까지 남은 시간. "오늘 완료" 표시를 자정에 한 번만 다시 계산하는 데 쓴다. */
fun millisUntilNextMidnight(nowMs: Long, zone: java.time.ZoneId): Long {
    val now = java.time.Instant.ofEpochMilli(nowMs).atZone(zone)
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay(zone)
    return midnight.toInstant().toEpochMilli() - nowMs
}

/** 단계가 실제로 끝난 순간의 벽시계 시각. 알람이 늦게 처리돼도 끝난 날짜로 기록한다. */
fun completionWallTime(nowWallMs: Long, nowElapsedMs: Long, endAtElapsedMs: Long): Long =
    nowWallMs - (nowElapsedMs - endAtElapsedMs).coerceAtLeast(0)

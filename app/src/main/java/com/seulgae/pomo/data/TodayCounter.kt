package com.seulgae.pomo.data

import java.time.LocalDate

/** "오늘 완료한 뽀모도로 수". 저장된 날짜가 오늘이 아니면 0부터 다시 센다. */
object TodayCounter {
    fun countFor(storedDate: LocalDate?, storedCount: Int, today: LocalDate): Int =
        if (storedDate == today) storedCount else 0

    fun increment(storedDate: LocalDate?, storedCount: Int, today: LocalDate): Pair<LocalDate, Int> =
        today to countFor(storedDate, storedCount, today) + 1
}

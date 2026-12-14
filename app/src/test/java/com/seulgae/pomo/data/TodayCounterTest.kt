package com.seulgae.pomo.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TodayCounterTest {
    private val today = LocalDate.of(2026, 12, 14)

    @Test
    fun `count is zero when stored date is yesterday`() {
        assertEquals(0, TodayCounter.countFor(today.minusDays(1), 7, today))
    }

    @Test
    fun `count is kept on the same day`() {
        assertEquals(3, TodayCounter.countFor(today, 3, today))
    }

    @Test
    fun `increment on a new day starts from one`() {
        assertEquals(today to 1, TodayCounter.increment(today.minusDays(1), 9, today))
    }

    @Test
    fun `increment same day adds one`() {
        assertEquals(today to 4, TodayCounter.increment(today, 3, today))
    }

    @Test
    fun `null stored date treated as zero`() {
        assertEquals(0, TodayCounter.countFor(null, 5, today))
        assertEquals(today to 1, TodayCounter.increment(null, 5, today))
    }
}

class MidnightTest {
    @Test
    fun `millis until next local midnight`() {
        val zone = java.time.ZoneId.of("Asia/Seoul")
        val now = java.time.ZonedDateTime.of(2026, 12, 14, 23, 59, 30, 0, zone).toInstant().toEpochMilli()
        assertEquals(30_000L, millisUntilNextMidnight(now, zone))
    }

    @Test
    fun `completion is credited to the moment the phase ended`() {
        // 지금 벽시계 10:00:00, 부팅 후 5,000,000ms. 종료는 4,400,000ms(10분 전)였다.
        assertEquals(1_000_000L - 600_000L, completionWallTime(nowWallMs = 1_000_000L, nowElapsedMs = 5_000_000L, endAtElapsedMs = 4_400_000L))
    }
}

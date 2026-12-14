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

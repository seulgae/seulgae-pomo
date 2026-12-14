package com.seulgae.pomo.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockScheduleTest {
    private val minute = 60_000L

    @Test
    fun `delay to next minute at 12h00m30s is 30000`() {
        val now = 12 * 60 * minute + 30_000
        assertEquals(30_000L, nextTickDelayMs(now, showSeconds = false))
    }

    @Test
    fun `at exact minute boundary returns full minute`() {
        assertEquals(60_000L, nextTickDelayMs(5 * minute, showSeconds = false))
    }

    @Test
    fun `seconds mode delay at x_250 is 750`() {
        assertEquals(750L, nextTickDelayMs(10_250, showSeconds = true))
    }

    @Test
    fun `seconds mode at exact second returns 1000`() {
        assertEquals(1_000L, nextTickDelayMs(10_000, showSeconds = true))
    }

    @Test
    fun `12h format midnight shows 12`() {
        assertEquals("12:05", formatTime(0, 5, 0, use24h = false, showSeconds = false))
    }

    @Test
    fun `12h format afternoon drops leading zero`() {
        assertEquals("1:07", formatTime(13, 7, 0, use24h = false, showSeconds = false))
    }

    @Test
    fun `24h pads hours and minutes`() {
        assertEquals("07:05", formatTime(7, 5, 0, use24h = true, showSeconds = false))
    }

    @Test
    fun `seconds are appended when enabled`() {
        assertEquals("23:59:09", formatTime(23, 59, 9, use24h = true, showSeconds = true))
    }

    @Test
    fun `pixelShift stable within same 10 minute block`() {
        assertEquals(pixelShift(120, 8), pixelShift(129, 8))
    }

    @Test
    fun `pixelShift changes between blocks and stays in range`() {
        val all = (0 until 24 * 60 step 10).map { pixelShift(it, 8) }
        assertTrue(all.toSet().size > 1)
        all.forEach { (x, y) ->
            assertTrue(x in -8..8)
            assertTrue(y in -8..8)
        }
    }
}

class ClockBrightnessTest {
    @Test
    fun `daytime uses configured brightness`() {
        assertEquals(0.3f, clockBrightness(0.3f, dimAtNight = true, hour = 12), 0f)
    }

    @Test
    fun `night with dim enabled uses minimum`() {
        assertEquals(MIN_BRIGHTNESS, clockBrightness(0.3f, dimAtNight = true, hour = 23), 0f)
        assertEquals(MIN_BRIGHTNESS, clockBrightness(0.3f, dimAtNight = true, hour = 6), 0f)
    }

    @Test
    fun `night window ends at seven`() {
        assertEquals(0.3f, clockBrightness(0.3f, dimAtNight = true, hour = 7), 0f)
        assertEquals(0.3f, clockBrightness(0.3f, dimAtNight = true, hour = 21), 0f)
    }

    @Test
    fun `night without dim keeps configured brightness`() {
        assertEquals(0.3f, clockBrightness(0.3f, dimAtNight = false, hour = 2), 0f)
    }

    @Test
    fun `brightness is clamped`() {
        assertEquals(MIN_BRIGHTNESS, clockBrightness(0f, dimAtNight = false, hour = 12), 0f)
        assertEquals(1f, clockBrightness(5f, dimAtNight = false, hour = 12), 0f)
    }
}

class BrightnessControlTest {
    @Test
    fun `follow system returns no override`() {
        assertEquals(FOLLOW_SYSTEM_BRIGHTNESS, clockBrightness(0.3f, dimAtNight = false, hour = 12, followSystem = true), 0f)
    }

    @Test
    fun `night dim still wins over follow system`() {
        assertEquals(MIN_BRIGHTNESS, clockBrightness(0.3f, dimAtNight = true, hour = 23, followSystem = true), 0f)
    }

    @Test
    fun `swipe up by half the screen adds fifty percent`() {
        assertEquals(0.6f, adjustBrightness(0.1f, dragUpFraction = 0.5f), 0.0001f)
    }

    @Test
    fun `swipe down lowers and stays above minimum`() {
        assertEquals(MIN_BRIGHTNESS, adjustBrightness(0.1f, dragUpFraction = -0.9f), 0f)
    }

    @Test
    fun `swipe up stops at full`() {
        assertEquals(1f, adjustBrightness(0.8f, dragUpFraction = 0.9f), 0f)
    }
}

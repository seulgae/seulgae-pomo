package com.seulgae.pomo.pomodoro

import org.junit.Assert.assertEquals
import org.junit.Test

class NotifierTextTest {
    @Test
    fun `focus end says take a break`() {
        assertEquals("집중 끝! 잠깐 쉬어요", phaseEndedText(Phase.FOCUS, ko = true))
        assertEquals("Focus done! Take a break", phaseEndedText(Phase.FOCUS, ko = false))
    }

    @Test
    fun `break end says back to focus`() {
        assertEquals("휴식 끝! 다시 집중해요", phaseEndedText(Phase.SHORT_BREAK, ko = true))
        assertEquals("휴식 끝! 다시 집중해요", phaseEndedText(Phase.LONG_BREAK, ko = true))
        assertEquals("Break over! Back to focus", phaseEndedText(Phase.LONG_BREAK, ko = false))
    }
}

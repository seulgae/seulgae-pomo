package com.seulgae.pomo.pomodoro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PomodoroEngineTest {
    private val min = 60_000L
    private val engine = PomodoroEngine(PomodoroConfig())

    @Test
    fun `initial is paused focus with full length`() {
        val s = engine.initial()
        assertEquals(Phase.FOCUS, s.phase)
        assertFalse(s.running)
        assertEquals(25 * min, s.remainingMs)
        assertEquals(0, s.completedFocus)
    }

    @Test
    fun `focus ends then short break`() {
        val started = engine.start(engine.initial(), nowMs = 1_000)
        val after = engine.onElapsed(started, nowMs = 1_000 + 25 * min)
        assertEquals(Phase.SHORT_BREAK, after.phase)
        assertEquals(1, after.completedFocus)
        assertFalse(after.running)
        assertEquals(5 * min, after.remainingMs)
        assertNull(after.endAtMs)
    }

    @Test
    fun `fourth focus ends then long break`() {
        var s = engine.initial()
        var now = 0L
        repeat(4) { i ->
            s = engine.start(s, now)
            now += 25 * min
            s = engine.onElapsed(s, now)
            if (i < 3) {
                assertEquals(Phase.SHORT_BREAK, s.phase)
                s = engine.start(s, now)
                now += 5 * min
                s = engine.onElapsed(s, now)
                assertEquals(Phase.FOCUS, s.phase)
            }
        }
        assertEquals(Phase.LONG_BREAK, s.phase)
        assertEquals(15 * min, s.remainingMs)
        assertEquals(4, s.completedFocus)
    }

    @Test
    fun `pause then start preserves remaining`() {
        val started = engine.start(engine.initial(), nowMs = 0)
        val paused = engine.pause(started, nowMs = 15 * min)
        assertEquals(10 * min, paused.remainingMs)
        val resumed = engine.start(paused, nowMs = 75 * min)
        assertEquals(10 * min, engine.remaining(resumed, nowMs = 75 * min))
        assertEquals(85 * min, resumed.endAtMs)
    }

    @Test
    fun `remaining never negative when now is after endAt`() {
        val started = engine.start(engine.initial(), nowMs = 0)
        assertEquals(0L, engine.remaining(started, nowMs = 30 * min))
    }

    @Test
    fun `onElapsed long after endAt still advances exactly one phase`() {
        val started = engine.start(engine.initial(), nowMs = 0)
        val after = engine.onElapsed(started, nowMs = 300 * min)
        assertEquals(Phase.SHORT_BREAK, after.phase)
        assertEquals(1, after.completedFocus)
    }

    @Test
    fun `onElapsed before endAt does nothing`() {
        val started = engine.start(engine.initial(), nowMs = 0)
        assertEquals(started, engine.onElapsed(started, nowMs = 10 * min))
    }

    @Test
    fun `onElapsed while paused does nothing`() {
        val paused = engine.initial()
        assertEquals(paused, engine.onElapsed(paused, nowMs = 999 * min))
    }

    @Test
    fun `skip from focus does not count completion`() {
        val started = engine.start(engine.initial(), nowMs = 0)
        val skipped = engine.skip(started)
        assertEquals(Phase.SHORT_BREAK, skipped.phase)
        assertEquals(0, skipped.completedFocus)
        assertFalse(skipped.running)
        assertEquals(5 * min, skipped.remainingMs)
    }

    @Test
    fun `reset restores full phase length`() {
        val started = engine.start(engine.initial(), nowMs = 0)
        val reset = engine.reset(started)
        assertEquals(Phase.FOCUS, reset.phase)
        assertFalse(reset.running)
        assertEquals(25 * min, reset.remainingMs)
    }

    @Test
    fun `start while running is a no-op`() {
        val started = engine.start(engine.initial(), nowMs = 0)
        assertEquals(started, engine.start(started, nowMs = 5 * min))
    }

    @Test
    fun `custom config is respected`() {
        val e = PomodoroEngine(PomodoroConfig(focusMin = 1, shortBreakMin = 2, longBreakMin = 3, longBreakEvery = 2))
        assertEquals(1 * min, e.initial().remainingMs)
        var s = e.onElapsed(e.start(e.initial(), 0), 1 * min)
        assertEquals(2 * min, s.remainingMs)
        s = e.onElapsed(e.start(s, 1 * min), 3 * min)
        s = e.onElapsed(e.start(s, 3 * min), 4 * min)
        assertEquals(Phase.LONG_BREAK, s.phase)
        assertEquals(3 * min, s.remainingMs)
    }
}

class ConfigChangeTest {
    private val min = 60_000L
    private val old = PomodoroEngine(PomodoroConfig())

    @Test
    fun `untouched paused phase takes new length`() {
        val new = PomodoroEngine(PomodoroConfig(focusMin = 50))
        assertEquals(50 * min, new.resizeIfUntouched(old.initial(), old).remainingMs)
    }

    @Test
    fun `paused phase whose own length changed restarts with new length`() {
        val paused = old.pause(old.start(old.initial(), 0), 15 * min)
        val new = PomodoroEngine(PomodoroConfig(focusMin = 1))
        val r = new.resizeIfUntouched(paused, old)
        assertEquals(1 * min, r.remainingMs)
        assertEquals(Phase.FOCUS, r.phase)
    }

    @Test
    fun `partly used paused phase is kept`() {
        val paused = old.pause(old.start(old.initial(), 0), 15 * min)
        val new = PomodoroEngine(PomodoroConfig(longBreakMin = 30))
        assertEquals(paused, new.resizeIfUntouched(paused, old))
    }

    @Test
    fun `running phase is kept`() {
        val running = old.start(old.initial(), 0)
        val new = PomodoroEngine(PomodoroConfig(focusMin = 50))
        assertEquals(running, new.resizeIfUntouched(running, old))
    }
}

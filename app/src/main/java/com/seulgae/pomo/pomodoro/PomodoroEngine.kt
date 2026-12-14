package com.seulgae.pomo.pomodoro

enum class Phase { FOCUS, SHORT_BREAK, LONG_BREAK }

data class PomodoroConfig(
    val focusMin: Int = 25,
    val shortBreakMin: Int = 5,
    val longBreakMin: Int = 15,
    val longBreakEvery: Int = 4,
)

/**
 * 실행 중이면 [endAtMs]가 기준이고, 정지 중이면 [remainingMs]가 남은 시간을 보존한다.
 * 시간은 모두 호출자가 넘기는 단조 증가 시각(elapsedRealtime 등)으로 계산한다.
 */
data class PomodoroState(
    val phase: Phase,
    val running: Boolean,
    val endAtMs: Long?,
    val remainingMs: Long,
    val completedFocus: Int,
)

class PomodoroEngine(private val config: PomodoroConfig) {

    fun lengthOf(phase: Phase): Long = 60_000L * when (phase) {
        Phase.FOCUS -> config.focusMin
        Phase.SHORT_BREAK -> config.shortBreakMin
        Phase.LONG_BREAK -> config.longBreakMin
    }

    fun initial(): PomodoroState = paused(Phase.FOCUS, completedFocus = 0)

    fun start(s: PomodoroState, nowMs: Long): PomodoroState =
        if (s.running) s else s.copy(running = true, endAtMs = nowMs + s.remainingMs)

    fun pause(s: PomodoroState, nowMs: Long): PomodoroState =
        if (!s.running) s else s.copy(running = false, endAtMs = null, remainingMs = remaining(s, nowMs))

    fun skip(s: PomodoroState): PomodoroState = paused(nextPhase(s.phase, s.completedFocus + 1), s.completedFocus)

    fun reset(s: PomodoroState): PomodoroState = paused(s.phase, s.completedFocus)

    /**
     * 설정이 바뀌었을 때: 정지 중이고 아직 손대지 않은(이전 설정의 전체 길이 그대로인) 단계만 새 길이로 맞춘다.
     */
    fun resizeIfUntouched(s: PomodoroState, previous: PomodoroEngine): PomodoroState =
        if (!s.running && s.remainingMs == previous.lengthOf(s.phase)) s.copy(remainingMs = lengthOf(s.phase)) else s

    fun remaining(s: PomodoroState, nowMs: Long): Long {
        val end = s.endAtMs
        return if (s.running && end != null) (end - nowMs).coerceAtLeast(0) else s.remainingMs
    }

    fun onElapsed(s: PomodoroState, nowMs: Long): PomodoroState {
        val end = s.endAtMs
        if (!s.running || end == null || nowMs < end) return s
        val completed = if (s.phase == Phase.FOCUS) s.completedFocus + 1 else s.completedFocus
        return paused(nextPhase(s.phase, completed), completed)
    }

    private fun nextPhase(current: Phase, focusCountIfFocusEnds: Int): Phase = when (current) {
        Phase.FOCUS ->
            if (focusCountIfFocusEnds % config.longBreakEvery.coerceAtLeast(1) == 0) Phase.LONG_BREAK
            else Phase.SHORT_BREAK
        Phase.SHORT_BREAK, Phase.LONG_BREAK -> Phase.FOCUS
    }

    private fun paused(phase: Phase, completedFocus: Int) = PomodoroState(
        phase = phase,
        running = false,
        endAtMs = null,
        remainingMs = lengthOf(phase),
        completedFocus = completedFocus,
    )
}

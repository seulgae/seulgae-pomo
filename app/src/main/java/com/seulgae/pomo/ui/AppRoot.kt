package com.seulgae.pomo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import com.seulgae.pomo.R
import kotlinx.coroutines.launch
import com.seulgae.pomo.data.Settings
import com.seulgae.pomo.data.SettingsRepository
import com.seulgae.pomo.pomodoro.PomodoroController

private enum class Tab { CLOCK, POMODORO }

private val AppColors = darkColorScheme(
    background = Color.Black,
    surface = Color.Black,
    primary = Color(0xFFC96A5A),
)

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val repo = remember { SettingsRepository(context) }
    val controller = remember { PomodoroController(context) }
    val settings by repo.settings.collectAsState(initial = Settings())
    val pomodoro by repo.pomodoroState.collectAsState(initial = null)
    val todayDate = rememberTodayDate()
    val today by remember { repo.todayCount(todayDate) }.collectAsState(initial = 0)

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(Tab.CLOCK) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    MaterialTheme(colorScheme = AppColors) {
        if (showSettings) {
            SettingsScreen(settings, repo, controller, onClose = { showSettings = false })
            return@MaterialTheme
        }
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    Tab.CLOCK -> ClockScreen(
                        settings,
                        onOpenSettings = { showSettings = true },
                        onBrightnessChange = { level ->
                            scope.launch { repo.update { it.copy(brightness = level, followSystemBrightness = false) } }
                        },
                    )
                    Tab.POMODORO -> Box(Modifier.fillMaxSize()) {
                        PomodoroScreen(pomodoro, settings, today, controller)
                        Text(
                            "⚙ " + stringResource(R.string.settings),
                            color = Color(0xFF9A9A9A),
                            fontSize = 16.sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(8.dp)
                                .clickable { showSettings = true }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .then(if (tab == Tab.POMODORO) Modifier.navigationBarsPadding() else Modifier),
            ) {
                TabItem(stringResource(R.string.tab_clock), tab == Tab.CLOCK, Modifier.weight(1f)) { tab = Tab.CLOCK }
                TabItem(stringResource(R.string.tab_pomodoro), tab == Tab.POMODORO, Modifier.weight(1f)) { tab = Tab.POMODORO }
            }
        }
    }
}

@Composable
private fun TabItem(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color(0xFF9A9A9A) else Color(0xFF3C3C3C),
        fontSize = 15.sp,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
    )
}

/**
 * 오늘 날짜. 화면이 보이는 동안 자정에 한 번만 깨어나 바뀌고, 화면에 돌아올 때마다 다시 확인한다.
 */
@Composable
private fun rememberTodayDate(): kotlinx.coroutines.flow.StateFlow<java.time.LocalDate> {
    val flow = remember { kotlinx.coroutines.flow.MutableStateFlow(java.time.LocalDate.now()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                val zone = java.time.ZoneId.systemDefault()
                flow.value = java.time.LocalDate.now(zone)
                kotlinx.coroutines.delay(com.seulgae.pomo.data.millisUntilNextMidnight(System.currentTimeMillis(), zone) + 1_000)
            }
        }
    }
    return flow
}

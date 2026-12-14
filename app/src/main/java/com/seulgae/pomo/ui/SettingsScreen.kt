package com.seulgae.pomo.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.seulgae.pomo.R
import com.seulgae.pomo.clock.MIN_BRIGHTNESS
import com.seulgae.pomo.data.Settings
import com.seulgae.pomo.data.SettingsRepository
import com.seulgae.pomo.pomodoro.PomodoroController
import kotlinx.coroutines.launch

private val Label = Color(0xFFCCCCCC)
private val Hint = Color(0xFF808080)

@Composable
fun SettingsScreen(
    settings: Settings,
    repo: SettingsRepository,
    controller: PomodoroController,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()
    fun edit(transform: (Settings) -> Settings, pomodoroChanged: Boolean = false) {
        scope.launch {
            val previous = repo.currentSettings().pomodoro
            repo.update(transform)
            if (pomodoroChanged) controller.onConfigChanged(previous)
        }
    }
    // 빠르게 여러 번 눌러도 누른 만큼 반영되도록 저장된 최신 값에 더한다.
    fun step(delta: Int, apply: (com.seulgae.pomo.pomodoro.PomodoroConfig, Int) -> com.seulgae.pomo.pomodoro.PomodoroConfig) =
        edit({ it.copy(pomodoro = apply(it.pomodoro, delta)) }, pomodoroChanged = true)
    val p = settings.pomodoro

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings), color = Label, fontSize = 22.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text(stringResource(R.string.close)) }
        }

        Section(stringResource(R.string.tab_pomodoro))
        Text(stringResource(R.string.pomodoro_settings_hint), color = Hint, fontSize = 12.sp)
        Stepper(stringResource(R.string.focus_minutes), p.focusMin, 1..180) { d -> step(d) { c, x -> c.copy(focusMin = (c.focusMin + x).coerceIn(1, 180)) } }
        Stepper(stringResource(R.string.short_break_minutes), p.shortBreakMin, 1..60) { d -> step(d) { c, x -> c.copy(shortBreakMin = (c.shortBreakMin + x).coerceIn(1, 60)) } }
        Stepper(stringResource(R.string.long_break_minutes), p.longBreakMin, 1..120) { d -> step(d) { c, x -> c.copy(longBreakMin = (c.longBreakMin + x).coerceIn(1, 120)) } }
        Stepper(stringResource(R.string.long_break_every), p.longBreakEvery, 1..12) { d -> step(d) { c, x -> c.copy(longBreakEvery = (c.longBreakEvery + x).coerceIn(1, 12)) } }

        Section(stringResource(R.string.tab_clock))
        Toggle(stringResource(R.string.use_24h), settings.use24h) { v -> edit({ it.copy(use24h = v) }) }
        Toggle(stringResource(R.string.show_seconds), settings.showSeconds, stringResource(R.string.show_seconds_hint)) { v -> edit({ it.copy(showSeconds = v) }) }
        Toggle(stringResource(R.string.follow_system_brightness), settings.followSystemBrightness, stringResource(R.string.follow_system_brightness_hint)) { v -> edit({ it.copy(followSystemBrightness = v) }) }
        if (!settings.followSystemBrightness) {
            Text(stringResource(R.string.brightness), color = Label, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp))
            Text(stringResource(R.string.brightness_swipe_hint), color = Hint, fontSize = 12.sp)
            var brightness by remember(settings.brightness) { mutableStateOf(settings.brightness) }
            Slider(
                value = brightness,
                onValueChange = { brightness = it },
                onValueChangeFinished = { edit({ it.copy(brightness = brightness) }) },
                valueRange = MIN_BRIGHTNESS..1f,
            )
        }
        Toggle(stringResource(R.string.dim_at_night), settings.dimAtNight, stringResource(R.string.dim_at_night_hint)) { v -> edit({ it.copy(dimAtNight = v) }) }
        Toggle(stringResource(R.string.charging_only), settings.keepOnOnlyWhenCharging, stringResource(R.string.charging_only_hint)) { v -> edit({ it.copy(keepOnOnlyWhenCharging = v) }) }

        Section(stringResource(R.string.battery))
        BatteryOptimization()
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun Section(title: String) {
    Text(title, color = Hint, fontSize = 13.sp, modifier = Modifier.padding(top = 24.dp, bottom = 4.dp))
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = { onStep(-1) }, enabled = value > range.first) { Text("−") }
        Text("$value", color = Label, fontSize = 18.sp, modifier = Modifier.width(52.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        OutlinedButton(onClick = { onStep(1) }, enabled = value < range.last) { Text("+") }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Label, fontSize = 16.sp)
            if (hint != null) Text(hint, color = Hint, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** 배터리 최적화 제외 안내. 강제하지 않고 시스템 설정 화면을 열어 주기만 한다. */
@Composable
private fun BatteryOptimization() {
    val context = LocalContext.current
    var ignoring by remember { mutableStateOf(isIgnoringOptimizations(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { ignoring = isIgnoringOptimizations(context) }
    }
    Text(
        stringResource(if (ignoring) R.string.battery_opt_off else R.string.battery_opt_on),
        color = Label,
        fontSize = 15.sp,
    )
    Text(stringResource(R.string.battery_opt_hint), color = Hint, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
    Row(horizontalArrangement = Arrangement.Start) {
        OutlinedButton(onClick = {
            try {
                context.startActivity(Intent(ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: android.content.ActivityNotFoundException) {
            }
        }) { Text(stringResource(R.string.open_battery_settings)) }
    }
}

@SuppressLint("BatteryLife")
private fun isIgnoringOptimizations(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

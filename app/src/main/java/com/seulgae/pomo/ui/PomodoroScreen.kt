package com.seulgae.pomo.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.seulgae.pomo.R
import com.seulgae.pomo.pomodoro.Phase
import com.seulgae.pomo.pomodoro.PomodoroController
import com.seulgae.pomo.pomodoro.PomodoroEngine
import com.seulgae.pomo.pomodoro.PomodoroState
import com.seulgae.pomo.pomodoro.Notifier
import com.seulgae.pomo.data.Settings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val FocusColor = Color(0xFFC96A5A)
private val BreakColor = Color(0xFF5A9C82)

@Composable
fun PomodoroScreen(
    state: PomodoroState?,
    settings: Settings,
    todayCount: Int,
    controller: PomodoroController,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember(settings.pomodoro) { PomodoroEngine(settings.pomodoro) }
    val s = state ?: engine.initial()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // 화면이 보일 때: 알람이 늦었거나 누락됐으면 여기서 마무리하고, 권한 상태를 다시 확인한다.
    val notifier = remember { Notifier(context) }
    var canAlert by remember { mutableStateOf(true) }
    var exactAllowed by remember { mutableStateOf(true) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            canAlert = notifier.canAlert()
            exactAllowed = controller.canScheduleExact()
            controller.completeIfElapsed()
        }
    }

    // 남은 시간 표시는 화면이 보이고 실행 중일 때만 1초 단위로 갱신.
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(s.running, s.endAtMs, lifecycle) {
        now = SystemClock.elapsedRealtime()
        if (!s.running) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = SystemClock.elapsedRealtime()
                val left = engine.remaining(s, now)
                if (left <= 0) {
                    controller.completeIfElapsed()
                    break
                }
                delay((left % 1000).takeIf { it > 0 } ?: 1000)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canAlert = notifier.canAlert()
        scope.launch { controller.start() }
    }
    fun onStart() {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else scope.launch { controller.start() }
    }

    val remainingMs = engine.remaining(s, now)
    val totalSec = ((remainingMs + 999) / 1000).toInt()
    val accent = if (s.phase == Phase.FOCUS) FocusColor else BreakColor
    val phaseText = stringResource(
        when (s.phase) {
            Phase.FOCUS -> R.string.phase_focus
            Phase.SHORT_BREAK -> R.string.phase_short_break
            Phase.LONG_BREAK -> R.string.phase_long_break
        },
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val timeSize = (minOf(maxWidth.value, maxHeight.value * 1.6f) / 5 * 1.4f)
        Column(
            modifier = Modifier.align(Alignment.Center).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(phaseText, color = accent, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text(
                "%02d:%02d".format(totalSec / 60, totalSec % 60),
                color = Color(0xFFD0D0D0),
                fontSize = timeSize.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                softWrap = false,
            )
            Text(stringResource(R.string.today_count, todayCount), color = Color(0xFF7A7A7A), fontSize = 16.sp)
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { scope.launch { controller.reset() } }) {
                    Text(stringResource(R.string.reset), color = Color(0xFFAAAAAA))
                }
                Button(
                    onClick = { if (s.running) scope.launch { controller.pause() } else onStart() },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                ) {
                    Text(stringResource(if (s.running) R.string.pause else R.string.start), fontSize = 18.sp)
                }
                OutlinedButton(onClick = { scope.launch { controller.skip() } }) {
                    Text(stringResource(R.string.skip), color = Color(0xFFAAAAAA))
                }
            }
            if (!canAlert) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.notification_denied_hint), color = Color(0xFFB08A50), fontSize = 13.sp)
            }
            if (!exactAllowed) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.exact_alarm_warning), color = Color(0xFFB08A50), fontSize = 13.sp)
            }
        }
        Box(Modifier.align(Alignment.TopCenter))
    }
}

package com.seulgae.pomo.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.seulgae.pomo.R
import com.seulgae.pomo.clock.adjustBrightness
import com.seulgae.pomo.clock.clockBrightness
import com.seulgae.pomo.clock.formatTime
import com.seulgae.pomo.clock.nextTickDelayMs
import com.seulgae.pomo.clock.pixelShift
import com.seulgae.pomo.data.Settings
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val ClockText = Color(0xFF8C8C8C)
private val DimText = Color(0xFF4A4A4A)

/**
 * 탁상시계. 순수 검정 배경, 애니메이션 없음.
 * 표시가 바뀌는 순간(다음 분 또는 다음 초 경계)에만 한 번 깨어나 다시 그리고,
 * 화면이 보이지 않으면 갱신을 멈춘다.
 */
@Composable
fun ClockScreen(settings: Settings, onOpenSettings: () -> Unit, onBrightnessChange: (Float) -> Unit) {
    val nowMs = rememberClockTime(settings.showSeconds)
    val zone = ZoneId.systemDefault()
    val t = Instant.ofEpochMilli(nowMs).atZone(zone)

    val charging = rememberIsCharging(settings.keepOnOnlyWhenCharging)
    val keepOn = !settings.keepOnOnlyWhenCharging || charging
    // 쓸어서 조절하는 동안의 밝기. 손을 떼면 저장한다.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val brightness = dragging
        ?: clockBrightness(settings.brightness, settings.dimAtNight, t.hour, settings.followSystemBrightness)
    KeepScreenOn(enabled = keepOn, brightness = brightness)
    HideSystemBars()

    val (dx, dy) = pixelShift(t.hour * 60 + t.minute, rangePx = 6)
    val date = remember(t.toLocalDate()) {
        t.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(settings.brightness) {
                detectVerticalDragGestures(
                    onDragStart = { dragging = settings.brightness },
                    onDragEnd = { dragging?.let(onBrightnessChange); dragging = null },
                    onDragCancel = { dragging?.let(onBrightnessChange); dragging = null },
                ) { change, dragAmount ->
                    change.consume()
                    val current = dragging ?: settings.brightness
                    dragging = adjustBrightness(current, -dragAmount / size.height)
                }
            },
    ) {
        val landscape = maxWidth > maxHeight
        val chars = if (settings.showSeconds) 8 else 5
        val timeSize = (maxWidth.value / chars * if (landscape) 1.55f else 1.45f)
            .coerceAtMost(maxHeight.value * 0.55f)

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(dx.dp, dy.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = formatTime(t.hour, t.minute, t.second, settings.use24h, settings.showSeconds),
                color = ClockText,
                fontSize = timeSize.sp,
                fontWeight = FontWeight.Light,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
            )
            Text(text = date, color = DimText, fontSize = (timeSize * 0.14f).coerceAtLeast(14f).sp)
        }

        dragging?.let { level ->
            Text(
                text = stringResource(R.string.brightness_percent, (level * 100).toInt().coerceAtLeast(1)),
                color = ClockText,
                fontSize = 18.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp),
            )
        }

        Text(
            text = "⚙ " + stringResource(R.string.settings),
            color = Color(0xFF6A6A6A),
            fontSize = 15.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clickable(onClick = onOpenSettings)
                .padding(16.dp),
        )
    }
}

/**
 * 현재 시각(epoch ms). 다음 표시 변경 시점까지 delay로 잠들었다가 한 번 갱신한다.
 * 시스템 시간/시간대가 바뀌면 즉시 다시 계산한다. 화면이 STARTED 미만이면 멈춘다.
 */
@Composable
private fun rememberClockTime(showSeconds: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var timeChanged by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                timeChanged++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(showSeconds, timeChanged, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val current = System.currentTimeMillis()
                now = current
                delay(nextTickDelayMs(current, showSeconds))
            }
        }
    }
    return now
}

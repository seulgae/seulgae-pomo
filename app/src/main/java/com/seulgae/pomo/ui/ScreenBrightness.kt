package com.seulgae.pomo.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 이 화면이 보이는 동안만 화면을 켜 두고 밝기를 낮춘다. WakeLock 없이 창 플래그만 쓴다.
 * 화면을 떠나면 원래 밝기와 시스템 바를 되돌린다.
 */
@Composable
fun KeepScreenOn(enabled: Boolean, brightness: Float) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity, enabled, brightness) {
        val window = activity.window
        val previous = window.attributes.screenBrightness
        if (enabled) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = brightness }
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply { screenBrightness = previous }
        }
    }
}

/** 시계 화면에서 상태바/내비게이션바를 숨겨 화면 전체를 검게 둔다. 화면 끝을 쓸면 잠깐 나타난다. */
@Composable
fun HideSystemBars() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** 충전 연결 여부. [watch]가 false면 수신기를 등록하지 않는다. 연결/해제 순간에만 깨어난다. */
@Composable
fun rememberIsCharging(watch: Boolean): Boolean {
    val context = LocalContext.current
    var charging by remember { mutableStateOf(false) }
    DisposableEffect(context, watch) {
        if (!watch) return@DisposableEffect onDispose { }
        charging = isPluggedNow(context)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                charging = i.action == Intent.ACTION_POWER_CONNECTED
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return charging
}

private fun isPluggedNow(context: Context): Boolean {
    val sticky = ContextCompat.registerReceiver(
        context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    return (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
}

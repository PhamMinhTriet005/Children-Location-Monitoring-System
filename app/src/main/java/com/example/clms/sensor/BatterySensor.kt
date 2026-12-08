package com.example.clms.sensor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlin.math.roundToInt

/**
 * Observes device battery percentage (`0..100`) via `ACTION_BATTERY_CHANGED`.
 */
class BatterySensor(
    private val context: Context
) {
    private var onBatteryChanged: ((Int) -> Unit)? = null
    private var receiver: BroadcastReceiver? = null

    fun setOnBatteryChangedListener(listener: (Int) -> Unit) {
        onBatteryChanged = listener
    }

    @Deprecated(
        message = "Use setOnBatteryChangedListener",
        replaceWith = ReplaceWith("setOnBatteryChangedListener(listener)")
    )
    fun setonBatteryChanged(listener: (Float) -> Unit) {
        onBatteryChanged = { percentage -> listener(percentage.toFloat()) }
    }

    fun startListening() {
        if (receiver != null) {
            return
        }
        val batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level < 0 || scale <= 0) {
                    return
                }
                val percentage = ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
                onBatteryChanged?.invoke(percentage)
            }
        }
        receiver = batteryReceiver
        val stickyIntent = context.registerReceiver(
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        if (stickyIntent != null) {
            batteryReceiver.onReceive(context, stickyIntent)
        }
    }

    fun stopListening() {
        val current = receiver ?: return
        runCatching { context.unregisterReceiver(current) }
        receiver = null
    }
}

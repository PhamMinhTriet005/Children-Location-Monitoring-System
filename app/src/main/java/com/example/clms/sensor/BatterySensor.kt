package com.example.clms.sensor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.util.Objects

class BatterySensor(
    private val context: Context
) {
    protected var onBatteryChanged: ((Float) -> Unit)? = null

    private var receiver: BroadcastReceiver? = null

    fun setonBatteryChanged(listener: (Float) -> Unit) {
        onBatteryChanged = listener
    }

    fun startListening() {
        if(receiver != null) {
            return
        }

        receiver = object : BroadcastReceiver() {
            override fun onReceive(p0: Context?, p1: Intent?) {
                p1?.let {
                    val level: Int = it.getIntExtra(BatteryManager.EXTRA_LEVEL,-1)
                    val scale: Int = it.getIntExtra(BatteryManager.EXTRA_SCALE,-1)
                    val batteryPercentage = level*100/scale.toFloat()
                    onBatteryChanged?.invoke(batteryPercentage)
                }

            }

        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        context.registerReceiver(receiver,filter)
    }
    fun stopListening() {
        if (receiver == null) {
            return
        }
        receiver?.let {
            context.unregisterReceiver(it)
        }
        receiver = null
    }


}
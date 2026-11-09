package com.example.clms

import android.content.Context
import android.os.BatteryManager
import android.os.Bundle
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.clms.sensor.AccelerometerSensor
import com.example.clms.sensor.BatterySensor

class DeviceDashboard : AppCompatActivity() {
    lateinit var tvX: TextView
    lateinit var tvY: TextView
    lateinit var tvZ: TextView
    lateinit var tvBattery: TextView
    var lastTime: Long = 0L
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.device_dashboard)

        tvX = findViewById(R.id.tvX)
        tvY = findViewById(R.id.tvY)
        tvZ = findViewById(R.id.tvZ)
        tvBattery = findViewById(R.id.tvBattery)

        val battery = BatterySensor(this)
        battery.startListening()
        battery.setonBatteryChanged {
            value -> tvBattery.text = value.toString().plus("%")
        }

        val accelerometerSensor = AccelerometerSensor(this)
        accelerometerSensor.startListening()
        accelerometerSensor.setonSensorValueChanged { values ->
            var currentTime = System.currentTimeMillis()
            if (currentTime - lastTime >= 1000) {
                tvX.text = values[0].toString()
                tvY.text = values[1].toString()
                tvZ.text = values[2].toString()

                lastTime = currentTime
            }




        }




    }




}
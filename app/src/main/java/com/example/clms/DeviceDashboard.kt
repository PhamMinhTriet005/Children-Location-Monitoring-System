package com.example.clms

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.clms.sensor.AccelerometerSensor
import com.example.clms.sensor.BatterySensor
import com.example.clms.service.ForegroundOnlyLocationService
import com.example.clms.service.LocationService
import java.math.BigDecimal
import java.math.RoundingMode

class DeviceDashboard : AppCompatActivity() {
    lateinit var tvX: TextView
    lateinit var tvY: TextView
    lateinit var tvZ: TextView
    lateinit var tvBattery: TextView
    lateinit var tvLocation: TextView
    var lastTime: Long = 0L
    @RequiresPermission(anyOf =
        [android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION])
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.device_dashboard)

        tvX = findViewById(R.id.tvX)
        tvY = findViewById(R.id.tvY)
        tvZ = findViewById(R.id.tvZ)
        tvLocation= findViewById(R.id.tvLocation)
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
                tvX.text = "%.4f".format(values[0]).trimEnd('0').trimEnd('.')
                tvY.text = "%.4f".format(values[1]).trimEnd('0').trimEnd('.')
                tvZ.text = "%.4f".format(values[2]).trimEnd('0').trimEnd('.')

                lastTime = currentTime
            }

        }

        val locationService = LocationService(this)
        locationService.setCallBack { location ->

            tvLocation.text = "Latitude:${location.latitude}," +
                    "Longitude:${location.longitude},TimeStamp:${location.time}," +
                    "Accuracy:${location.accuracy}"
            Log.d("Dashboard","${tvLocation.text}")
         }
        locationService.getLatestLocation()

        if(ContextCompat
            .checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED ) {
            Log.i("Device Dashboard","NOTIFICATION GRANTED")

        } else {
            if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    0

                )
        }

        fun startLocationMonitoring(){
            val intent = Intent(this, ForegroundOnlyLocationService::class.java).apply {
                action = ForegroundOnlyLocationService.Action.START.name
            }
            ContextCompat.startForegroundService(this,intent)
        }

        fun stopLocationMonitoring(){
            val intent = Intent(this, ForegroundOnlyLocationService::class.java).apply {
                action = ForegroundOnlyLocationService.Action.STOP.name
            }
            startService(intent)


        }
        tvLocation.setOnClickListener {
            Log.i("Device","Start Foreground")
            startLocationMonitoring()

        }

        tvBattery.setOnClickListener {
            stopLocationMonitoring()
        }



    }




}
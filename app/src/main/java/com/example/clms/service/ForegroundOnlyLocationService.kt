package com.example.clms.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import com.example.clms.R
import com.example.clms.sensor.BatterySensor
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

private const val interval = 2000L


private const val fastestInterval = 1000L

class ForegroundOnlyLocationService: Service() {

    private lateinit var fusedLocationProviderClient: FusedLocationProviderClient
    private lateinit var locationRequest: LocationRequest
    private lateinit var locationCallback: LocationCallback

    private lateinit var battery: BatterySensor
    private  var percentage: String? = null
    private var currentLocation: String = "Tracking location..."
    private lateinit var client: MQTTSender

    override fun onBind(p0: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        fusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(this)

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(p0: LocationResult) {
                for (location in p0.locations) {
                    onNewLocationReceived(location)
                }
            }
        }
        battery = BatterySensor(this)
        battery.setonBatteryChanged {
            value -> percentage = value.toString().plus("%")
        }
        client = MQTTSender(context = this)


    }
    @RequiresPermission(anyOf = [
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.ACCESS_FINE_LOCATION]
    )
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Action.START.name -> startForegoundService()
            Action.STOP.name -> stopForegroundService()
        }
        return START_STICKY
    }
    @RequiresPermission(anyOf = [
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.ACCESS_FINE_LOCATION]
    )
    fun startForegoundService() {
        battery.startListening()
        createNotificationChannel()
        val notification = createNotification()

        startForeground(1001,notification)
        startLocationUpdates()

    }
    
    private fun stopForegroundService() {
        fusedLocationProviderClient.removeLocationUpdates(locationCallback)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    
    private fun onNewLocationReceived(location: Location) {
        currentLocation = "Lat: ${location.latitude}, Lng: ${location.longitude}\n" +
                "Accuracy: ${location.accuracy}m | Speed: ${location.speed}m/s\n" +
                "Altitude: ${location.altitude}\n" +
                "Time: ${location.time}" +
                "Device ID: ${Settings.Secure.ANDROID_ID}\n" +
                "Battery: $percentage"
        client.sendTelemetry(location.time,location.latitude,location.longitude,location.altitude,location.speed,percentage)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(1001,createNotification())
    }
    @RequiresPermission(anyOf = [


        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.ACCESS_FINE_LOCATION]
    )
    private fun startLocationUpdates() {
        fusedLocationProviderClient.lastLocation.addOnSuccessListener {
            location ->
            location?.let { onNewLocationReceived(it) }
        }
        locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, interval).setMinUpdateIntervalMillis(
            fastestInterval
        ).build()

        fusedLocationProviderClient.requestLocationUpdates(locationRequest,locationCallback, Looper.getMainLooper())
    }
    fun createNotification(): Notification {
        return NotificationCompat.Builder(this,"location_service")
            .setContentTitle("Location Service")
            .setSmallIcon(R.drawable.hcmut)
            .setContentText(currentLocation)
            .setStyle(NotificationCompat.BigTextStyle().bigText(currentLocation))
            .setOngoing(true)
            .build()
    }
    fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "location_service",
                "Location Monitoring Service",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }

    }

    override fun onDestroy() {
        client.release()
        battery.stopListening()
        fusedLocationProviderClient.removeLocationUpdates(locationCallback)
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()

    }
    
    enum class Action {

        START,STOP
    }


}
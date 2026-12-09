package com.example.clms.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.clms.R
import com.example.clms.data.local.SessionStore
import com.example.clms.data.mqtt.MqttPayloadBuilder
import com.example.clms.data.mqtt.MqttTelemetryClient
import com.example.clms.data.remote.ClmsApiClient
import com.example.clms.domain.model.ClmsApiException
import com.example.clms.domain.model.ConnectionConfig
import com.example.clms.domain.model.LocationSample
import com.example.clms.domain.model.LocationSource
import com.example.clms.domain.model.NetworkStatus
import com.example.clms.domain.model.PairedDeviceSession
import com.example.clms.domain.validation.ActivityClassifier
import com.example.clms.domain.validation.TelemetryValidator
import com.example.clms.permission.PermissionHelper
import com.example.clms.sensor.AccelerometerSensor
import com.example.clms.sensor.BatterySensor
import com.example.clms.sensor.NetworkMonitor
import com.example.clms.ui.devicedashboard.DeviceDashboardActivity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that collects GPS, accelerometer, battery, and network telemetry from the
 * child's phone, validates it against backend rules, and streams it over TLS MQTT QoS 1 with
 * automatic HTTP fallback and stationary heartbeat support.
 */
class LocationTrackingService : Service() {

    enum class Action {
        START,
        STOP,
        SEND_SOS
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var sessionStore: SessionStore
    private lateinit var apiClient: ClmsApiClient
    private lateinit var mqttClient: MqttTelemetryClient
    private val payloadBuilder = MqttPayloadBuilder()
    private val telemetryValidator = TelemetryValidator()

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private lateinit var batterySensor: BatterySensor
    private lateinit var accelerometerSensor: AccelerometerSensor
    private lateinit var networkMonitor: NetworkMonitor

    private var heartbeatJob: Job? = null
    private var mqttStateJob: Job? = null
    private var isTrackingActive = false

    @Volatile
    private var latestValidSample: LocationSample? = null

    @Volatile
    private var lastSentSample: LocationSample? = null

    @Volatile
    private var lastSentEpochMs: Long = 0L

    @Volatile
    private var latestBatteryLevel: Int? = null

    @Volatile
    private var latestLinearAccel: Float = 0f

    @Volatile
    private var latestNetworkStatus: NetworkStatus = NetworkStatus.ONLINE

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sessionStore = SessionStore(this)
        apiClient = ClmsApiClient(baseUrlProvider = { sessionStore.getConnectionConfig().apiBaseUrl })
        mqttClient = MqttTelemetryClient(this, payloadBuilder)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        batterySensor = BatterySensor(this)
        accelerometerSensor = AccelerometerSensor(this)
        networkMonitor = NetworkMonitor(this)

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (location in result.locations) {
                    handleIncomingLocation(location)
                }
            }
        }

        batterySensor.setOnBatteryChangedListener { level ->
            latestBatteryLevel = level
            TrackingRepository.updateBattery(level)
        }
        accelerometerSensor.setOnSensorValueChangedListener { values ->
            if (values.size >= 3) {
                val x = values[0]
                val y = values[1]
                val z = values[2]
                val linear = ActivityClassifier.computeLinearAcceleration(x, y, z)
                latestLinearAccel = linear
                val activity = ActivityClassifier.classify(
                    speedMps = latestValidSample?.speedMps,
                    linearAcceleration = linear
                )
                TrackingRepository.updateAccelerometer(x, y, z, linear, activity)
            }
        }
        networkMonitor.setOnNetworkStatusChangedListener { status ->
            latestNetworkStatus = status
            TrackingRepository.updateNetwork(status)
        }

        mqttStateJob = serviceScope.launch {
            mqttClient.connectionState.collectLatest { state ->
                TrackingRepository.updateMqttState(state)
                if (isTrackingActive) {
                    updateNotification()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Action.START.name -> startTracking()
            Action.STOP.name -> stopTracking()
            Action.SEND_SOS.name -> sendSosAlert()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopSensorsAndLocation()
        heartbeatJob?.cancel()
        mqttStateJob?.cancel()
        mqttClient.release()
        serviceScope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun startTracking() {
        val paired = sessionStore.getPairedDevice()
        if (paired == null) {
            TrackingRepository.updateTrackingState(false, "Register this device first")
            stopSelf()
            return
        }
        if (!PermissionHelper.hasLocationPermission(this)) {
            TrackingRepository.updateTrackingState(false, "Location permission required")
            stopSelf()
            return
        }
        if (isTrackingActive) {
            return
        }

        isTrackingActive = true
        TrackingRepository.updatePairedDevice(paired)
        TrackingRepository.updateTrackingState(true, "Connecting to MQTT broker...")

        createNotificationChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification("Starting location monitoring..."),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        )

        batterySensor.startListening()
        accelerometerSensor.startListening()
        networkMonitor.startListening()
        requestFusedLocationUpdates()

        val config = sessionStore.getConnectionConfig()
        serviceScope.launch {
            mqttClient.connect(config, paired.deviceId)
        }
        startHeartbeatLoop(paired, config)
    }

    private fun stopTracking() {
        isTrackingActive = false
        heartbeatJob?.cancel()
        heartbeatJob = null
        stopSensorsAndLocation()
        serviceScope.launch {
            mqttClient.disconnect()
        }
        TrackingRepository.updateTrackingState(false, "Tracking stopped")
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopSensorsAndLocation() {
        runCatching { fusedLocationClient.removeLocationUpdates(locationCallback) }
        batterySensor.stopListening()
        accelerometerSensor.stopListening()
        networkMonitor.stopListening()
    }

    @SuppressLint("MissingPermission")
    private fun requestFusedLocationUpdates() {
        if (!PermissionHelper.hasLocationPermission(this)) {
            return
        }
        val config = sessionStore.getConnectionConfig()
        val intervalMs = config.telemetryIntervalMs.coerceAtLeast(MIN_INTERVAL_MS)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(MIN_INTERVAL_MS)
            .build()

        fusedLocationClient.lastLocation.addOnSuccessListener { cached ->
            if (cached != null) {
                handleIncomingLocation(cached)
            }
        }
        fusedLocationClient.requestLocationUpdates(
            request,
            locationCallback,
            Looper.getMainLooper()
        )
    }

    private fun handleIncomingLocation(location: Location) {
        val sample = LocationSample(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 10f,
            altitudeMeters = if (location.hasAltitude()) location.altitude else null,
            speedMps = if (location.hasSpeed()) location.speed else null,
            timestampEpochMs = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
            source = LocationSource.FUSED
        )
        when (val result = telemetryValidator.validate(sample, lastSentSample)) {
            is TelemetryValidator.Result.Rejected -> {
                Log.d(TAG, "Filtered location sample: ${result.reason}")
                TrackingRepository.updateStatusMessage(result.reason)
            }

            is TelemetryValidator.Result.Valid -> {
                val valid = result.normalizedSample
                latestValidSample = valid
                val activity = ActivityClassifier.classify(valid.speedMps, latestLinearAccel)
                TrackingRepository.updateLocation(
                    latitude = valid.latitude,
                    longitude = valid.longitude,
                    accuracyMeters = valid.accuracyMeters,
                    speedMps = valid.speedMps,
                    altitudeMeters = valid.altitudeMeters,
                    activity = activity
                )
                val paired = sessionStore.getPairedDevice() ?: return
                serviceScope.launch {
                    publishSample(paired, valid, activity)
                }
            }
        }
    }

    private fun startHeartbeatLoop(paired: PairedDeviceSession, config: ConnectionConfig) {
        heartbeatJob?.cancel()
        heartbeatJob = serviceScope.launch {
            while (isActive && isTrackingActive) {
                delay(ConnectionConfig.DEFAULT_HEARTBEAT_INTERVAL_MS)
                val sample = latestValidSample ?: continue
                val now = System.currentTimeMillis()
                if (now - lastSentEpochMs >= ConnectionConfig.DEFAULT_HEARTBEAT_INTERVAL_MS) {
                    val heartbeatSample = sample.copy(timestampEpochMs = now)
                    val activity = ActivityClassifier.classify(
                        heartbeatSample.speedMps,
                        latestLinearAccel
                    )
                    publishSample(paired, heartbeatSample, activity, config)
                }
            }
        }
    }

    private suspend fun publishSample(
        paired: PairedDeviceSession,
        sample: LocationSample,
        activity: String,
        config: ConnectionConfig = sessionStore.getConnectionConfig()
    ) {
        val nowMs = maxOf(sample.timestampEpochMs, lastSentSample?.timestampEpochMs ?: 0L)
        val normalizedSample = sample.copy(timestampEpochMs = nowMs)
        val payload = payloadBuilder.buildTelemetryPayload(
            session = paired,
            sample = normalizedSample,
            batteryLevel = latestBatteryLevel,
            networkStatus = latestNetworkStatus,
            activity = activity,
            hmacSecret = config.telemetryHmacSecret,
            timestampEpochMs = nowMs
        )

        var transport = "MQTT"
        val mqttResult = if (mqttClient.isConnected) {
            mqttClient.publishTelemetry(payload)
        } else {
            mqttClient.connect(config, paired.deviceId)
            if (mqttClient.isConnected) {
                mqttClient.publishTelemetry(payload)
            } else {
                Result.failure(IllegalStateException("MQTT offline"))
            }
        }

        val finalResult = if (mqttResult.isSuccess) {
            mqttResult
        } else {
            transport = "HTTP"
            apiClient.sendTelemetryHttp(payload, paired.deviceToken).map { }
        }

        if (finalResult.isSuccess) {
            lastSentSample = normalizedSample
            lastSentEpochMs = System.currentTimeMillis()
            TrackingRepository.recordPacketSent(payload.timestamp, transport)
            updateNotification()
        } else {
            val failure = finalResult.exceptionOrNull()
            val apiError = failure as? ClmsApiException
            if (apiError?.errorCode == "DEVICE_NOT_LINKED" ||
                apiError?.errorCode == "INVALID_DEVICE_CREDENTIALS"
            ) {
                sessionStore.clearPairedDevice()
                TrackingRepository.updatePairedDevice(null)
                TrackingRepository.updateTrackingState(
                    false,
                    "Device unlinked or revoked — re-registration required"
                )
                stopTracking()
                return
            }
            val error = failure?.message ?: "Delivery failed"
            TrackingRepository.updateStatusMessage("Send failed: $error")
        }
    }

    private fun sendSosAlert() {
        val paired = sessionStore.getPairedDevice()
        if (paired == null) {
            TrackingRepository.updateSosStatus("SOS failed: device not paired")
            return
        }
        val config = sessionStore.getConnectionConfig()
        val currentSample = latestValidSample
        val sosPayload = payloadBuilder.buildSosPayload(
            session = paired,
            sample = currentSample
        )

        TrackingRepository.updateSosStatus("Sending SOS...")
        serviceScope.launch {
            val mqttResult = if (mqttClient.isConnected) {
                mqttClient.publishSos(sosPayload)
            } else {
                Result.failure(IllegalStateException("MQTT not connected"))
            }

            val finalResult = if (mqttResult.isSuccess) {
                Result.success("MQTT")
            } else {
                apiClient.sendSosHttp(sosPayload, paired.deviceToken).map { "HTTP" }
            }

            finalResult.onSuccess { via ->
                TrackingRepository.updateSosStatus("SOS sent via $via at ${sosPayload.timestamp}")
            }.onFailure { err ->
                val apiError = err as? ClmsApiException
                if (apiError?.errorCode == "DEVICE_NOT_LINKED" ||
                    apiError?.errorCode == "INVALID_DEVICE_CREDENTIALS"
                ) {
                    sessionStore.clearPairedDevice()
                    TrackingRepository.updatePairedDevice(null)
                    stopTracking()
                }
                TrackingRepository.updateSosStatus("SOS failed: ${err.message}")
            }

            if (!isTrackingActive) {
                stopSelf()
            }
        }
    }

    private fun updateNotification() {
        val snapshot = TrackingRepository.snapshot.value
        val coordsText = if (snapshot.latitude != null && snapshot.longitude != null) {
            "%.5f, %.5f (±%.0fm)".format(
                snapshot.latitude,
                snapshot.longitude,
                snapshot.accuracyMeters ?: 0f
            )
        } else {
            "Acquiring GPS fix..."
        }
        val text = "${snapshot.pairedDevice?.childFullName ?: "Child"} • " +
            "MQTT: ${snapshot.mqttState.name} • Packets: ${snapshot.packetsSent}\n$coordsText"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(contentText: String): Notification {
        val launchIntent = Intent(this, DeviceDashboardActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "CLMS Location Monitoring",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "LocationTrackingService"
        private const val CHANNEL_ID = "clms_location_service"
        private const val NOTIFICATION_ID = 1001
        private const val MIN_INTERVAL_MS = 1000L

        fun startIntent(context: Context): Intent {
            return Intent(context, LocationTrackingService::class.java).apply {
                action = Action.START.name
            }
        }

        fun stopIntent(context: Context): Intent {
            return Intent(context, LocationTrackingService::class.java).apply {
                action = Action.STOP.name
            }
        }

        fun sosIntent(context: Context): Intent {
            return Intent(context, LocationTrackingService::class.java).apply {
                action = Action.SEND_SOS.name
            }
        }
    }
}

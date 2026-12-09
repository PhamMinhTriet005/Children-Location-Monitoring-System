package com.example.clms.ui.devicedashboard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.clms.R
import com.example.clms.data.local.SessionStore
import com.example.clms.data.remote.ClmsApiClient
import com.example.clms.databinding.ActivityDeviceDashboardBinding
import com.example.clms.domain.model.MqttConnectionState
import com.example.clms.domain.model.TrackingSnapshot
import com.example.clms.permission.PermissionHelper
import com.example.clms.service.LocationTrackingService
import com.example.clms.service.TrackingRepository
import com.example.clms.ui.common.ClmsDialogs
import com.example.clms.ui.common.DeviceRegistrationGuard
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Detailed device telemetry screen displaying live accelerometer, battery, network, GPS, MQTT
 * connection status, Start/Stop foreground tracking controls, and SOS emergency trigger.
 */
class DeviceDashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDeviceDashboardBinding
    private lateinit var sessionStore: SessionStore
    private lateinit var apiClient: ClmsApiClient

    private var targetChildId: String? = null
    private var targetChildName: String = "Your device"
    private var targetDeviceId: String? = null
    private var targetDeviceType: String = "PHONE"
    private var isLocalDevice: Boolean = true
    private var lastShownSosStatus: String? = null

    private val permissionLauncher =
        PermissionHelper.registerPermissionLauncher(this) { grantedLocation, _ ->
            if (grantedLocation) {
                startLocationMonitoring()
            } else {
                ClmsDialogs.showInfoDialog(
                    this,
                    "Location Permission Required",
                    "Please grant location permission so this child device can report its location."
                )
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityDeviceDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        sessionStore = SessionStore(this)
        apiClient = ClmsApiClient(baseUrlProvider = { sessionStore.getConnectionConfig().apiBaseUrl })

        readExtras()
        setupToolbar()
        setupActions()

        if (isLocalDevice) {
            observeLocalTracking()
        } else {
            configureRemoteView()
            fetchRemoteLatestLocation()
        }
    }

    override fun onResume() {
        super.onResume()
        DeviceRegistrationGuard.ensureRegisteredOrRedirect(this, sessionStore)
    }

    private fun readExtras() {
        val paired = sessionStore.getPairedDevice()
        targetChildId = intent.getStringExtra(EXTRA_CHILD_ID) ?: paired?.childId
        targetChildName = intent.getStringExtra(EXTRA_CHILD_NAME)
            ?: paired?.childFullName
            ?: getString(R.string.your_device_title)
        targetDeviceId = intent.getStringExtra(EXTRA_DEVICE_ID) ?: paired?.deviceId
        targetDeviceType = intent.getStringExtra(EXTRA_DEVICE_TYPE) ?: paired?.deviceType ?: "PHONE"
        isLocalDevice = if (intent.hasExtra(EXTRA_IS_LOCAL_DEVICE)) {
            intent.getBooleanExtra(EXTRA_IS_LOCAL_DEVICE, true)
        } else {
            paired != null
        }
    }

    private fun setupToolbar() {
        binding.materialToolbar.title = targetChildName
        binding.materialToolbar.setNavigationOnClickListener {
            finish()
        }
        binding.materialToolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.menuDeviceMoreAction) {
                showToolbarMenu()
                true
            } else {
                false
            }
        }
        val shortId = targetDeviceId?.take(8) ?: "Unpaired"
        binding.tvDeviceHeaderInfo.text = "$targetDeviceType • $shortId"
    }

    private fun setupActions() {
        binding.btnSend.setOnClickListener {
            if (!isLocalDevice) {
                fetchRemoteLatestLocation()
                return@setOnClickListener
            }
            if (sessionStore.getPairedDevice() == null) {
                ClmsDialogs.showInfoDialog(
                    this,
                    "Device Not Paired",
                    "Please register this phone to a child on Dashboard before tracking."
                )
                return@setOnClickListener
            }

            val isTracking = TrackingRepository.snapshot.value.isTracking
            if (!isTracking) {
                if (!PermissionHelper.hasLocationPermission(this) ||
                    !PermissionHelper.hasNotificationPermission(this)
                ) {
                    permissionLauncher.launch(PermissionHelper.requiredTrackingPermissions())
                } else {
                    startLocationMonitoring()
                }
            } else {
                stopLocationMonitoring()
            }
        }

        binding.btnSos.setOnClickListener {
            if (!isLocalDevice || sessionStore.getPairedDevice() == null) {
                ClmsDialogs.showInfoDialog(
                    this,
                    "SOS Unavailable",
                    "SOS can only be triggered from the paired child phone."
                )
                return@setOnClickListener
            }
            ClmsDialogs.showConfirmDialog(
                context = this,
                title = "Send SOS Emergency?",
                message = "This will immediately alert parents with this device's current location.",
                positiveLabel = "Send SOS"
            ) {
                startService(LocationTrackingService.sosIntent(this))
                Toast.makeText(this, "Sending SOS alert...", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun observeLocalTracking() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                TrackingRepository.snapshot.collectLatest { snapshot ->
                    renderSnapshot(snapshot)
                }
            }
        }
    }

    private fun renderSnapshot(snapshot: TrackingSnapshot) {
        binding.tvX.text = formatAxis(snapshot.accelX)
        binding.tvY.text = formatAxis(snapshot.accelY)
        binding.tvZ.text = formatAxis(snapshot.accelZ)

        val battery = snapshot.batteryLevel
        binding.tvBattery.text = battery?.let { "$it%" } ?: "--%"
        val batteryColor = if (battery != null && battery <= 15) {
            R.color.clms_danger
        } else {
            R.color.clms_success
        }
        binding.tvBattery.setTextColor(ContextCompat.getColor(this, batteryColor))

        binding.tvLinearAccel.text = "%.2f m/s2".format(snapshot.linearAcceleration)
        binding.tvActivityState.text = "Activity: ${snapshot.activity}"
        binding.tvPacketsSent.text = "Packets: ${snapshot.packetsSent}"
        binding.tvNetworkStatus.text = "Network: ${snapshot.networkStatus.name}"

        if (snapshot.latitude != null && snapshot.longitude != null) {
            binding.tvLocation.text =
                "Lat: %.6f\nLng: %.6f\nAccuracy: %.1fm  |  Speed: %.1f m/s\nLast Sent: %s".format(
                    snapshot.latitude,
                    snapshot.longitude,
                    snapshot.accuracyMeters ?: 0f,
                    snapshot.speedMps ?: 0f,
                    snapshot.lastSentIso ?: "Pending"
                )
        } else {
            binding.tvLocation.text = getString(R.string.no_data_available)
        }

        binding.tvTrackingNote.text = "Status: ${snapshot.statusMessage}"
        renderMqttBadge(snapshot.mqttState)
        updateStartStopButton(snapshot.isTracking)

        if (snapshot.lastSosStatus != null && snapshot.lastSosStatus != lastShownSosStatus) {
            lastShownSosStatus = snapshot.lastSosStatus
            Toast.makeText(this, snapshot.lastSosStatus, Toast.LENGTH_LONG).show()
        }
    }

    private fun configureRemoteView() {
        binding.btnSend.text = "Refresh"
        binding.btnSend.setBackgroundResource(R.drawable.loginshape)
        binding.btnSos.isEnabled = false
        binding.btnSos.alpha = 0.45f
        binding.tvMqttStatusBadge.text = "REMOTE"
        binding.tvMqttStatusBadge.setBackgroundResource(R.drawable.permission_inactive)
        binding.tvTrackingNote.text =
            "Viewing remote device. Live sensors run on the paired child phone."
    }

    private fun fetchRemoteLatestLocation() {
        val childId = targetChildId ?: return
        val accessToken = sessionStore.getValidAccessToken()
        if (accessToken == null) {
            binding.tvLocation.text = "Parent session expired. Sign in again to refresh remote GPS."
            return
        }
        lifecycleScope.launch {
            apiClient.getLatestLocation(accessToken, childId)
                .onSuccess { latest ->
                    binding.tvBattery.text = latest.batteryLevel?.let { "$it%" } ?: "--%"
                    binding.tvNetworkStatus.text = "Network: ${latest.networkStatus ?: "UNKNOWN"}"
                    binding.tvLocation.text =
                        "Lat: %.6f\nLng: %.6f\nAccuracy: %.1fm\nSource: %s\nUpdated: %s".format(
                            latest.latitude,
                            latest.longitude,
                            latest.accuracyMeters,
                            latest.source,
                            latest.timestamp
                        )
                }
                .onFailure { err ->
                    binding.tvLocation.text = err.message ?: "No remote location available"
                }
        }
    }

    private fun renderMqttBadge(state: MqttConnectionState) {
        binding.tvMqttStatusBadge.text = state.name
        when (state) {
            MqttConnectionState.CONNECTED -> {
                binding.tvMqttStatusBadge.setBackgroundResource(R.drawable.permission_active)
                binding.tvMqttStatusBadge.setTextColor(
                    ContextCompat.getColor(this, R.color.clms_success)
                )
            }

            MqttConnectionState.CONNECTING -> {
                binding.tvMqttStatusBadge.setBackgroundResource(R.drawable.permission_inactive)
                binding.tvMqttStatusBadge.setTextColor(
                    ContextCompat.getColor(this, R.color.white)
                )
            }

            MqttConnectionState.DISCONNECTED,
            MqttConnectionState.ERROR -> {
                binding.tvMqttStatusBadge.setBackgroundResource(R.drawable.permission_inactive)
                binding.tvMqttStatusBadge.setTextColor(
                    ContextCompat.getColor(this, R.color.white)
                )
            }
        }
    }

    private fun updateStartStopButton(isTracking: Boolean) {
        if (isTracking) {
            binding.btnSend.text = getString(R.string.stop_tracking)
            binding.btnSend.setBackgroundResource(R.drawable.stopshape)
        } else {
            binding.btnSend.text = getString(R.string.start_tracking)
            binding.btnSend.setBackgroundResource(R.drawable.loginshape)
        }
    }

    private fun showToolbarMenu() {
        val anchor = binding.materialToolbar
        PopupMenu(this, anchor).apply {
            menu.add("Connection Settings")
            menu.add("Device Info")
            if (!isLocalDevice) {
                menu.add("Refresh Latest Location")
            }
            setOnMenuItemClickListener { item ->
                when (item.title) {
                    "Connection Settings" -> {
                        ClmsDialogs.showConnectionSettingsDialog(
                            context = this@DeviceDashboardActivity,
                            sessionStore = sessionStore,
                            apiClient = apiClient,
                            scope = lifecycleScope,
                            onSaved = { }
                        )
                    }

                    "Device Info" -> {
                        ClmsDialogs.showInfoDialog(
                            this@DeviceDashboardActivity,
                            targetChildName,
                            "Child ID: ${targetChildId ?: "N/A"}\n" +
                                "Device ID: ${targetDeviceId ?: "N/A"}\n" +
                                "Type: $targetDeviceType\nLocal Device: $isLocalDevice"
                        )
                    }

                    "Refresh Latest Location" -> fetchRemoteLatestLocation()
                }
                true
            }
            show()
        }
    }

    private fun startLocationMonitoring() {
        ContextCompat.startForegroundService(this, LocationTrackingService.startIntent(this))
    }

    private fun stopLocationMonitoring() {
        startService(LocationTrackingService.stopIntent(this))
    }

    private fun formatAxis(value: Float): String {
        return "%.2f".format(value)
    }

    companion object {
        const val EXTRA_CHILD_ID = "extra_child_id"
        const val EXTRA_CHILD_NAME = "extra_child_name"
        const val EXTRA_DEVICE_ID = "extra_device_id"
        const val EXTRA_DEVICE_TYPE = "extra_device_type"
        const val EXTRA_IS_LOCAL_DEVICE = "extra_is_local_device"

        fun createIntent(
            context: Context,
            childId: String,
            childName: String,
            deviceId: String,
            deviceType: String,
            isLocalDevice: Boolean
        ): Intent {
            return Intent(context, DeviceDashboardActivity::class.java).apply {
                putExtra(EXTRA_CHILD_ID, childId)
                putExtra(EXTRA_CHILD_NAME, childName)
                putExtra(EXTRA_DEVICE_ID, deviceId)
                putExtra(EXTRA_DEVICE_TYPE, deviceType)
                putExtra(EXTRA_IS_LOCAL_DEVICE, isLocalDevice)
            }
        }
    }
}

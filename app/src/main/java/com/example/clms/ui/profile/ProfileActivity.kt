package com.example.clms.ui.profile

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.clms.R
import com.example.clms.data.local.SessionStore
import com.example.clms.data.remote.ClmsApiClient
import com.example.clms.databinding.ActivityProfileBinding
import com.example.clms.permission.PermissionHelper
import com.example.clms.service.LocationTrackingService
import com.example.clms.service.TrackingRepository
import com.example.clms.ui.common.ClmsDialogs
import com.example.clms.ui.common.DeviceRegistrationGuard
import com.example.clms.ui.dashboard.DashboardActivity
import com.example.clms.ui.device.DeviceActivity
import com.example.clms.ui.login.LoginActivity

/**
 * Displays paired child/device summary, interactive permission badges, server settings, and
 * parent-verified unpair/logout.
 */
class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding
    private lateinit var sessionStore: SessionStore
    private lateinit var apiClient: ClmsApiClient

    private val permissionLauncher = PermissionHelper.registerPermissionLauncher(this) { _, _ ->
        updatePermissionStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        sessionStore = SessionStore(this)
        apiClient = ClmsApiClient(baseUrlProvider = { sessionStore.getConnectionConfig().apiBaseUrl })

        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        DeviceRegistrationGuard.ensureRegisteredOrRedirect(this, sessionStore) ?: return
        renderProfileInfo()
        updatePermissionStatus()
    }

    private fun setupListeners() {
        binding.rowLocationPermission.setOnClickListener {
            if (!PermissionHelper.hasLocationPermission(this)) {
                permissionLauncher.launch(PermissionHelper.requiredTrackingPermissions())
            } else {
                PermissionHelper.openAppSettings(this)
            }
        }

        binding.rowPushPermission.setOnClickListener {
            if (!PermissionHelper.hasNotificationPermission(this)) {
                permissionLauncher.launch(PermissionHelper.requiredTrackingPermissions())
            } else {
                PermissionHelper.openAppSettings(this)
            }
        }

        binding.rowConnectionSettings.setOnClickListener {
            ClmsDialogs.showConnectionSettingsDialog(
                context = this,
                sessionStore = sessionStore,
                apiClient = apiClient,
                scope = lifecycleScope,
                onSaved = { renderProfileInfo() }
            )
        }

        binding.btnLogout.setOnClickListener {
            ClmsDialogs.showParentAuthUnpairDialog(
                context = this,
                sessionStore = sessionStore,
                apiClient = apiClient,
                scope = lifecycleScope,
                onUnpaired = {
                    startService(LocationTrackingService.stopIntent(this))
                    TrackingRepository.resetSessionMetrics()
                    val intent = Intent(this, LoginActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    startActivity(intent)
                    finish()
                }
            )
        }

        binding.ibDashboard.setOnClickListener {
            val intent = Intent(this, DashboardActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }

        binding.ibDevice.setOnClickListener {
            val intent = Intent(this, DeviceActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }
    }

    private fun renderProfileInfo() {
        val paired = sessionStore.getPairedDevice()
        val parent = sessionStore.getParentAccount()
        val config = sessionStore.getConnectionConfig()

        binding.tvUsername.text = parent?.fullName
            ?: paired?.parentFullName?.takeIf { it.isNotBlank() }
            ?: paired?.parentUsername?.takeIf { it.isNotBlank() }
            ?: getString(R.string.profile_title)

        binding.tvPairingInfo.text = if (paired != null) {
            "Child: ${paired.childFullName}\n" +
                "Device: ${paired.deviceName} (${paired.deviceType})\n" +
                "Parent: ${paired.parentUsername}\n" +
                "Device ID: ${paired.deviceId}\n" +
                "Identifier: ${paired.deviceIdentifier}"
        } else {
            "Parent: ${parent?.username ?: "Signed in"}\n" +
                "This phone is not paired to a child yet. Go to Dashboard or Device tab to pair."
        }

        binding.tvConnectionSummary.text =
            "API: ${config.apiBaseUrl} • MQTT: ${config.mqttHost}:${config.mqttPort}"
    }

    private fun updatePermissionStatus() {
        applyBadgeState(
            badge = binding.tvLocationStatus,
            isActive = PermissionHelper.hasLocationPermission(this)
        )
        applyBadgeState(
            badge = binding.tvPushStatus,
            isActive = PermissionHelper.hasNotificationPermission(this)
        )
    }

    private fun applyBadgeState(badge: android.widget.TextView, isActive: Boolean) {
        if (isActive) {
            badge.text = getString(R.string.status_active)
            badge.setBackgroundResource(R.drawable.permission_active)
            badge.setTextColor(ContextCompat.getColor(this, R.color.clms_success))
        } else {
            badge.text = getString(R.string.status_inactive)
            badge.setBackgroundResource(R.drawable.permission_inactive)
            badge.setTextColor(ContextCompat.getColor(this, R.color.white))
        }
    }
}

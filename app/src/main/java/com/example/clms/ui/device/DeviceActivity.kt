package com.example.clms.ui.device

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.clms.R
import com.example.clms.data.local.SessionStore
import com.example.clms.data.remote.ClmsApiClient
import com.example.clms.databinding.ActivityDeviceBinding
import com.example.clms.domain.model.ChildDeviceOverview
import com.example.clms.domain.model.ChildProfile
import com.example.clms.service.TrackingRepository
import com.example.clms.ui.common.ClmsDialogs
import com.example.clms.ui.dashboard.DashboardActivity
import com.example.clms.ui.devicedashboard.DeviceDashboardActivity
import com.example.clms.ui.profile.ProfileActivity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

/**
 * Detailed device list showing battery, last known GPS coordinates, and pairing controls.
 */
class DeviceActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDeviceBinding
    private lateinit var sessionStore: SessionStore
    private lateinit var apiClient: ClmsApiClient
    private lateinit var adapter: DeviceAdapter

    private var allItems: List<ChildDeviceOverview> = emptyList()
    private var cachedChildren: List<ChildProfile> = emptyList()
    private var onlyLocalDevice = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityDeviceBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        sessionStore = SessionStore(this)
        apiClient = ClmsApiClient(baseUrlProvider = { sessionStore.getConnectionConfig().apiBaseUrl })
        adapter = DeviceAdapter { item ->
            startActivity(
                DeviceDashboardActivity.createIntent(
                    context = this,
                    childId = item.childId,
                    childName = item.childName,
                    deviceId = item.deviceId,
                    deviceType = item.deviceType,
                    isLocalDevice = item.isLocalDevice
                )
            )
        }
        binding.rvDevice.adapter = adapter

        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        updateRegisterButton()
        loadDevices()
    }

    private fun setupListeners() {
        binding.btnRegisterThisPhone.setOnClickListener {
            ClmsDialogs.showRegisterThisDeviceDialog(
                context = this,
                sessionStore = sessionStore,
                apiClient = apiClient,
                existingChildren = cachedChildren,
                scope = lifecycleScope,
                onRegistered = { session ->
                    TrackingRepository.updatePairedDevice(session)
                    updateRegisterButton()
                    loadDevices()
                }
            )
        }

        binding.etSearchDevice.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter()
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.ibFilterDevice.setOnClickListener {
            onlyLocalDevice = !onlyLocalDevice
            val label = if (onlyLocalDevice) "This Phone Only" else "All Devices"
            Toast.makeText(this, "Filter: $label", Toast.LENGTH_SHORT).show()
            applyFilter()
        }

        binding.ibDashboard.setOnClickListener {
            val intent = Intent(this, DashboardActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }

        binding.ibProfile.setOnClickListener {
            val intent = Intent(this, ProfileActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }
    }

    private fun updateRegisterButton() {
        val paired = sessionStore.getPairedDevice()
        binding.btnRegisterThisPhone.visibility = if (paired == null) View.VISIBLE else View.GONE
    }

    private fun loadDevices() {
        val paired = sessionStore.getPairedDevice()
        val snapshot = TrackingRepository.snapshot.value
        val accessToken = sessionStore.getValidAccessToken()

        if (accessToken == null) {
            allItems = if (paired != null) {
                listOf(
                    ChildDeviceOverview(
                        childId = paired.childId,
                        childName = paired.childFullName,
                        deviceId = paired.deviceId,
                        deviceType = paired.deviceType,
                        deviceStatus = "ACTIVE",
                        isLocalDevice = true,
                        batteryLevel = snapshot.batteryLevel,
                        latitude = snapshot.latitude,
                        longitude = snapshot.longitude
                    )
                )
            } else {
                emptyList()
            }
            applyFilter()
            return
        }

        binding.progressDevice.visibility = View.VISIBLE
        lifecycleScope.launch {
            val childrenResult = apiClient.listChildren(accessToken)
            val loaded = mutableListOf<ChildDeviceOverview>()

            childrenResult.onSuccess { children ->
                cachedChildren = children
                val perChild = children.map { child ->
                    async {
                        val devices = apiClient.listDevices(accessToken, child.childId)
                            .getOrDefault(emptyList())
                        val latest = apiClient.getLatestLocation(accessToken, child.childId)
                            .getOrNull()
                        devices.map { device ->
                            val isLocal = paired?.deviceId == device.deviceId
                            val matchesLatest = latest?.deviceId == device.deviceId
                            ChildDeviceOverview(
                                childId = child.childId,
                                childName = child.fullName,
                                deviceId = device.deviceId,
                                deviceType = device.deviceType,
                                deviceStatus = device.deviceStatus,
                                isLocalDevice = isLocal,
                                batteryLevel = if (isLocal && snapshot.batteryLevel != null) {
                                    snapshot.batteryLevel
                                } else if (matchesLatest) {
                                    latest?.batteryLevel
                                } else {
                                    null
                                },
                                latitude = if (isLocal && snapshot.latitude != null) {
                                    snapshot.latitude
                                } else if (matchesLatest) {
                                    latest?.latitude
                                } else {
                                    null
                                },
                                longitude = if (isLocal && snapshot.longitude != null) {
                                    snapshot.longitude
                                } else if (matchesLatest) {
                                    latest?.longitude
                                } else {
                                    null
                                },
                                lastSeenAt = device.lastSeenAt
                            )
                        }
                    }
                }.awaitAll().flatten()
                loaded.addAll(perChild)
            }

            if (paired != null && loaded.none { it.deviceId == paired.deviceId }) {
                loaded.add(
                    0,
                    ChildDeviceOverview(
                        childId = paired.childId,
                        childName = paired.childFullName,
                        deviceId = paired.deviceId,
                        deviceType = paired.deviceType,
                        deviceStatus = "ACTIVE",
                        isLocalDevice = true,
                        batteryLevel = snapshot.batteryLevel,
                        latitude = snapshot.latitude,
                        longitude = snapshot.longitude
                    )
                )
            }

            allItems = loaded
            binding.progressDevice.visibility = View.GONE
            applyFilter()
        }
    }

    private fun applyFilter() {
        val query = binding.etSearchDevice.text.toString().trim().lowercase()
        val filtered = allItems.filter { item ->
            val matchesQuery = query.isEmpty() ||
                item.childName.lowercase().contains(query) ||
                item.deviceType.lowercase().contains(query)
            val matchesLocal = !onlyLocalDevice || item.isLocalDevice
            matchesQuery && matchesLocal
        }
        adapter.submitList(filtered)
        binding.tvEmptyDevice.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }
}

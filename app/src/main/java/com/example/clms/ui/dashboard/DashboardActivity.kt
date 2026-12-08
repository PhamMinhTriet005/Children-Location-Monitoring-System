package com.example.clms.ui.dashboard

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.clms.R
import com.example.clms.data.local.SessionStore
import com.example.clms.data.remote.ClmsApiClient
import com.example.clms.databinding.ActivityDashboardBinding
import com.example.clms.domain.model.ChildDeviceOverview
import com.example.clms.domain.model.ChildProfile
import com.example.clms.domain.model.PairedDeviceSession
import com.example.clms.service.TrackingRepository
import com.example.clms.ui.common.ClmsDialogs
import com.example.clms.ui.device.DeviceActivity
import com.example.clms.ui.devicedashboard.DeviceDashboardActivity
import com.example.clms.ui.profile.ProfileActivity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

/**
 * Grid overview of registered child devices with search, filtering, device registration, and
 * navigation to [DeviceDashboardActivity].
 */
class DashboardActivity : AppCompatActivity() {

    private enum class FilterMode(val label: String) {
        ALL("All"),
        THIS_DEVICE("This Phone"),
        ACTIVE("Active")
    }

    private lateinit var binding: ActivityDashboardBinding
    private lateinit var sessionStore: SessionStore
    private lateinit var apiClient: ClmsApiClient
    private lateinit var adapter: DashboardAdapter

    private var allItems: List<ChildDeviceOverview> = emptyList()
    private var cachedChildren: List<ChildProfile> = emptyList()
    private var filterMode = FilterMode.ALL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        sessionStore = SessionStore(this)
        apiClient = ClmsApiClient(baseUrlProvider = { sessionStore.getConnectionConfig().apiBaseUrl })

        adapter = DashboardAdapter(
            onItemClick = { item -> openDeviceDashboard(item) },
            onMoreClick = { item, anchor -> showCardMenu(item, anchor) }
        )
        binding.rvDashboard.adapter = adapter

        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        updatePairingBanner()
        loadDashboardData()
    }

    private fun setupListeners() {
        binding.btnRegisterDevice.setOnClickListener {
            val paired = sessionStore.getPairedDevice()
            if (paired != null) {
                openDeviceDashboard(paired.toOverview())
            } else {
                ClmsDialogs.showRegisterThisDeviceDialog(
                    context = this,
                    sessionStore = sessionStore,
                    apiClient = apiClient,
                    existingChildren = cachedChildren,
                    scope = lifecycleScope,
                    onRegistered = { session ->
                        TrackingRepository.updatePairedDevice(session)
                        updatePairingBanner()
                        loadDashboardData()
                    }
                )
            }
        }

        binding.etSearchDashboard.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter()
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.ibFilterDashboard.setOnClickListener {
            val modes = FilterMode.entries
            filterMode = modes[(filterMode.ordinal + 1) % modes.size]
            Toast.makeText(this, "Filter: ${filterMode.label}", Toast.LENGTH_SHORT).show()
            applyFilter()
        }

        binding.ibDevice.setOnClickListener {
            val intent = Intent(this, DeviceActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }

        binding.ibProfile.setOnClickListener {
            val intent = Intent(this, ProfileActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }
    }

    private fun updatePairingBanner() {
        val paired = sessionStore.getPairedDevice()
        if (paired != null) {
            val snapshot = TrackingRepository.snapshot.value
            val statusLabel = if (snapshot.isTracking) "Tracking ON" else "Ready to track"
            binding.tvPairingSummary.text = "Paired: ${paired.childFullName}"
            binding.tvPairingSubtitle.text =
                "Device ${paired.deviceId.take(8)} • $statusLabel"
            binding.btnRegisterDevice.text = "Open"
        } else {
            binding.tvPairingSummary.text = "This device is not registered yet"
            binding.tvPairingSubtitle.text =
                "Bind this phone to a child profile to stream telemetry"
            binding.btnRegisterDevice.text = "Pair"
        }
    }

    private fun loadDashboardData() {
        val paired = sessionStore.getPairedDevice()
        val accessToken = sessionStore.getValidAccessToken()

        if (accessToken == null) {
            allItems = listOfNotNull(paired?.toOverview())
            applyFilter()
            return
        }

        binding.progressDashboard.visibility = View.VISIBLE
        lifecycleScope.launch {
            val childrenResult = apiClient.listChildren(accessToken)
            val remoteItems = mutableListOf<ChildDeviceOverview>()

            childrenResult.onSuccess { children ->
                cachedChildren = children
                val perChild = children.map { child ->
                    async {
                        val devices = apiClient.listDevices(accessToken, child.childId)
                            .getOrDefault(emptyList())
                        devices.map { device ->
                            ChildDeviceOverview(
                                childId = child.childId,
                                childName = child.fullName,
                                deviceId = device.deviceId,
                                deviceType = device.deviceType,
                                deviceStatus = device.deviceStatus,
                                isLocalDevice = paired?.deviceId == device.deviceId,
                                lastSeenAt = device.lastSeenAt
                            )
                        }
                    }
                }.awaitAll().flatten()
                remoteItems.addAll(perChild)
            }

            if (paired != null && remoteItems.none { it.deviceId == paired.deviceId }) {
                remoteItems.add(0, paired.toOverview())
            }

            allItems = remoteItems
            binding.progressDashboard.visibility = View.GONE
            applyFilter()
        }
    }

    private fun applyFilter() {
        val query = binding.etSearchDashboard.text.toString().trim().lowercase()
        val filtered = allItems.filter { item ->
            val matchesQuery = query.isEmpty() ||
                item.childName.lowercase().contains(query) ||
                item.deviceType.lowercase().contains(query) ||
                item.deviceId.lowercase().contains(query)
            val matchesMode = when (filterMode) {
                FilterMode.ALL -> true
                FilterMode.THIS_DEVICE -> item.isLocalDevice
                FilterMode.ACTIVE -> item.deviceStatus == "ACTIVE"
            }
            matchesQuery && matchesMode
        }

        adapter.submitList(filtered)
        binding.tvEmptyDashboard.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showCardMenu(item: ChildDeviceOverview, anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Open Device Dashboard")
            menu.add("Device Info")
            setOnMenuItemClickListener { menuItem ->
                if (menuItem.title == "Open Device Dashboard") {
                    openDeviceDashboard(item)
                } else {
                    ClmsDialogs.showInfoDialog(
                        this@DashboardActivity,
                        item.childName,
                        "Device ID: ${item.deviceId}\nType: ${item.deviceType}\n" +
                            "Status: ${item.deviceStatus}\nLocal Phone: ${item.isLocalDevice}"
                    )
                }
                true
            }
            show()
        }
    }

    private fun openDeviceDashboard(item: ChildDeviceOverview) {
        val intent = DeviceDashboardActivity.createIntent(
            context = this,
            childId = item.childId,
            childName = item.childName,
            deviceId = item.deviceId,
            deviceType = item.deviceType,
            isLocalDevice = item.isLocalDevice
        )
        startActivity(intent)
    }

    private fun PairedDeviceSession.toOverview(): ChildDeviceOverview {
        return ChildDeviceOverview(
            childId = childId,
            childName = childFullName,
            deviceId = deviceId,
            deviceType = deviceType,
            deviceStatus = "ACTIVE",
            isLocalDevice = true
        )
    }
}

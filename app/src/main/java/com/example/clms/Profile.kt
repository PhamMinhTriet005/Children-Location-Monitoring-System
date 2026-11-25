package com.example.clms

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.clms.permission.checkLocationPermission
import com.example.clms.permission.checkNotificationPermission

class Profile : AppCompatActivity() {
    private lateinit var locationStatus: TextView
    private lateinit var notificationStatus: TextView
    private lateinit var dashboardNavigation: ImageButton
    private lateinit var deviceNavigation : ImageButton
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.profile)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        locationStatus = findViewById(R.id.tvLocationStatus)
        if (checkLocationPermission(this)) {
            locationStatus.text = "ACTIVE"
            locationStatus.setBackgroundResource(R.drawable.permission_active)
            locationStatus.setTextColor("#15803D".toColorInt())
        } else {
            locationStatus.text = "INACTIVE"
            locationStatus.setBackgroundResource(R.drawable.permission_inactive)
            locationStatus.setTextColor("#FFFFFF".toColorInt())
        }
        notificationStatus = findViewById(R.id.tvPushStatus)
        if (checkNotificationPermission(this)) {
            notificationStatus.text = "ACTIVE"
            notificationStatus.setBackgroundResource(R.drawable.permission_active)
            notificationStatus.setTextColor("#15803D".toColorInt())
        } else {
            notificationStatus.text = "INACTIVE"
            notificationStatus.setBackgroundResource(R.drawable.permission_inactive)
            notificationStatus.setTextColor("#FFFFFF".toColorInt())
        }
        deviceNavigation = findViewById(R.id.ibDevice)

        deviceNavigation.setOnClickListener {
            val intent = Intent(this, Device::class.java)
            Log.i("Dashboard","Go to Device")
            startActivity(intent)
        }
        dashboardNavigation = findViewById(R.id.ibDashboard)

        dashboardNavigation.setOnClickListener {
            val intent = Intent(this, DashBoard::class.java)
            startActivity(intent)
        }




    }

    override fun onResume() {
        super.onResume()
        if (checkLocationPermission(this)) {
            locationStatus.text = "ACTIVE"
            locationStatus.setBackgroundResource(R.drawable.permission_active)
            locationStatus.setTextColor("#15803D".toColorInt())
        } else {
            locationStatus.text = "INACTIVE"
            locationStatus.setBackgroundResource(R.drawable.permission_inactive)
            locationStatus.setTextColor("#FFFFFF".toColorInt())
        }
        if (checkNotificationPermission(this)) {
            notificationStatus.text = "ACTIVE"
            notificationStatus.setBackgroundResource(R.drawable.permission_active)
            notificationStatus.setTextColor("#15803D".toColorInt())
        } else {
            notificationStatus.text = "INACTIVE"
            notificationStatus.setBackgroundResource(R.drawable.permission_inactive)
            notificationStatus.setTextColor("#FFFFFF".toColorInt())
        }
    }
}
package com.example.clms

import android.content.Intent
import android.health.connect.datatypes.units.Percentage
import android.os.Build
import android.os.Bundle
import android.widget.ImageButton
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresExtension
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.clms.list.DeviceAdapter
import com.example.clms.model.DeviceItem

class Device : AppCompatActivity() {
    private lateinit var dashboardNavigation: ImageButton
    private lateinit var profileNavigation: ImageButton

    @RequiresExtension(extension = Build.VERSION_CODES.UPSIDE_DOWN_CAKE, version = 7)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.device)
        enableEdgeToEdge()
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val items : MutableList<DeviceItem> = mutableListOf(
            DeviceItem("Pixel 10", Percentage.fromValue(70.0), 10.101, 10.45),
            DeviceItem("GT Neo 3", Percentage.fromValue(65.0), 10.205, 10.52),
            DeviceItem("Oppo Reno 8", Percentage.fromValue(82.0), 10.312, 10.61),
            DeviceItem("Huawei P40", Percentage.fromValue(58.0), 10.423, 10.73),
            DeviceItem("Iphone 20", Percentage.fromValue(91.0), 10.534, 10.82),
            DeviceItem("Xiaomi Note 11", Percentage.fromValue(76.0), 10.645, 10.94),
            DeviceItem("Samsung Galaxy 5", Percentage.fromValue(88.0), 10.756, 11.03),
            DeviceItem("ROG Phone 5", Percentage.fromValue(43.0), 10.867, 11.14),
            DeviceItem("Redmagic 10", Percentage.fromValue(97.0), 10.978, 11.25)
        )



        val deviceAdapter = DeviceAdapter(items)
        val recyclerView : RecyclerView = findViewById<RecyclerView>(R.id.rvDevice)
        recyclerView.adapter = deviceAdapter
        dashboardNavigation = findViewById(R.id.ibDashboard)
        profileNavigation = findViewById(R.id.ibProfile)
        dashboardNavigation.setOnClickListener {
            val intent = Intent(this, DashBoard::class.java)
            startActivity(intent)
        }
        profileNavigation.setOnClickListener {
            val intent = Intent(this, Profile::class.java)
            startActivity(intent)
        }

    }
}
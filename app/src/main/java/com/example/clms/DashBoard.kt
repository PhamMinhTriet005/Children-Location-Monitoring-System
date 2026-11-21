package com.example.clms

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.ImageButton
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.clms.list.DashboardAdapter
import com.example.clms.model.DashboardItem

class DashBoard : AppCompatActivity() {

    private lateinit var deviceNavigation : ImageButton
    private lateinit var profileNavigation : ImageButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dashboard)
        enableEdgeToEdge()
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        //mutableListOf("Pixel 10","GT Neo 3","Oppo Reno 8","Huawei P40","Iphone 20","Xiaomi Note 11")
        val items : MutableList<DashboardItem> = mutableListOf(
            DashboardItem("Pixel 10"),
            DashboardItem("GT Neo 3"),
            DashboardItem("Oppo Reno 8"),
            DashboardItem("Huawei P40"),
            DashboardItem("Iphone 20"),
            DashboardItem("Xiaomi Note 11"),
            DashboardItem("Samsung Galaxy 5"),
            DashboardItem("ROG Phone 5"),
            DashboardItem("Redmagic 10")
        )
        val dashboardAdapter = DashboardAdapter(items)
        val recyclerView : RecyclerView = findViewById(R.id.rvDashboard)
        recyclerView.adapter = dashboardAdapter
        deviceNavigation = findViewById(R.id.ibDevice)
        profileNavigation = findViewById(R.id.ibProfile)
        deviceNavigation.setOnClickListener {
           val intent = Intent(this, Device::class.java)
            Log.i("Dashboard","Go to Device")
            startActivity(intent)
        }
        profileNavigation.setOnClickListener {
            val intent = Intent(this, Profile::class.java)
            Log.i("Dashboard","Go to Profile")
            startActivity(intent)
        }


    }


}
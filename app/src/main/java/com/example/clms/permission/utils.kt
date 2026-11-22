package com.example.clms.permission

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat

fun checkLocationPermission(activity: ComponentActivity): Boolean {
    when {
        ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED -> {
            return true
        }

        ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED -> {
            return true
        }

        else -> {
            return false
        }



    }

}

fun checkNotificationPermission(activity: ComponentActivity): Boolean {
    when {
        ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED -> {
            return true
        }


        else -> {
            return false
        }



    }

}
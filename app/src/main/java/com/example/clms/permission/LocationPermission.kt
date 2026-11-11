package com.example.clms.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat



class LocationPermission(
  private val activity: ComponentActivity
) {



   private val locationPermissionRequest = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        when {
            permissions.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION,false) -> {
                Log.i("LocationPermission","Granted ${Manifest.permission.ACCESS_FINE_LOCATION}")

            }

            permissions.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION,false) -> {
                Log.i("LocationPermission","Granted ${Manifest.permission.ACCESS_COARSE_LOCATION}")

            }

            else -> {
                Log.i("LocationPermission","Do not Grant")
            }
        }

    }



    fun requestPermission() {
        when {
            ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED -> {
                Log.i("LocationPermission","Already ${Manifest.permission.ACCESS_FINE_LOCATION} GRANTED")
            }

            ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED -> {
                Log.i("LocationPermission","Already ${Manifest.permission.ACCESS_COARSE_LOCATION} GRANTED")
            }

            else -> {
                locationPermissionRequest.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION)
                )
            }



        }

    }

}

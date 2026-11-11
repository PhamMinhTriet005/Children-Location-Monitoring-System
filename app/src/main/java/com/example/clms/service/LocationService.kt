package com.example.clms.service

import android.app.Activity
import android.location.Location
import android.util.Log
import androidx.annotation.RequiresPermission
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.jar.Manifest

class LocationService(
    private val activity: Activity
) {

    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(activity)
    private var callBack: ((Location) -> Unit)? = null
    fun setCallBack(call: (Location) -> Unit) {
        callBack = call
    }


    @RequiresPermission(anyOf =
        [android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION])
    fun getLastKnownLocation() {
        fusedLocationClient.lastLocation
            .addOnSuccessListener { location: Location? ->
                Log.i("LocationService","Location: $location")
                location?.let { callBack?.invoke(it) }


        }
    }
    @RequiresPermission(anyOf =
        [android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION])
    fun getLastestLocation() {
         fusedLocationClient
             .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY,null)
             .addOnSuccessListener { location ->
                 Log.i("LocationService","Location: $location")
                 location?.let { callBack?.invoke(it) }
             }
    }



}
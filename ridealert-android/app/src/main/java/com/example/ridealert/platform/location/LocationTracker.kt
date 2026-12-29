package com.example.ridealert.platform.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single lifecycle owner for location updates (eliminates duplicate LocationRequest setup).
 */
class LocationTracker(context: Context) {

    private val client = LocationServices.getFusedLocationProviderClient(context)
    private val _location = MutableStateFlow<Location?>(null)
    val location: StateFlow<Location?> = _location.asStateFlow()

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            _location.value = result.lastLocation
        }
    }

    private var started = false

    @SuppressLint("MissingPermission")
    fun start() {
        if (started) return
        started = true
        try {
            client.lastLocation.addOnSuccessListener { loc ->
                if (loc != null && _location.value == null) {
                    _location.value = loc
                }
            }
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000L)
                .setMinUpdateIntervalMillis(2_000L)
                .build()
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            started = false
        }
    }

    fun stop() {
        if (!started) return
        started = false
        client.removeLocationUpdates(callback)
        _location.value = null
    }
}

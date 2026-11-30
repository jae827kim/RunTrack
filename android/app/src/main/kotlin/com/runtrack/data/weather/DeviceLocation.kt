package com.runtrack.data.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** Resolves the device position into a [WeatherCity] so the weather follows the runner's GPS location. */
class DeviceLocationResolver(private val context: Context) {
    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasPermission() = granted(Manifest.permission.ACCESS_COARSE_LOCATION) || granted(Manifest.permission.ACCESS_FINE_LOCATION)

    @SuppressLint("MissingPermission")
    suspend fun current(): WeatherCity? {
        if (!hasPermission()) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        val priority = if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) Priority.PRIORITY_BALANCED_POWER_ACCURACY
        else Priority.PRIORITY_LOW_POWER
        val source = CancellationTokenSource()
        val fresh = try {
            withTimeoutOrNull(10_000) { client.getCurrentLocation(priority, source.token).awaitOrNull() }
        } finally { source.cancel() }
        val location = fresh ?: client.lastLocation.awaitOrNull() ?: return null
        val name = placeName(location) ?: "현재 위치"
        val id = String.format(Locale.US, "gps:%.2f:%.2f", location.latitude, location.longitude)
        return WeatherCity(id, name, location.latitude, location.longitude, isCurrentLocation = true)
    }

    @Suppress("DEPRECATION")
    private suspend fun placeName(location: Location): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.KOREA)
        val address: Address? = runCatching {
            if (Build.VERSION.SDK_INT >= 33) withTimeoutOrNull(5_000) {
                suspendCancellableCoroutine { continuation ->
                    geocoder.getFromLocation(location.latitude, location.longitude, 1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (continuation.isActive) continuation.resume(addresses.firstOrNull())
                            }
                            override fun onError(errorMessage: String?) {
                                if (continuation.isActive) continuation.resume(null)
                            }
                        })
                }
            } else withContext(Dispatchers.IO) { geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull() }
        }.getOrNull()
        return address?.let { it.locality ?: it.subAdminArea ?: it.adminArea }?.takeIf { it.isNotBlank() }
    }
}

private suspend fun <T> Task<T>.awaitOrNull(): T? = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
    addOnCanceledListener { if (continuation.isActive) continuation.resume(null) }
}

package com.kimo.feature.camera.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import com.kimo.feature.camera.permissions.CameraPermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Real-time location, time, and hardware stamp snapshot consumed by Live Camera Frames
 * (clock stamps, GPS field logs, postcards, Leica EXIF footers, Nothing telemetry, etc.).
 */
data class CameraLiveStampData(
    val epochMillis: Long = System.currentTimeMillis(),
    val locationPermissionGranted: Boolean = false,
    val cityName: String? = null,
    val regionName: String? = null,
    val countryName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null,
    val batteryPercent: Int = 100,
    val isResolvingLocation: Boolean = false
) {
    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null

    fun formattedPlace(fallback: String = "Location Off"): String {
        val parts = listOfNotNull(
            cityName?.takeIf { it.isNotBlank() },
            regionName?.takeIf { it.isNotBlank() && !it.equals(cityName, ignoreCase = true) }
                ?: countryName?.takeIf { it.isNotBlank() && !it.equals(cityName, ignoreCase = true) }
        )
        return when {
            parts.isNotEmpty() -> parts.joinToString(", ")
            hasCoordinates -> formattedCoordinates()
            locationPermissionGranted && isResolvingLocation -> "Locating..."
            locationPermissionGranted -> "GPS Ready"
            else -> fallback
        }
    }

    fun formattedCoordinates(): String {
        val lat = latitude ?: return "--.----° N  --.----° E"
        val lon = longitude ?: return "--.----° N  --.----° E"
        val latDir = if (lat >= 0.0) "N" else "S"
        val lonDir = if (lon >= 0.0) "E" else "W"
        return String.format(
            Locale.US,
            "%.4f° %s  %.4f° %s",
            abs(lat),
            latDir,
            abs(lon),
            lonDir
        )
    }

    fun formattedAltitude(): String? {
        val alt = altitudeMeters ?: return null
        return "${alt.roundToInt()}m ALT"
    }

    fun formattedClock(use24Hour: Boolean = true, includeSeconds: Boolean = false): String {
        val pattern = when {
            use24Hour && includeSeconds -> "HH:mm:ss"
            use24Hour -> "HH:mm"
            includeSeconds -> "hh:mm:ss a"
            else -> "hh:mm a"
        }
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(epochMillis))
    }

    fun formattedDate(pattern: String = "dd MMM yyyy"): String {
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(epochMillis))
    }

    fun formattedQuartzDate(): String {
        return SimpleDateFormat("''yy MM dd", Locale.US).format(Date(epochMillis))
    }

    fun formattedDayOfWeek(): String {
        return SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(epochMillis)).uppercase(Locale.getDefault())
    }
}

/**
 * Lightweight, zero-extra-dependency foreground Location + Geocoder + Battery helper
 * strictly gated on runtime foreground location permission.
 */
class CameraLocationProvider(private val context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _stampData = MutableStateFlow(
        CameraLiveStampData(
            epochMillis = System.currentTimeMillis(),
            locationPermissionGranted = CameraPermissionManager.hasLocationPermission(appContext),
            batteryPercent = readBatteryPercent()
        )
    )
    val stampData: StateFlow<CameraLiveStampData> = _stampData.asStateFlow()

    private var activeListener: LocationListener? = null
    private var lastGeocodedLat: Double? = null
    private var lastGeocodedLon: Double? = null

    fun tickClockAndBattery() {
        val granted = CameraPermissionManager.hasLocationPermission(appContext)
        _stampData.update {
            it.copy(
                epochMillis = System.currentTimeMillis(),
                locationPermissionGranted = granted,
                batteryPercent = readBatteryPercent()
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startLocationUpdatesIfPermitted() {
        val granted = CameraPermissionManager.hasLocationPermission(appContext)
        _stampData.update { it.copy(locationPermissionGranted = granted) }
        if (!granted) {
            stopLocationUpdates()
            return
        }
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        _stampData.update { it.copy(isResolvingLocation = true) }

        // Read freshest last-known fix immediately across available providers
        val bestLast = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).mapNotNull { provider ->
            runCatching {
                if (lm.isProviderEnabled(provider)) lm.getLastKnownLocation(provider) else null
            }.getOrNull()
        }.maxByOrNull { it.time }

        if (bestLast != null) {
            onLocationFix(bestLast)
        }

        if (activeListener != null) return
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onLocationFix(location)
            }

            @Deprecated("Deprecated in Android API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        activeListener = listener

        val preferredProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            if (CameraPermissionManager.hasPreciseLocationPermission(appContext)) {
                add(LocationManager.GPS_PROVIDER)
            }
        }
        var registered = false
        for (provider in preferredProviders) {
            val ok = runCatching {
                if (lm.isProviderEnabled(provider)) {
                    lm.requestLocationUpdates(provider, 15_000L, 25f, listener, Looper.getMainLooper())
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (ok) registered = true
        }
        if (!registered && bestLast == null) {
            _stampData.update { it.copy(isResolvingLocation = false) }
        }
    }

    fun stopLocationUpdates() {
        val listener = activeListener ?: return
        activeListener = null
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        runCatching { lm?.removeUpdates(listener) }
        _stampData.update { it.copy(isResolvingLocation = false) }
    }

    fun release() {
        stopLocationUpdates()
        scope.cancel()
    }

    private fun onLocationFix(location: Location) {
        val lat = location.latitude
        val lon = location.longitude
        val alt = if (location.hasAltitude()) location.altitude else null
        _stampData.update {
            it.copy(
                latitude = lat,
                longitude = lon,
                altitudeMeters = alt,
                isResolvingLocation = false
            )
        }
        val prevLat = lastGeocodedLat
        val prevLon = lastGeocodedLon
        val movedEnough = prevLat == null || prevLon == null ||
            abs(lat - prevLat) > 0.005 || abs(lon - prevLon) > 0.005
        if (movedEnough && Geocoder.isPresent()) {
            lastGeocodedLat = lat
            lastGeocodedLon = lon
            scope.launch {
                val address = reverseGeocode(lat, lon)
                if (address != null) {
                    val city = address.locality ?: address.subAdminArea ?: address.subLocality
                    val region = address.adminArea
                    val country = address.countryCode ?: address.countryName
                    _stampData.update {
                        it.copy(
                            cityName = city ?: it.cityName,
                            regionName = region ?: it.regionName,
                            countryName = country ?: it.countryName
                        )
                    }
                }
            }
        }
    }

    private suspend fun reverseGeocode(lat: Double, lon: Double): Address? = withContext(Dispatchers.IO) {
        runCatching {
            val geocoder = Geocoder(appContext, Locale.getDefault())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine<Address?> { cont ->
                    geocoder.getFromLocation(lat, lon, 1) { addresses ->
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
            }
        }.getOrNull()
    }

    private fun readBatteryPercent(): Int {
        return runCatching {
            val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 100
        }.getOrDefault(100)
    }
}

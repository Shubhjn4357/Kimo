package com.kimo.feature.camera.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Real-time location, time, compass heading, altitude, barometric/weather, and battery snapshot
 * consumed by Live Camera Frames (clock stamps, GPS field logs, postcards, Leica EXIF footers, Nothing telemetry, etc.).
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
    val compassAzimuthDeg: Float? = null,
    val compassCardinal: String? = null,
    val pressureHpa: Float? = null,
    val temperatureCelsius: Float? = null,
    val weatherSummary: String? = null,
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

    fun formattedCompass(): String? {
        val deg = compassAzimuthDeg ?: return null
        val norm = ((deg % 360f) + 360f) % 360f
        val cardinal = compassCardinal ?: cardinalForAzimuth(norm)
        return String.format(Locale.US, "%03d° %s", norm.roundToInt(), cardinal)
    }

    fun formattedWeather(): String? {
        val temp = temperatureCelsius
        val summary = weatherSummary?.takeIf { it.isNotBlank() }
        val hpa = pressureHpa
        return when {
            temp != null && summary != null -> "${temp.roundToInt()}°C $summary"
            temp != null -> "${temp.roundToInt()}°C"
            hpa != null -> "${hpa.roundToInt()} hPa"
            else -> null
        }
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

    companion object {
        fun cardinalForAzimuth(deg: Float): String {
            val norm = ((deg % 360f) + 360f) % 360f
            val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
            val idx = (((norm + 22.5f) / 45f).toInt()) % 8
            return dirs[idx]
        }
    }
}

/**
 * Lightweight, zero-extra-dependency foreground Location + Geocoder + Compass/Barometer + Weather + Battery helper.
 * Location tracking is strictly gated on runtime foreground location permission.
 * Compass and barometric sensors require no special permissions under Google Play policy.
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
    private var lastWeatherLat: Double? = null
    private var lastWeatherLon: Double? = null
    private var lastWeatherFetchMs: Long = 0L

    private val sensorManager: SensorManager? by lazy {
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    private var sensorsRegistered = false
    private val rotMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var lastAccel: FloatArray? = null
    private var lastMagnet: FloatArray? = null
    private var lastCompassEmitMs: Long = 0L

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_ROTATION_VECTOR -> {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    SensorManager.getOrientation(rotMatrix, orientationAngles)
                    emitCompassFromRadians(orientationAngles[0])
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    lastAccel = event.values.copyOf()
                    computeFallbackCompass()
                }
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    lastMagnet = event.values.copyOf()
                    computeFallbackCompass()
                }
                Sensor.TYPE_PRESSURE -> {
                    val hpa = event.values.firstOrNull() ?: return
                    if (hpa in 300f..1100f) {
                        val baroAlt = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, hpa).toDouble()
                        _stampData.update { cur ->
                            cur.copy(
                                pressureHpa = hpa,
                                altitudeMeters = cur.altitudeMeters ?: baroAlt
                            )
                        }
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun computeFallbackCompass() {
        val acc = lastAccel ?: return
        val mag = lastMagnet ?: return
        val r = FloatArray(9)
        val i = FloatArray(9)
        if (SensorManager.getRotationMatrix(r, i, acc, mag)) {
            val out = FloatArray(3)
            SensorManager.getOrientation(r, out)
            emitCompassFromRadians(out[0])
        }
    }

    private fun emitCompassFromRadians(azimuthRad: Float) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastCompassEmitMs < 180L) return
        lastCompassEmitMs = now
        val deg = ((Math.toDegrees(azimuthRad.toDouble()).toFloat()) + 360f) % 360f
        val cardinal = CameraLiveStampData.cardinalForAzimuth(deg)
        _stampData.update { cur ->
            cur.copy(compassAzimuthDeg = deg, compassCardinal = cardinal)
        }
    }

    fun startEnvironmentalSensors() {
        if (sensorsRegistered) return
        val sm = sensorManager ?: return
        val rot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rot != null) {
            sm.registerListener(sensorListener, rot, SensorManager.SENSOR_DELAY_UI)
        } else {
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sm.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            }
            sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let {
                sm.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
        sm.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let {
            sm.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        sensorsRegistered = true
    }

    fun stopEnvironmentalSensors() {
        if (!sensorsRegistered) return
        runCatching { sensorManager?.unregisterListener(sensorListener) }
        sensorsRegistered = false
    }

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
        startEnvironmentalSensors()
        val granted = CameraPermissionManager.hasLocationPermission(appContext)
        _stampData.update { it.copy(locationPermissionGranted = granted) }
        if (!granted) {
            stopLocationUpdates()
            return
        }
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        _stampData.update { it.copy(isResolvingLocation = true) }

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
        stopEnvironmentalSensors()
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
                altitudeMeters = alt ?: it.altitudeMeters,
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

        val now = System.currentTimeMillis()
        val wLat = lastWeatherLat
        val wLon = lastWeatherLon
        val shouldFetchWeather = (now - lastWeatherFetchMs > 15 * 60_000L) ||
            wLat == null || wLon == null ||
            abs(lat - wLat) > 0.02 || abs(lon - wLon) > 0.02
        if (shouldFetchWeather) {
            lastWeatherFetchMs = now
            lastWeatherLat = lat
            lastWeatherLon = lon
            scope.launch {
                val weather = fetchOpenMeteoCurrentWeather(lat, lon)
                if (weather != null) {
                    _stampData.update {
                        it.copy(
                            temperatureCelsius = weather.first,
                            weatherSummary = weather.second
                        )
                    }
                }
            }
        }
    }

    private suspend fun fetchOpenMeteoCurrentWeather(lat: Double, lon: Double): Pair<Float, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(
                String.format(
                    Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code",
                    lat,
                    lon
                )
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val current = JSONObject(body).optJSONObject("current") ?: return@runCatching null
                    val temp = current.optDouble("temperature_2m", Double.NaN)
                    val code = current.optInt("weather_code", -1)
                    if (!temp.isNaN()) {
                        temp.toFloat() to describeWmoWeatherCode(code)
                    } else null
                } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun describeWmoWeatherCode(code: Int): String = when (code) {
        0 -> "Clear"
        1, 2 -> "Fair"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
        71, 73, 75, 77, 85, 86 -> "Snow"
        95, 96, 99 -> "Storm"
        else -> "Sky"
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

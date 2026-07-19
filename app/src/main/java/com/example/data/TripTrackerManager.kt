package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.*
import kotlin.random.Random
import com.example.BuildConfig

enum class TrackerState {
    IDLE,
    TRACKING,
    PAUSED
}

enum class TripMode(val displayName: String, val baseSpeedKmh: Double, val iconRes: String) {
    WALK("步行", 4.5, "🚶"),
    RUN("跑步", 9.0, "🏃"),
    CYCLE("骑行", 18.0, "🚴"),
    DRIVE("驾驶", 55.0, "🚗")
}

class TripTrackerManager(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    // Settings & Configuration
    private val _amapKey = MutableStateFlow("")
    val amapKey: StateFlow<String> = _amapKey.asStateFlow()

    private val _isSimulationMode = MutableStateFlow(true) // Default to simulator for optimal out-of-the-box demo
    val isSimulationMode: StateFlow<Boolean> = _isSimulationMode.asStateFlow()

    private val _useAmapView = MutableStateFlow(false) // Toggle between AMap and beautiful built-in Canvas Trajectory board
    val useAmapView: StateFlow<Boolean> = _useAmapView.asStateFlow()

    // Tracking states
    private val _trackerState = MutableStateFlow(TrackerState.IDLE)
    val trackerState: StateFlow<TrackerState> = _trackerState.asStateFlow()

    private val _selectedMode = MutableStateFlow(TripMode.WALK)
    val selectedMode: StateFlow<TripMode> = _selectedMode.asStateFlow()

    // Active trip stats
    private val _activePoints = MutableStateFlow<List<LatLngPoint>>(emptyList())
    val activePoints: StateFlow<List<LatLngPoint>> = _activePoints.asStateFlow()

    private val _durationSeconds = MutableStateFlow(0L)
    val durationSeconds: StateFlow<Long> = _durationSeconds.asStateFlow()

    private val _distanceMeters = MutableStateFlow(0.0)
    val distanceMeters: StateFlow<Double> = _distanceMeters.asStateFlow()

    private val _currentSpeedKmh = MutableStateFlow(0.0)
    val currentSpeedKmh: StateFlow<Double> = _currentSpeedKmh.asStateFlow()

    private val _maxSpeedKmh = MutableStateFlow(0.0)
    val maxSpeedKmh: StateFlow<Double> = _maxSpeedKmh.asStateFlow()

    private val _avgSpeedKmh = MutableStateFlow(0.0)
    val avgSpeedKmh: StateFlow<Double> = _avgSpeedKmh.asStateFlow()

    private var trackingJob: Job? = null
    private var trackingStartTime: Long = 0
    private var accumulatedSeconds: Long = 0

    // Simulation variables for generating realistic paths
    private var simLat = 30.2520 // West Lake, Hangzhou area
    private var simLng = 120.1540
    private var simAngle = Random.nextDouble(0.0, 2 * PI)

    // SharedPreferences to persist the custom Amap Key
    private val prefs = context.getSharedPreferences("trip_tracker_prefs", Context.MODE_PRIVATE)

    init {
        // Fall back to the build-time-injected AMAP key (BuildConfig.AMAP_KEY, supplied via
        // .env through the secrets plugin) when the user hasn't set their own in-app. Lets a
        // fresh install ship with a working AMap key without exposing it in source.
        val savedKey = prefs.getString("amap_api_key", null)
        _amapKey.value = if (!savedKey.isNullOrBlank()) savedKey else BuildConfig.AMAP_KEY
        _useAmapView.value = prefs.getBoolean("use_amap_view", true) // default ON so the map works out of the box
        _isSimulationMode.value = prefs.getBoolean("is_simulation_mode", true)
    }

    fun setAmapKey(key: String) {
        _amapKey.value = key
        prefs.edit().putString("amap_api_key", key).apply()
    }

    fun setUseAmapView(use: Boolean) {
        _useAmapView.value = use
        prefs.edit().putBoolean("use_amap_view", use).apply()
    }

    fun toggleSimulationMode(active: Boolean) {
        _isSimulationMode.value = active
        prefs.edit().putBoolean("is_simulation_mode", active).apply()
    }

    fun selectTripMode(mode: TripMode) {
        if (_trackerState.value == TrackerState.IDLE) {
            _selectedMode.value = mode
        }
    }

    // Android Native GPX Location Listener
    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (_trackerState.value == TrackerState.TRACKING && !_isSimulationMode.value) {
                handleNewLocation(location.latitude, location.longitude, location.speed * 3.6)
            }
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    @SuppressLint("MissingPermission")
    fun startTracking() {
        if (_trackerState.value == TrackerState.TRACKING) return

        if (_trackerState.value == TrackerState.IDLE) {
            // Reset state
            _activePoints.value = emptyList()
            _durationSeconds.value = 0
            _distanceMeters.value = 0.0
            _currentSpeedKmh.value = 0.0
            _maxSpeedKmh.value = 0.0
            _avgSpeedKmh.value = 0.0
            accumulatedSeconds = 0
            trackingStartTime = System.currentTimeMillis()

            // Initialize simulation starting point
            simLat = 30.25 + Random.nextDouble(-0.01, 0.01)
            simLng = 120.15 + Random.nextDouble(-0.01, 0.01)
            simAngle = Random.nextDouble(0.0, 2 * PI)
        }

        _trackerState.value = TrackerState.TRACKING

        // Start GPS registration if simulation is off
        if (!_isSimulationMode.value) {
            try {
                val hasGps = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                val hasNetwork = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                if (hasGps) {
                    locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 2f, locationListener)
                } else if (hasNetwork) {
                    locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 2f, locationListener)
                }
            } catch (e: Exception) {
                Log.e("TripTrackerManager", "Failed to start GPS updates: ${e.message}")
            }
        }

        // Timer and Simulation Loop in Coroutine
        trackingJob = CoroutineScope(Dispatchers.Default).launch {
            while (isActive && _trackerState.value == TrackerState.TRACKING) {
                delay(1000L)
                accumulatedSeconds++
                _durationSeconds.value = accumulatedSeconds

                if (_isSimulationMode.value) {
                    runSimulationStep()
                } else {
                    // Update avg speed from real tracking
                    val durationHrs = _durationSeconds.value / 3600.0
                    if (durationHrs > 0) {
                        _avgSpeedKmh.value = round(((_distanceMeters.value / 1000.0) / durationHrs) * 10) / 10.0
                    }
                }
            }
        }
    }

    fun pauseTracking() {
        if (_trackerState.value != TrackerState.TRACKING) return
        _trackerState.value = TrackerState.PAUSED
        _currentSpeedKmh.value = 0.0
        cleanupSystemLocationListener()
        trackingJob?.cancel()
    }

    fun stopTracking(repository: TripRepository, onSaved: (Trip) -> Unit) {
        val state = _trackerState.value
        if (state == TrackerState.IDLE) return

        _trackerState.value = TrackerState.IDLE
        cleanupSystemLocationListener()
        trackingJob?.cancel()

        val points = _activePoints.value
        val mode = _selectedMode.value
        val distance = _distanceMeters.value
        val avgSpeed = _avgSpeedKmh.value
        val maxSpeed = _maxSpeedKmh.value
        val duration = _durationSeconds.value

        if (points.isNotEmpty()) {
            CoroutineScope(Dispatchers.IO).launch {
                val serializedPoints = TrajectoryParser.serialize(points)
                val trip = Trip(
                    startTime = trackingStartTime,
                    endTime = System.currentTimeMillis(),
                    tripMode = mode.name,
                    distance = distance,
                    avgSpeed = avgSpeed,
                    maxSpeed = maxSpeed,
                    routePointsJson = serializedPoints
                )
                val id = repository.insertTrip(trip)
                val savedTrip = trip.copy(id = id)
                withContext(Dispatchers.Main) {
                    onSaved(savedTrip)
                }
            }
        }

        // Reset tracking monitors
        _currentSpeedKmh.value = 0.0
    }

    fun cancelTracking() {
        _trackerState.value = TrackerState.IDLE
        cleanupSystemLocationListener()
        trackingJob?.cancel()
        _activePoints.value = emptyList()
        _durationSeconds.value = 0
        _distanceMeters.value = 0.0
        _currentSpeedKmh.value = 0.0
        _maxSpeedKmh.value = 0.0
        _avgSpeedKmh.value = 0.0
    }

    private fun cleanupSystemLocationListener() {
        try {
            locationManager.removeUpdates(locationListener)
        } catch (e: Exception) {
            // Ignored
        }
    }

    private fun handleNewLocation(lat: Double, lng: Double, speedKmh: Double) {
        val point = LatLngPoint(lat, lng, System.currentTimeMillis(), speedKmh)
        val currentList = _activePoints.value.toMutableList()

        if (currentList.isNotEmpty()) {
            val lastPoint = currentList.last()
            val segmentDistance = calculateHaversineDistance(
                lastPoint.latitude, lastPoint.longitude,
                lat, lng
            )

            // Ignore jump noises (e.g. coordinates changing wildly on initialization)
            if (segmentDistance < 200.0) {
                _distanceMeters.value += segmentDistance
            }
        }

        currentList.add(point)
        _activePoints.value = currentList

        _currentSpeedKmh.value = round(speedKmh * 10) / 10.0
        if (speedKmh > _maxSpeedKmh.value) {
            _maxSpeedKmh.value = round(speedKmh * 10) / 10.0
        }
    }

    // High fidelity trajectory path simulator that tracks curves, drifts and handles speeds naturally
    private fun runSimulationStep() {
        val mode = _selectedMode.value
        val randomNoise = Random.nextDouble(-0.15, 0.15)
        val currentSpeed = max(0.5, mode.baseSpeedKmh * (1.0 + randomNoise))

        _currentSpeedKmh.value = round(currentSpeed * 10) / 10.0
        if (currentSpeed > _maxSpeedKmh.value) {
            _maxSpeedKmh.value = round(currentSpeed * 10) / 10.0
        }

        // Convert speed (km/h) to delta distance per second (meters/sec)
        // 1 km/h = 1000 / 3600 = 0.27778 meters/second
        val deltaDistance = currentSpeed * 0.27778
        _distanceMeters.value += deltaDistance

        // Update coordinates.
        // Let the simulation angle drift slightly to create a beautiful winding highway/park path
        simAngle += Random.nextDouble(-0.3, 0.3)
        
        // 1 degree latitude = 111,000 meters.
        // 1 degree longitude = 111,000 * cos(lat) meters.
        val deltaLat = (deltaDistance * cos(simAngle)) / 111000.0
        val deltaLng = (deltaDistance * sin(simAngle)) / (111000.0 * cos(simLat * PI / 180.0))

        simLat += deltaLat
        simLng += deltaLng

        val point = LatLngPoint(simLat, simLng, System.currentTimeMillis(), currentSpeed)
        val currentList = _activePoints.value.toMutableList()
        currentList.add(point)
        _activePoints.value = currentList

        // Calculate Average speed
        val durationHrs = _durationSeconds.value / 3600.0
        if (durationHrs > 0) {
            _avgSpeedKmh.value = round(((_distanceMeters.value / 1000.0) / durationHrs) * 10) / 10.0
        }
    }

    private fun calculateHaversineDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371e3 // Earth radius in meters
        val phi1 = lat1 * PI / 180
        val phi2 = lat2 * PI / 180
        val deltaPhi = (lat2 - lat1) * PI / 180
        val deltaLambda = (lon2 - lon1) * PI / 180

        val a = sin(deltaPhi / 2).withPower(2) +
                cos(phi1) * cos(phi2) *
                sin(deltaLambda / 2).withPower(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))

        return r * c
    }

    private fun Double.withPower(p: Int): Double = this.pow(p.toDouble())
}

object TrajectoryParser {
    fun serialize(points: List<LatLngPoint>): String {
        return points.joinToString(";") { "${it.latitude},${it.longitude},${it.timestamp},${it.speed}" }
    }

    fun deserialize(serialized: String): List<LatLngPoint> {
        if (serialized.isEmpty()) return emptyList()
        return try {
            serialized.split(";").mapNotNull {
                val parts = it.split(",")
                if (parts.size >= 4) {
                    LatLngPoint(
                        latitude = parts[0].toDouble(),
                        longitude = parts[1].toDouble(),
                        timestamp = parts[2].toLong(),
                        speed = parts[3].toDouble()
                    )
                } else null
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

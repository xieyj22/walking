package com.example

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MainActivityViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getDatabase(application)
    private val repository = TripRepository(database.tripDao())

    val trackerManager = TripTrackerManager(application)

    // Observable history of all travel logs from SQLite Room base
    val tripHistory: StateFlow<List<Trip>> = repository.allTrips
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Highlighted history log loaded into viewer
    private val _viewingHistoricalTrip = MutableStateFlow<Trip?>(null)
    val viewingHistoricalTrip: StateFlow<Trip?> = _viewingHistoricalTrip.asStateFlow()

    // Unified streaming data flow that coordinates between live GPS lines or viewing records
    val visiblePoints: StateFlow<List<LatLngPoint>> = combine(
        trackerManager.activePoints,
        _viewingHistoricalTrip,
        trackerManager.trackerState
    ) { activePts, viewingTrip, state ->
        if (state != TrackerState.IDLE) {
            activePts
        } else if (viewingTrip != null) {
            TrajectoryParser.deserialize(viewingTrip.routePointsJson)
        } else {
            emptyList()
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun startTracking() {
        _viewingHistoricalTrip.value = null // clear viewer overlays
        trackerManager.startTracking()
    }

    fun pauseTracking() {
        trackerManager.pauseTracking()
    }

    fun stopTracking() {
        trackerManager.stopTracking(repository) { savedTrip ->
            _viewingHistoricalTrip.value = savedTrip
        }
    }

    fun cancelTracking() {
        trackerManager.cancelTracking()
    }

    fun setAmapKey(key: String) {
        trackerManager.setAmapKey(key)
    }

    fun setUseAmapView(use: Boolean) {
        trackerManager.setUseAmapView(use)
    }

    fun toggleSimulationMode(active: Boolean) {
        trackerManager.toggleSimulationMode(active)
    }

    fun selectTripMode(mode: TripMode) {
        trackerManager.selectTripMode(mode)
    }

    fun selectHistoricalTrip(trip: Trip) {
        if (trackerManager.trackerState.value == TrackerState.IDLE) {
            _viewingHistoricalTrip.value = trip
        }
    }

    fun clearViewingTrip() {
        _viewingHistoricalTrip.value = null
    }

    fun deleteTrip(id: Long) {
        viewModelScope.launch {
            if (_viewingHistoricalTrip.value?.id == id) {
                _viewingHistoricalTrip.value = null
            }
            repository.deleteTrip(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            _viewingHistoricalTrip.value = null
            repository.clearAllTrips()
        }
    }
}

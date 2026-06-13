package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class Trip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startTime: Long,
    val endTime: Long,
    val tripMode: String,      // "Walk", "Run", "Cycle", "Drive"
    val distance: Double,     // meters
    val avgSpeed: Double,     // km/h
    val maxSpeed: Double,     // km/h
    val routePointsJson: String // JSON string containing List<LatLngPoint>
)

data class LatLngPoint(
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long,
    val speed: Double // km/h at this specific point
)

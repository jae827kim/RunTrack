package com.runtrack.data.models

data class RunningRecord(
    val id: Int,
    val userId: Int,
    val title: String? = null,
    val description: String? = null,
    val distanceKm: Float,
    val durationMinutes: Int,
    val durationSeconds: Int? = null,
    val startTime: String,
    val endTime: String,
    val shoeId: Int? = null,
    val avgPaceMinPerKm: Float? = null,
    val maxSpeedKmh: Float? = null,
    val avgSpeedKmh: Float? = null,
    val avgHeartRate: Int? = null,
    val caloriesBurned: Float? = null,
    val elevationGainM: Float? = null,
    val temperatureC: Float? = null,
    val difficulty: String? = null,
    val feeling: String? = null,
    val notes: String? = null,
    val createdAt: String,
    val updatedAt: String
)

data class RunningSessionResponse(
    val sessionId: String,
    val startTime: String,
    val shoeId: Int?,
    val status: String
)

data class RunningSessionStartRequest(val shoeId: Int? = null)

data class RunningRecordCreateRequest(
    val title: String? = null,
    val description: String? = null,
    val distanceKm: Float,
    val durationMinutes: Int,
    val durationSeconds: Int? = null,
    val startTime: String,
    val endTime: String? = null,
    val shoeId: Int? = null,
    val avgPaceMinPerKm: Float? = null,
    val maxSpeedKmh: Float? = null,
    val avgSpeedKmh: Float? = null,
    val avgHeartRate: Int? = null,
    val elevationGainM: Float? = null,
    val temperatureC: Double? = null,
    val feeling: String? = null,
    val notes: String? = null
)

data class RunningStatistics(
    val totalDistanceKm: Float,
    val totalRuns: Int,
    val avgDistanceKm: Float,
    val avgPaceMinPerKm: Float,
    val totalDurationMinutes: Int,
    val avgDurationMinutes: Float,
    val totalDurationSeconds: Long? = null,
    val avgDurationSeconds: Float? = null,
    val totalCalories: Float,
    val avgHeartRate: Float? = null,
    val avgElevationGainM: Float? = null
)

/** Null optional values are serialized so PUT can explicitly clear them. */
data class RunningRecordUpdateRequest(
    val distanceKm: Double,
    val durationMinutes: Int,
    val startTime: String,
    val endTime: String,
    val shoeId: Int?,
    val feeling: String?,
    val notes: String?,
    val avgHeartRate: Int?,
    val temperatureC: Double?,
    val durationSeconds: Int? = null
)

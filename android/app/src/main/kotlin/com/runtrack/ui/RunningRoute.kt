package com.runtrack.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal data class RoutePoint(val latitude: Double, val longitude: Double, val time: Long, val accuracy: Float)
internal data class RouteSnapshot(
    val segments: List<List<RoutePoint>> = emptyList(),
    val distanceMeters: Double = 0.0,
    val hasGaps: Boolean = false
)

internal class RunningRoute {
    private val mutable = MutableStateFlow(RouteSnapshot())
    val state = mutable.asStateFlow()
    private var sessionId: String? = null
    private var newSegment = true
    private var lastObservation: Long? = null

    fun start(id: String) {
        if (sessionId == id) return
        sessionId = id
        mutable.value = RouteSnapshot()
        newSegment = true
        lastObservation = null
    }

    fun pause() {
        if (sessionId != null) mutable.value = mutable.value.copy(hasGaps = true)
        newSegment = true
        lastObservation = null
    }

    fun add(point: RoutePoint): Boolean {
        if (sessionId == null || !point.latitude.isFinite() || !point.longitude.isFinite() ||
            point.latitude !in -90.0..90.0 || point.longitude !in -180.0..180.0 ||
            !point.accuracy.isFinite() || point.accuracy !in 0f..30f) return false
        val lastObserved = lastObservation
        if (lastObserved != null && point.time <= lastObserved) return false
        if (lastObserved != null && point.time - lastObserved > 30_000) pause()
        lastObservation = point.time
        val snapshot = mutable.value
        val last = snapshot.segments.lastOrNull()?.lastOrNull()
        if (newSegment || last == null) {
            mutable.value = snapshot.copy(segments = snapshot.segments + listOf(listOf(point)))
            newSegment = false
            return true
        }
        val meters = distanceMeters(last, point)
        val seconds = (point.time - last.time) / 1000.0
        if (seconds <= 0) return false
        if (meters / seconds > 12.0) {
            pause()
            return false
        }
        if (meters < max(5.0, max(last.accuracy, point.accuracy) / 2.0)) return true
        mutable.value = snapshot.copy(
            segments = snapshot.segments.dropLast(1) + listOf(snapshot.segments.last() + point),
            distanceMeters = snapshot.distanceMeters + meters
        )
        return true
    }

    fun clear() {
        sessionId = null
        mutable.value = RouteSnapshot()
        newSegment = true
        lastObservation = null
    }
}

private fun distanceMeters(a: RoutePoint, b: RoutePoint): Double {
    val lat1 = Math.toRadians(a.latitude)
    val lat2 = Math.toRadians(b.latitude)
    val dLat = lat2 - lat1
    val dLon = Math.toRadians(b.longitude - a.longitude)
    val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
    return 2 * 6_371_000.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

internal fun runningPace(elapsedSeconds: Long, distanceMeters: Double): Double? =
    if (elapsedSeconds > 0 && distanceMeters.isFinite() && distanceMeters > 0)
        elapsedSeconds / 60.0 / (distanceMeters / 1000.0) else null

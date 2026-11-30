package com.runtrack.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.runtrack.MainActivity
import com.runtrack.R
import com.runtrack.ui.RoutePoint
import com.runtrack.ui.RunningRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class TrackingPhase { STOPPED, STARTING, ACTIVE, ERROR }
internal data class TrackingStatus(val sessionId: String? = null, val phase: TrackingPhase = TrackingPhase.STOPPED, val message: String? = null)

internal object RunningTracking {
    val route = RunningRoute()
    private val mutable = MutableStateFlow(TrackingStatus())
    val status = mutable.asStateFlow()

    fun start(context: Context, sessionId: String) {
        route.start(sessionId)
        if (mutable.value.sessionId == sessionId && mutable.value.phase in listOf(TrackingPhase.STARTING, TrackingPhase.ACTIVE)) return
        mutable.value = TrackingStatus(sessionId, TrackingPhase.STARTING)
        try {
            ContextCompat.startForegroundService(context, Intent(context, LocationTrackingService::class.java)
                .putExtra(LocationTrackingService.SESSION_ID, sessionId))
        } catch (error: IllegalStateException) {
            Log.e("RunTrackLocation", "Could not start location service", error)
            fail(sessionId, "위치 추적을 시작하지 못했어요. 앱을 연 상태에서 다시 시도해 주세요.")
        } catch (error: SecurityException) {
            Log.e("RunTrackLocation", "Location permission is missing", error)
            fail(sessionId, "정확한 위치 권한을 확인해 주세요.")
        }
    }

    fun update(sessionId: String, phase: TrackingPhase, message: String? = null) {
        if (mutable.value.sessionId == sessionId) mutable.value = TrackingStatus(sessionId, phase, message)
    }

    fun fail(sessionId: String, message: String) {
        if (mutable.value.sessionId != sessionId) return
        route.pause()
        update(sessionId, TrackingPhase.ERROR, message)
    }

    fun stop(context: Context) {
        mutable.value = TrackingStatus()
        context.stopService(Intent(context, LocationTrackingService::class.java))
        route.clear()
    }
}

class LocationTrackingService : Service() {
    companion object {
        internal const val SESSION_ID = "session_id"
        private const val CHANNEL_ID = "runtrack_location"
        private const val NOTIFICATION_ID = 101
    }

    private val handler = Handler(Looper.getMainLooper())
    private val client by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var sessionId: String? = null
    private var lastFixAt = 0L
    private var requestStartedAt = 0L

    private val watchdog = object : Runnable {
        override fun run() {
            val id = sessionId ?: return
            if (SystemClock.elapsedRealtime() - lastFixAt > 30_000) {
                RunningTracking.route.pause()
                RunningTracking.update(id, TrackingPhase.ACTIVE, "GPS 신호가 약해 일부 거리가 누락될 수 있어요.")
            }
            handler.postDelayed(this, 10_000)
        }
    }
    private val callback = object : LocationCallback() {
        override fun onLocationAvailability(availability: LocationAvailability) {
            val id = sessionId ?: return
            if (!availability.isLocationAvailable) {
                RunningTracking.route.pause()
                RunningTracking.update(id, TrackingPhase.ACTIVE, "GPS 신호를 기다리고 있어요. 일부 거리가 누락될 수 있어요.")
            }
        }

        override fun onLocationResult(result: LocationResult) {
            val id = sessionId ?: return
            for (location in result.locations) {
                if (location.elapsedRealtimeNanos < requestStartedAt || !location.hasAccuracy()) continue
                val accepted = RunningTracking.route.add(RoutePoint(
                    location.latitude, location.longitude, location.elapsedRealtimeNanos / 1_000_000, location.accuracy
                ))
                if (accepted) {
                    lastFixAt = SystemClock.elapsedRealtime()
                    RunningTracking.update(id, TrackingPhase.ACTIVE)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(SESSION_ID)
        if (id == null || RunningTracking.status.value.sessionId != id) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (sessionId == id) return START_NOT_STICKY
        sessionId = id
        try {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                throw SecurityException("Precise location permission is required")
            }
            val notification = createNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            requestStartedAt = SystemClock.elapsedRealtimeNanos()
            lastFixAt = SystemClock.elapsedRealtime()
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L)
                .setMinUpdateIntervalMillis(1_000L)
                .build()
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnSuccessListener {
                    if (sessionId == id) RunningTracking.update(id, TrackingPhase.ACTIVE)
                }
                .addOnFailureListener { error ->
                    Log.e("RunTrackLocation", "Could not request location updates", error)
                    RunningTracking.fail(id, "위치 추적을 시작하지 못했어요. 위치 설정을 확인해 주세요.")
                    stopSelf()
                }
            handler.postDelayed(watchdog, 10_000)
        } catch (error: SecurityException) {
            Log.e("RunTrackLocation", "Location permission is missing", error)
            RunningTracking.fail(id, "정확한 위치 권한을 확인해 주세요.")
            stopSelf()
        } catch (error: IllegalStateException) {
            Log.e("RunTrackLocation", "Could not start location service", error)
            RunningTracking.fail(id, "위치 추적을 시작하지 못했어요. 앱을 연 상태에서 다시 시도해 주세요.")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdog)
        client.removeLocationUpdates(callback)
        sessionId?.let { id ->
            if (RunningTracking.status.value.sessionId == id &&
                RunningTracking.status.value.phase in listOf(TrackingPhase.STARTING, TrackingPhase.ACTIVE)) {
                RunningTracking.fail(id, "위치 추적이 중단됐어요. 앱에서 다시 시작해 주세요.")
            }
        }
        sessionId = null
        super.onDestroy()
    }

    private fun createNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "러닝 위치 추적", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val pending = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("RunTrack 러닝 기록 중")
            .setContentText("이동 거리와 경로를 측정하고 있어요.")
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }
}

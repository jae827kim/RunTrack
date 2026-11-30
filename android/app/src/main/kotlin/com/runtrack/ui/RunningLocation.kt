package com.runtrack.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.runtrack.service.RunningTracking
import com.runtrack.service.TrackingPhase

internal data class RunningLocationState(
    val route: RouteSnapshot,
    val hasPermission: Boolean,
    val message: String?,
    val failed: Boolean,
    val requestPermission: () -> Unit,
    val retry: () -> Unit
)

@Composable
internal fun runningLocation(sessionId: String): RunningLocationState {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    fun hasPreciseLocation() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    var permission by remember { mutableStateOf(hasPreciseLocation()) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var requestedNotifications by rememberSaveable(sessionId) { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permission = hasPreciseLocation()
        if (!permission) RunningTracking.route.pause()
    }
    val requestPermission = {
        launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    LaunchedEffect(sessionId) {
        RunningTracking.route.start(sessionId)
        if (!permission) requestPermission()
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    permission = hasPreciseLocation()
                    foreground = true
                }
                Lifecycle.Event.ON_PAUSE -> foreground = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(sessionId, permission, foreground) {
        if (permission && foreground) {
            RunningTracking.start(context, sessionId)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !requestedNotifications &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestedNotifications = true
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val route by RunningTracking.route.state.collectAsStateWithLifecycle()
    val status by RunningTracking.status.collectAsStateWithLifecycle()
    return RunningLocationState(route, permission, status.message, status.phase == TrackingPhase.ERROR,
        requestPermission, { RunningTracking.start(context, sessionId) })
}

@Composable
internal fun RunningRouteMap(state: RunningLocationState) {
    val current = state.route.segments.lastOrNull()?.lastOrNull()
    val camera = rememberCameraPositionState()
    LaunchedEffect(current) {
        if (current != null) {
            camera.position = CameraPosition.fromLatLngZoom(LatLng(current.latitude, current.longitude), 17f)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("러닝 지도", style = MaterialTheme.typography.titleMedium)
        if (current != null) {
            GoogleMap(
                modifier = Modifier.fillMaxWidth().height(280.dp).testTag("runningMap"),
                cameraPositionState = camera
            ) {
                state.route.segments.filter { it.size >= 2 }.forEach { segment ->
                    Polyline(points = segment.map { LatLng(it.latitude, it.longitude) }, color = Color(0xFFFF5722), width = 8f)
                }
                Marker(state = remember(current) { MarkerState(LatLng(current.latitude, current.longitude)) }, title = "현재 위치")
            }
        }
        when {
            !state.hasPermission -> {
                Text("거리 측정에는 정확한 위치 권한이 필요해요.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = state.requestPermission) { Text("위치 권한 허용") }
            }
            state.message != null -> Text(state.message, color = MaterialTheme.colorScheme.error)
            current == null -> Text("GPS 위치를 기다리고 있어요. 기기의 위치 설정을 확인해 주세요.", style = MaterialTheme.typography.bodySmall)
        }
        if (state.failed) Button(onClick = state.retry) { Text("위치 추적 다시 시작") }
        if (state.route.hasGaps) Text("GPS가 끊긴 구간은 거리에 포함되지 않아요.", style = MaterialTheme.typography.bodySmall)
    }
}

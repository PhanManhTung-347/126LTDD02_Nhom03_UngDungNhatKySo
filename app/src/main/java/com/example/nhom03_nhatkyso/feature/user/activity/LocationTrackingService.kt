package com.example.nhom03_nhatkyso.feature.user.activity

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.model.ActivityLocationPoint
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class LocationTrackingService : Service() {

    private val serviceScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val appContainer
        get() = (application as NhatKySoApplication).container

    private val fusedClient by lazy {
        LocationServices.getFusedLocationProviderClient(this)
    }

    private var activityId: String? = null
    private var trackingJob: kotlinx.coroutines.Job? = null
    private var isRequestingUpdates = false

    private val locationRequest: LocationRequest =
        LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            UPDATE_INTERVAL_MILLIS
        )
            .setMinUpdateDistanceMeters(MIN_DISTANCE_METERS)
            .setWaitForAccurateLocation(false)
            .build()

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val currentActivityId = activityId ?: return

            result.locations.forEach { location ->
                serviceScope.launch {
                    try {
                        val activity = findActivity(currentActivityId)
                            ?: return@launch

                        if (
                            activity.isDeleted ||
                            activity.endedAt != null ||
                            activity.isPaused ||
                            !activity.gpsEnabled
                        ) {
                            return@launch
                        }

                        appContainer.activityLocationRepository.savePoint(
                            ActivityLocationPoint(
                                activityId = activity.id,
                                userId = activity.userId,
                                latitude = location.latitude,
                                longitude = location.longitude,
                                accuracyMeters = location.accuracy,
                                recordedAt = location.time
                            )
                        )
                    } catch (error: Exception) {
                        Log.e(TAG, "Không lưu được điểm GPS", error)
                    }
                }
            }
        }
    }

    override fun onStartCommand(
        intent: android.content.Intent?,
        flags: Int,
        startId: Int
    ): Int {
        val id = intent?.getStringExtra(EXTRA_ACTIVITY_ID)

        if (id.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        activityId = id
        createNotificationChannel()
        startAsForeground("Đang chuẩn bị ghi vị trí")

        trackingJob?.cancel()
        trackingJob = serviceScope.launch {
            try {
                appContainer.personalStore.prepare()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Không mở được dữ liệu GPS", error)
                stopTrackingService()
                return@launch
            }
            appContainer.activityRepository.entries.collect { entries ->
                val activity = entries.firstOrNull {
                    it.id == activityId
                }

                when {
                    activity == null ||
                            activity.isDeleted ||
                            activity.endedAt != null ||
                            !activity.gpsEnabled -> {
                        stopLocationUpdates()
                        if (activity?.isDeleted == true) {
                            appContainer.activityLocationRepository.deletePoints(activity.id)
                        }
                        stopTrackingService()
                    }

                    activity.isPaused -> {
                        stopLocationUpdates()
                        updateNotification(
                            "Đã tạm dừng ghi hành trình"
                        )
                    }

                    else -> {
                        startLocationUpdates(activity)
                        updateNotification(
                            "Đang ghi hành trình cho ${activity.title}"
                        )
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun startLocationUpdates(activity: ActivityEntry) {
        if (isRequestingUpdates) return

        val fineGranted = checkSelfPermission(
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted = checkSelfPermission(
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            stopTrackingService()
            return
        }

        try {
            fusedClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                mainLooper
            ).addOnFailureListener { error ->
                Log.e(TAG, "Không nhận được vị trí", error)
                isRequestingUpdates = false
                updateNotification("GPS chưa có tín hiệu, kiểm tra vị trí thiết bị")
            }
            isRequestingUpdates = true
        } catch (error: SecurityException) {
            Log.e(TAG, "Không có quyền vị trí", error)
            stopTrackingService()
        }
    }

    private fun stopLocationUpdates() {
        if (!isRequestingUpdates) return

        fusedClient.removeLocationUpdates(locationCallback)
        isRequestingUpdates = false
    }

    private fun startAsForeground(message: String) {
        val notification = buildNotification(message)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                0
            )
        }
    }

    private fun updateNotification(message: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun buildNotification(message: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Nhật ký số")
            .setContentText(message)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Ghi hành trình hoạt động",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Thông báo khi ứng dụng đang ghi vị trí hoạt động."
        }

        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    private fun findActivity(id: String): ActivityEntry? {
        return appContainer.activityRepository.entries.value
            .firstOrNull { it.id == id }
    }

    private fun stopTrackingService() {
        stopLocationUpdates()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onBind(intent: android.content.Intent?): IBinder? = null

    override fun onDestroy() {
        stopLocationUpdates()
        trackingJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.nhatkyso.action.START_GPS"
        const val EXTRA_ACTIVITY_ID = "extra_activity_id"

        private const val TAG = "LocationTracking"
        private const val CHANNEL_ID = "activity_location"
        private const val NOTIFICATION_ID = 7412
        private const val UPDATE_INTERVAL_MILLIS = 10_000L
        private const val MIN_DISTANCE_METERS = 5f
    }
}
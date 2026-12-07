package com.amazfitnav.companion

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.IBinder
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class NavigationSyncService : Service() {
    private lateinit var locationClient: FusedLocationProviderClient
    private val running = AtomicBoolean(false)
    private val publishing = AtomicBoolean(false)
    private val publisher = Executors.newSingleThreadExecutor()
    private var relay: RelayClient? = null
    private var mode = "MOTORCYCLE"
    private var destinationPlaceId = ""
    private var destinationName = "Destination"
    @Volatile private var lastRoute: NavigationState? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let(::publishLocation)
        }
    }

    override fun onCreate() {
        super.onCreate()
        locationClient = LocationServices.getFusedLocationProviderClient(this)
        val channel = NotificationChannel(CHANNEL_ID, "Active navigation", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopNavigation()
            return START_NOT_STICKY
        }
        val pairingCode = intent?.getStringExtra(EXTRA_PAIRING_CODE) ?: return START_NOT_STICKY
        val accessToken = intent.getStringExtra(EXTRA_ACCESS_TOKEN) ?: return START_NOT_STICKY
        relay = RelayClient(intent.getStringExtra(EXTRA_RELAY_URL) ?: BuildConfig.DEFAULT_RELAY_URL, pairingCode, accessToken)
        mode = intent.getStringExtra(EXTRA_MODE) ?: "MOTORCYCLE"
        destinationPlaceId = intent.getStringExtra(EXTRA_DESTINATION_PLACE_ID) ?: return START_NOT_STICKY
        destinationName = intent.getStringExtra(EXTRA_DESTINATION_NAME) ?: "Destination"
        if (lastRoute?.destinationPlaceId != destinationPlaceId || lastRoute?.mode != mode) lastRoute = null

        startForeground(NOTIFICATION_ID, notification("Waiting for precise GPS…"))
        NavigationUpdates.update(null, "Waiting for precise GPS…")
        if (running.compareAndSet(false, true)) requestLocations()
        return START_STICKY
    }

    private fun requestLocations() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            updateNotification("Precise location permission missing")
            stopNavigation()
            return
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3_000L)
            .setMinUpdateIntervalMillis(1_500L)
            .setMinUpdateDistanceMeters(3f)
            .build()
        locationClient.requestLocationUpdates(request, locationCallback, mainLooper)
    }

    private fun publishLocation(location: Location) {
        if (!running.get() || !publishing.compareAndSet(false, true)) return
        val state = NavigationState(
            revision = System.currentTimeMillis() / 1000,
            stepId = 0,
            mode = mode,
            instruction = "Calculating route…",
            maneuver = "STRAIGHT",
            distanceToTurnMeters = 0.0,
            remainingDistanceMeters = 0.0,
            remainingSeconds = 0.0,
            headingDegrees = if (location.hasBearing()) location.bearing.toDouble() else 0.0,
            speedKph = if (location.hasSpeed()) location.speed * 3.6 else 0.0,
            latitude = location.latitude,
            longitude = location.longitude,
            destinationPlaceId = destinationPlaceId,
            destinationName = destinationName,
        )
        val local = lastRoute?.copy(
            revision = state.revision,
            latitude = state.latitude,
            longitude = state.longitude,
            headingDegrees = state.headingDegrees,
            speedKph = state.speedKph,
        ) ?: state
        NavigationUpdates.update(local, "Updating live location…")
        publisher.execute {
            try {
                val enriched = relay?.publish(state)
                if (running.get() && enriched != null) {
                    lastRoute = enriched
                    NavigationUpdates.update(enriched, "Live route")
                    updateNotification("Navigating to $destinationName • route updated")
                }
            } catch (_: Exception) {
                if (running.get()) {
                    NavigationUpdates.update(local, "Route unavailable • retrying")
                    updateNotification("Relay unavailable • retrying")
                }
            } finally {
                publishing.set(false)
            }
        }
    }

    private fun notification(text: String) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_map)
        .setContentTitle("Bip Max Nav")
        .setContentText(text)
        .setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .addAction(android.R.drawable.ic_media_pause, "Stop", PendingIntent.getService(this, 1, Intent(this, NavigationSyncService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .build()

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    private fun stopNavigation() {
        if (!running.compareAndSet(true, false)) {
            stopSelf()
            return
        }
        locationClient.removeLocationUpdates(locationCallback)
        NavigationUpdates.update(null, "Navigation stopped")
        stopForeground(STOP_FOREGROUND_REMOVE)
        publisher.execute {
            try { relay?.end() } catch (_: Exception) { }
            finally { stopSelf() }
        }
    }

    override fun onDestroy() {
        if (running.compareAndSet(true, false)) locationClient.removeLocationUpdates(locationCallback)
        publisher.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.amazfitnav.companion.STOP"
        const val EXTRA_RELAY_URL = "relay_url"
        const val EXTRA_PAIRING_CODE = "pairing_code"
        const val EXTRA_ACCESS_TOKEN = "access_token"
        const val EXTRA_MODE = "mode"
        const val EXTRA_DESTINATION_PLACE_ID = "destination_place_id"
        const val EXTRA_DESTINATION_NAME = "destination_name"
        private const val CHANNEL_ID = "navigation"
        private const val NOTIFICATION_ID = 1001
    }
}

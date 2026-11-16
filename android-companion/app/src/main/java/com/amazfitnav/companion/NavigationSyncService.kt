package com.amazfitnav.companion

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.max

class NavigationSyncService : Service() {
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Active navigation",
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopNavigation()
            return START_NOT_STICKY
        }

        val relayUrl = intent?.getStringExtra(EXTRA_RELAY_URL) ?: BuildConfig.DEFAULT_RELAY_URL
        val pairingCode = intent?.getStringExtra(EXTRA_PAIRING_CODE) ?: return START_NOT_STICKY
        val mode = intent.getStringExtra(EXTRA_MODE) ?: "MOTORCYCLE"
        val destination = intent.getStringExtra(EXTRA_DESTINATION) ?: "Destination"

        startForeground(NOTIFICATION_ID, notification("Connecting to watch…"))
        if (running.compareAndSet(false, true)) {
            worker = thread(name = "navigation-sync") {
                simulate(relayUrl, pairingCode, mode, destination)
            }
        }
        return START_STICKY
    }

    private fun simulate(relayUrl: String, pairingCode: String, mode: String, destination: String) {
        val relay = RelayClient(relayUrl, pairingCode)
        var revision = 0L
        while (running.get()) {
            val cycle = (revision % 90).toInt()
            val distanceToTurn = max(12.0, 500.0 - cycle * 6.0)
            val state = NavigationState(
                revision = revision,
                stepId = (revision / 90).toInt(),
                mode = mode,
                instruction = if (cycle < 70) "Turn right towards $destination" else "Continue straight",
                maneuver = if (cycle < 70) "TURN_RIGHT" else "STRAIGHT",
                distanceToTurnMeters = distanceToTurn,
                remainingDistanceMeters = max(1200.0, 8400.0 - revision * 15.0),
                remainingSeconds = max(240.0, 900.0 - revision),
                headingDegrees = (revision * 3.0) % 360,
                speedKph = if (mode == "BICYCLE") 22.0 else 46.0,
                latitude = 12.9237,
                longitude = 80.1275,
            )
            try {
                relay.publish(state)
                updateNotification("${state.instruction} • ${distanceToTurn.toInt()} m")
            } catch (error: Exception) {
                updateNotification("Relay unavailable • retrying")
            }
            revision += 3
            try {
                Thread.sleep(3_000)
            } catch (_: InterruptedException) {
                break
            }
        }
    }

    private fun notification(text: String) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_map)
        .setContentTitle("Bip Max Nav")
        .setContentText(text)
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        )
        .addAction(
            android.R.drawable.ic_media_pause,
            "Stop",
            PendingIntent.getService(
                this,
                1,
                Intent(this, NavigationSyncService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        )
        .build()

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    private fun stopNavigation() {
        running.set(false)
        worker?.interrupt()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopNavigation()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.amazfitnav.companion.STOP"
        const val EXTRA_RELAY_URL = "relay_url"
        const val EXTRA_PAIRING_CODE = "pairing_code"
        const val EXTRA_MODE = "mode"
        const val EXTRA_DESTINATION = "destination"
        private const val CHANNEL_ID = "navigation"
        private const val NOTIFICATION_ID = 1001
    }
}

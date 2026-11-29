package com.example.engine.rf

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User-controlled Foreground Service for active RF Survey sessions (Section 21).
 * Explicitly notifies the user when scanning is active and never claims unrestricted background scanning.
 */
class SurveyForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                _serviceActive.value = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                _servicePaused.value = true
                updateNotification("Survey Paused — Tap to return to RF Atlas")
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                _servicePaused.value = false
                updateNotification("Active RF Survey Session — Handset foreground scanning")
                return START_NOT_STICKY
            }
            else -> {
                createChannelIfNeeded()
                _serviceActive.value = true
                _servicePaused.value = false
                startForeground(NOTIFICATION_ID, buildNotification("Active RF Survey Session — Handset foreground scanning"))
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        _serviceActive.value = false
        super.onDestroy()
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "RF Survey Session",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Displays active user-controlled RF survey session status."
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = Intent(this, SurveyForegroundService::class.java).apply { action = ACTION_STOP }
        val pendingStop = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("RF Atlas Survey")
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_media_pause, "Stop", pendingStop)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "rf_atlas_survey_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.example.rf.START"
        const val ACTION_PAUSE = "com.example.rf.PAUSE"
        const val ACTION_RESUME = "com.example.rf.RESUME"
        const val ACTION_STOP = "com.example.rf.STOP"

        private val _serviceActive = MutableStateFlow(false)
        val serviceActive: StateFlow<Boolean> = _serviceActive.asStateFlow()

        private val _servicePaused = MutableStateFlow(false)
        val servicePaused: StateFlow<Boolean> = _servicePaused.asStateFlow()
    }
}

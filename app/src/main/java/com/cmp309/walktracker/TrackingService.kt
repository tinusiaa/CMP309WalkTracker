package com.cmp309.walktracker

import android.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * Keep the application's location tracking alive even when the
 * user minimizes the app or turns off their phone screen by running as a
 * Foreground Service and displaying an ongoing notification
 */
class TrackingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Route the incoming Intent action to the appropriate function
        when (intent?.action) {
            "ACTION_START" -> startForegroundService()
            "ACTION_STOP" -> stopForegroundService()
        }

        return START_STICKY
    }

    //Elevates the standard Service to a Foreground Service
     
    private fun startForegroundService() {
        val channelId = "tracking_channel"
        val notificationManager = getSystemService(NotificationManager::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Walking Tracker",
                NotificationManager.IMPORTANCE_LOW // IMPORTANCE_LOW prevents the phone from buzzing/pinging every second
            )
            notificationManager.createNotificationChannel(channel)
        }

        // Build the ongoing notification that will live in the pull-down shade
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Walking Tracker")
            .setContentText("Recording your walk...")
            .setSmallIcon(R.drawable.ic_menu_mylocation)
            .setOngoing(true) // Prevents the user from accidentally swiping the notification away
            .build()

        startForeground(1, notification)
    }


    //Safely tears down the Foreground Service and removes the notification
    private fun stopForegroundService() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
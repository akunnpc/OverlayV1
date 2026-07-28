package com.example

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat

class OverlayService : Service() {

    private var floatingWindow: FloatingWindow? = null

    companion object {
        const val CHANNEL_ID = "chunk_overlay_channel"
        const val NOTIFICATION_ID = 101
        var isRunning = false
            private set
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForegroundServiceInternal()

        if (Settings.canDrawOverlays(this)) {
            floatingWindow = FloatingWindow(this)
            floatingWindow?.showBubble()
            isRunning = true
        } else {
            stopSelf()
        }
    }

    private fun startForegroundServiceInternal() {
        val notification = createNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (floatingWindow == null) {
            floatingWindow = FloatingWindow(this)
            floatingWindow?.showBubble()
        }
        isRunning = true
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        floatingWindow?.removeOverlay()
        floatingWindow = null
        isRunning = false
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ChunkOverlay Floating Window",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Foreground service for ChunkBase Minecraft overlay bubble and panel"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ChunkOverlay Active")
            .setContentText("Tap floating bubble to view ChunkBase Seed Map over Minecraft")
            .setSmallIcon(R.drawable.ic_grid)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}

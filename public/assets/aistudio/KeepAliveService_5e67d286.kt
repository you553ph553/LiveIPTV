package com.liveiptv.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Service de premier plan : garde le processus en vie pour l'audio d'arrière-plan et les enregistrements. */
class KeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra("text") ?: "Lecture en cours"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder: Notification.Builder
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Lecture et enregistrement", NotificationManager.IMPORTANCE_LOW))
            builder = Notification.Builder(this, CHANNEL)
        } else {
            builder = Notification.Builder(this)
        }
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        builder.setContentTitle("Live IPTV")
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(pi)
        val n = builder.build()
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(1, n)
            }
        } catch (e: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "liveiptv_keep"
    }
}

object Keeper {
    private var started = false

    /** À appeler depuis le thread principal, application au premier plan. */
    fun update(ctx: Context) {
        val app = ctx.applicationContext
        val need = PlayerHolder.keepAlive || Recorder.isActive
        if (need) {
            try {
                val i = Intent(app, KeepAliveService::class.java)
                i.putExtra("text", if (Recorder.isActive) "Enregistrement en cours" else "Lecture audio en arrière-plan")
                if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i) else app.startService(i)
                started = true
            } catch (e: Exception) {
            }
        } else {
            stopIfIdle(app)
        }
    }

    fun stopIfIdle(ctx: Context) {
        if (started && !PlayerHolder.keepAlive && !Recorder.isActive) {
            ctx.applicationContext.stopService(Intent(ctx.applicationContext, KeepAliveService::class.java))
            started = false
        }
    }
}

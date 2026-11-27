package ru.golovach.m4z5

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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// Foreground-сервис: каждую секунду увеличивает счётчик и обновляет уведомление
class CounterService : Service() {

    companion object {
        const val CHANNEL_ID = "counter_channel"
        const val NOTIFICATION_ID = 1
        private val _seconds = MutableStateFlow(0)
        val seconds: StateFlow<Int> = _seconds        // UI подписывается на это значение
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        fun start(ctx: Context) = ctx.startForegroundService(Intent(ctx, CounterService::class.java))
        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, CounterService::class.java))
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Счётчик времени", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        _seconds.value = 0
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, buildNotification(0),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        _running.value = true
        job?.cancel()
        job = scope.launch {
            val nm = getSystemService(NotificationManager::class.java)
            while (isActive) {
                delay(1000)
                _seconds.value++
                nm.notify(NOTIFICATION_ID, buildNotification(_seconds.value))
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(sec: Int): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Счётчик времени")
            .setContentText("Прошло $sec секунд")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        _running.value = false
        super.onDestroy()
    }
}

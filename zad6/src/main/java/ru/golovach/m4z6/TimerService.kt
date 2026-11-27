package ru.golovach.m4z6

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// Обычный (background) started-сервис: ждёт N секунд, показывает уведомление и сам себя останавливает
class TimerService : Service() {

    companion object {
        const val EXTRA_SECONDS = "seconds"
        private const val CHANNEL_ID = "timer_channel"
        private val _left = MutableStateFlow(-1)       // осталось секунд (-1 — таймер не запущен)
        val left: StateFlow<Int> = _left

        fun start(ctx: Context, seconds: Int) =
            ctx.startService(Intent(ctx, TimerService::class.java).putExtra(EXTRA_SECONDS, seconds))
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val seconds = intent?.getIntExtra(EXTRA_SECONDS, 0) ?: 0
        scope.launch {
            for (s in seconds downTo 1) {
                _left.value = s
                delay(1000)
            }
            _left.value = 0
            showDoneNotification(seconds)
            stopSelf(startId)                           // сервис останавливает сам себя
        }
        return START_NOT_STICKY
    }

    private fun showDoneNotification(seconds: Int) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Таймер", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Таймер завершён!")
            .setContentText("Время вышло ($seconds с)")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        nm.notify(System.currentTimeMillis().toInt(), n)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

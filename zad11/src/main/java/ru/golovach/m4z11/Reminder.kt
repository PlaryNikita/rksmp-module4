package ru.golovach.m4z11

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

object Reminder {
    const val HOUR = 20
    const val MINUTE = 0
    private const val PREFS = "reminder"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_NEXT = "next"
    const val CHANNEL_ID = "pill_channel"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun isEnabled(ctx: Context) = prefs(ctx).getBoolean(KEY_ENABLED, false)
    fun nextTime(ctx: Context) = prefs(ctx).getLong(KEY_NEXT, 0L)

    // ближайшие 20:00 — сегодня, если ещё не наступили, иначе завтра
    fun nextTrigger(now: Calendar = Calendar.getInstance()): Calendar =
        (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, HOUR); set(Calendar.MINUTE, MINUTE)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
        }

    private fun pending(ctx: Context, requestCode: Int = 0) = PendingIntent.getBroadcast(
        ctx, requestCode, Intent(ctx, AlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun setExact(ctx: Context, time: Long, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)   // точный будильник
        else
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)        // запасной вариант
    }

    fun enable(ctx: Context) {
        val t = nextTrigger().timeInMillis
        setExact(ctx, t, pending(ctx))
        prefs(ctx).edit().putBoolean(KEY_ENABLED, true).putLong(KEY_NEXT, t).apply()
    }

    fun disable(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(pending(ctx)); am.cancel(pending(ctx, 1))                     // отменяем все будильники
        prefs(ctx).edit().putBoolean(KEY_ENABLED, false).putLong(KEY_NEXT, 0).apply()
    }

    // для проверки: разовый будильник через 10 секунд
    fun testIn10s(ctx: Context) = setExact(ctx, System.currentTimeMillis() + 10_000, pending(ctx, 1))

    fun showNotification(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Напоминания о таблетке", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(
            7, NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Напоминание")
                .setContentText("Время принять таблетку!")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
        )
    }
}

// Срабатывание будильника: показать уведомление и поставить следующий на завтра
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Reminder.showNotification(ctx)
        if (Reminder.isEnabled(ctx)) Reminder.enable(ctx)
    }
}

// После перезагрузки телефона будильники стираются — восстанавливаем
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && Reminder.isEnabled(ctx)) Reminder.enable(ctx)
    }
}

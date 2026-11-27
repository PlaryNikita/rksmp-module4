package ru.golovach.m4z9

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlin.random.Random

const val CHANNEL_ID = "weather_channel"
const val NOTIFICATION_ID = 42
const val KEY_CITY = "city"
const val KEY_TEMP = "temp"
const val KEY_REPORT = "report"

val CITIES = listOf("Москва", "Лондон", "Нью-Йорк", "Токио")

// Общее состояние прогресса, которое видят все параллельные Worker'ы
object Progress {
    val done = ConcurrentHashMap<String, Int>()     // город -> температура
    fun reset() = done.clear()
    fun text(): String {
        val ready = CITIES.filter { done.containsKey(it) }
        val waiting = CITIES - ready.toSet()
        return when {
            ready.isEmpty() -> "Загружаем погоду для ${CITIES.size} городов…"
            waiting.isEmpty() -> "Все данные получены, формируем отчёт…"
            else -> "Готово: ${ready.joinToString(" и ")}, ${waiting.joinToString(", ")} в процессе…"
        }
    }
}

fun createChannel(ctx: Context) {
    ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL_ID, "Прогноз погоды", NotificationManager.IMPORTANCE_LOW)
    )
}

fun progressNotification(ctx: Context, text: String, ongoing: Boolean = true) =
    NotificationCompat.Builder(ctx, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_popup_sync)
        .setContentTitle("Сбор прогноза погоды")
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setOngoing(ongoing)
        .setOnlyAlertOnce(true)
        // показывать уведомление сразу, без 10-секундной задержки Android 12+
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setProgress(CITIES.size, Progress.done.size, false)
        .apply { if (!ongoing) setProgress(0, 0, false).setSmallIcon(android.R.drawable.ic_dialog_info) }
        .build()

fun foregroundInfo(ctx: Context, text: String): ForegroundInfo {
    val n = progressNotification(ctx, text)
    return if (Build.VERSION.SDK_INT >= 29)
        ForegroundInfo(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    else ForegroundInfo(NOTIFICATION_ID, n)
}

fun notifyProgress(ctx: Context) =
    ctx.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, progressNotification(ctx, Progress.text()))

// Worker: загрузка погоды одного города (выполняется параллельно с другими)
class CityWeatherWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun getForegroundInfo() = foregroundInfo(applicationContext, Progress.text())

    override suspend fun doWork(): Result {
        val city = inputData.getString(KEY_CITY) ?: return Result.failure()
        notifyProgress(applicationContext)                    // постоянное (ongoing) уведомление
        delay(Random.nextLong(6000, 16000))                    // имитация сети
        val temp = Random.nextInt(-5, 25)
        Progress.done[city] = temp
        // обновляем общее уведомление по мере завершения Worker'ов
        notifyProgress(applicationContext)
        return Result.success(workDataOf(KEY_CITY to city, KEY_TEMP to temp))
    }
}

// Финальный Worker: объединяет результаты всех городов (ArrayCreatingInputMerger)
class ReportWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun getForegroundInfo() = foregroundInfo(applicationContext, Progress.text())

    override suspend fun doWork(): Result {
        // финальный Worker работает как foreground (setForeground), уведомление то же самое
        setForeground(foregroundInfo(applicationContext, "Все данные получены, формируем отчёт…"))
        delay(2500)
        val cities = inputData.getStringArray(KEY_CITY) ?: emptyArray()
        val temps = inputData.getIntArray(KEY_TEMP) ?: IntArray(0)
        val avg = if (temps.isEmpty()) 0 else temps.average().roundToInt()
        val sign = if (avg > 0) "+" else ""
        val report = cities.zip(temps.toList()).joinToString("\n") { (c, t) -> "$c: ${if (t > 0) "+" else ""}$t°C" } +
                "\nСредняя температура: $sign$avg°C"
        // последнее обновление уведомления — обычное (не ongoing) уведомление с итогом
        applicationContext.getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID + 1, progressNotification(applicationContext, "Отчёт готов! Средняя температура $sign$avg°C", ongoing = false))
        return Result.success(workDataOf(KEY_REPORT to report))
    }
}

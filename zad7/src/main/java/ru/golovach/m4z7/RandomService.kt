package ru.golovach.m4z7

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.random.Random

// Bound-сервис: пока к нему кто-то подключён, раз в секунду генерирует случайное число 0..100
class RandomService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): RandomService = this@RandomService
    }

    private val binder = LocalBinder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _number = MutableStateFlow<Int?>(null)
    val number: StateFlow<Int?> = _number
    private val _generated = MutableStateFlow(0)
    val generated: StateFlow<Int> = _generated

    override fun onCreate() {
        super.onCreate()
        Log.d("RandomService", "onCreate")
        scope.launch {
            while (isActive) {
                _number.value = Random.nextInt(0, 101)
                _generated.value++
                delay(1000)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder {
        Log.d("RandomService", "onBind")
        return binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.d("RandomService", "onUnbind")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        Log.d("RandomService", "onDestroy — генерация остановлена")
        scope.cancel()
        super.onDestroy()
    }
}

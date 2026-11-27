package ru.golovach.m4z7

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {

    private val service = MutableStateFlow<RandomService?>(null)
    private var bound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service.value = (binder as RandomService.LocalBinder).getService()
        }
        override fun onServiceDisconnected(name: ComponentName?) { service.value = null }
    }

    private fun connect() {
        if (!bound) bound = bindService(Intent(this, RandomService::class.java), connection, Context.BIND_AUTO_CREATE)
    }

    private fun disconnect() {
        if (bound) { unbindService(connection); bound = false }
        service.value = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    val s by service.collectAsState()
                    val number by (s?.number ?: flowOf(null)).collectAsState(null)
                    val count by (s?.generated ?: flowOf(0)).collectAsState(0)
                    RandomScreen(s != null, number, count, ::connect, ::disconnect)
                }
            }
        }
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }
}

@Composable
fun RandomScreen(connected: Boolean, number: Int?, count: Int, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Bound Service", style = MaterialTheme.typography.titleMedium)
        Text(
            if (connected) "Подключено к сервису" else "Нет подключения",
            color = if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
        Text(
            if (connected && number != null) "$number" else "—",
            fontSize = 120.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 24.dp)
        )
        Text(
            if (connected) "Последнее случайное число (0..100), сгенерировано чисел: $count" else "Подключитесь, чтобы получать числа",
            style = MaterialTheme.typography.bodyMedium
        )
        Row(Modifier.padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(enabled = !connected, onClick = onConnect) { Text("Подключиться") }
            OutlinedButton(enabled = connected, onClick = onDisconnect) { Text("Отключиться") }
        }
    }
}

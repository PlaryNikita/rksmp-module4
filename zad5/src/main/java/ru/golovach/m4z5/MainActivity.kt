package ru.golovach.m4z5

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { CounterScreen() } } }
    }
}

@Composable
fun CounterScreen() {
    val ctx = LocalContext.current
    val seconds by CounterService.seconds.collectAsStateWithLifecycle()
    val running by CounterService.running.collectAsStateWithLifecycle()
    // на Android 13+ уведомления требуют разрешения
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        CounterService.start(ctx)
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Foreground-сервис", style = MaterialTheme.typography.titleMedium)
        Text("$seconds", fontSize = 96.sp, fontWeight = FontWeight.Bold)
        Text("секунд", style = MaterialTheme.typography.titleLarge)
        Text(
            if (running) "Сервис работает" else "Сервис остановлен",
            color = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(top = 16.dp)
        )
        Row(Modifier.padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(enabled = !running, onClick = {
                if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else CounterService.start(ctx)
            }) { Text("Старт") }
            OutlinedButton(enabled = running, onClick = { CounterService.stop(ctx) }) { Text("Стоп") }
        }
    }
}

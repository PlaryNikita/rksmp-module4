package ru.golovach.m4z6

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { TimerScreen() } } }
    }
}

@Composable
fun TimerScreen() {
    val ctx = LocalContext.current
    var input by remember { mutableStateOf("10") }
    val left by TimerService.left.collectAsStateWithLifecycle()
    val seconds = input.toIntOrNull()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        seconds?.let { TimerService.start(ctx, it) }
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Одноразовый таймер", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = input,
            onValueChange = { input = it.filter(Char::isDigit).take(4) },
            label = { Text("Количество секунд") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.padding(top = 24.dp)
        )
        Button(
            enabled = seconds != null && seconds > 0 && left <= 0,
            onClick = {
                if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else TimerService.start(ctx, seconds!!)
            },
            modifier = Modifier.padding(top = 16.dp)
        ) { Text("Запустить таймер") }
        Text(
            when {
                left > 0 -> "$left"
                left == 0 -> "Готово!"
                else -> "—"
            },
            fontSize = 72.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 32.dp)
        )
        Text(
            when {
                left > 0 -> "сервис ждёт… (можно свернуть приложение)"
                left == 0 -> "Сервис показал уведомление и остановился"
                else -> "таймер не запущен"
            },
            color = MaterialTheme.colorScheme.outline
        )
    }
}

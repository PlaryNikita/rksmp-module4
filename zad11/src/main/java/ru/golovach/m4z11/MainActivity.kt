package ru.golovach.m4z11

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { PillScreen() } } }
    }
}

fun describe(next: Long): String {
    val now = Calendar.getInstance()
    val t = Calendar.getInstance().apply { timeInMillis = next }
    val day = if (t.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)) "сегодня" else "завтра"
    return "Следующее напоминание: $day в %02d:%02d".format(t.get(Calendar.HOUR_OF_DAY), t.get(Calendar.MINUTE))
}

@Composable
fun PillScreen() {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(Reminder.isEnabled(ctx)) }
    var next by remember { mutableLongStateOf(Reminder.nextTime(ctx)) }
    var testInfo by remember { mutableStateOf("") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Напоминание о таблетке", fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text("Каждый день в 20:00", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 24.dp)) {
            Box(Modifier.size(20.dp).clip(CircleShape).background(if (enabled) Color(0xFF2E7D32) else Color.Gray))
            Text(if (enabled) "  Включено" else "  Выключено", fontSize = 20.sp)
        }
        if (enabled) Text(describe(next), modifier = Modifier.padding(top = 12.dp), fontSize = 18.sp)
        Button(
            onClick = {
                if (enabled) Reminder.disable(ctx) else Reminder.enable(ctx)
                enabled = Reminder.isEnabled(ctx); next = Reminder.nextTime(ctx)
            },
            modifier = Modifier.padding(top = 32.dp).fillMaxWidth().height(64.dp),
            colors = if (enabled) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors()
        ) { Text(if (enabled) "Выключить напоминание" else "Включить напоминание", fontSize = 18.sp) }
        TextButton(onClick = { Reminder.testIn10s(ctx); testInfo = "Тестовое уведомление придёт через 10 секунд" },
            modifier = Modifier.padding(top = 24.dp)) { Text("Проверить уведомление (через 10 с)") }
        if (testInfo.isNotEmpty()) Text(testInfo, style = MaterialTheme.typography.bodySmall)
    }
}

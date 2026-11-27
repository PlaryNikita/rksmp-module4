package ru.golovach.m4z9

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
import androidx.work.*
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createChannel(this)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { WeatherScreen() } } }
    }
}

const val WORK = "weather_report"

@Composable
fun WeatherScreen() {
    val ctx = LocalContext.current
    val wm = remember { WorkManager.getInstance(ctx) }
    val infos by wm.getWorkInfosForUniqueWorkFlow(WORK).collectAsState(initial = emptyList())
    val busy = infos.any { !it.state.isFinished }
    val report = infos.firstOrNull { it.tags.contains("report") && it.state == WorkInfo.State.SUCCEEDED }
        ?.outputData?.getString(KEY_REPORT)

    // текст прогресса для экрана (тот же, что в уведомлении)
    var progressText by remember { mutableStateOf("") }
    LaunchedEffect(busy) { while (busy) { progressText = Progress.text(); delay(500) } }

    fun start() {
        Progress.reset()
        val cityWorks = CITIES.map {
            OneTimeWorkRequestBuilder<CityWeatherWorker>()
                .setInputData(workDataOf(KEY_CITY to it))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .addTag("city").build()
        }
        val reportWork = OneTimeWorkRequestBuilder<ReportWorker>()
            .setInputMerger(ArrayCreatingInputMerger::class.java)   // собираем выходы всех городов в массивы
            .addTag("report").build()
        // параллельно все города -> затем финальный отчёт
        wm.beginUniqueWork(WORK, ExistingWorkPolicy.REPLACE, cityWorks).then(reportWork).enqueue()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        Text("Прогноз погоды", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Города: ${CITIES.joinToString()}", style = MaterialTheme.typography.bodyMedium)
        Button(
            enabled = !busy,
            onClick = { if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else start() },
            modifier = Modifier.padding(top = 24.dp)
        ) { Text("Собрать прогноз") }
        Spacer(Modifier.height(24.dp))
        if (busy) {
            CircularProgressIndicator()
            Text(progressText, modifier = Modifier.padding(top = 12.dp))
            Text("Статусы Worker'ов:", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
            infos.forEach { i ->
                Text("• ${if (i.tags.contains("report")) "Отчёт" else "Город"}: ${i.state}", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (!busy && report != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Отчёт готов!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(report, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

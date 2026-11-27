package ru.golovach.m4z8

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.work.*
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { ProcessScreen() } } }
    }
}

const val CHAIN = "photo_chain"

@Composable
fun ProcessScreen() {
    val ctx = LocalContext.current
    val wm = remember { WorkManager.getInstance(ctx) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var failStep by remember { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked = it }

    // наблюдаем за всеми Worker'ами цепочки
    val infos by wm.getWorkInfosForUniqueWorkFlow(CHAIN).collectAsState(initial = emptyList())
    val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
    val failedAll = infos.filter { it.state == WorkInfo.State.FAILED }
    // при сбое шага зависимые Worker'ы тоже получают FAILED — берём тот, где есть текст ошибки
    val failed = failedAll.firstOrNull { it.outputData.getString(KEY_ERROR) != null } ?: failedAll.firstOrNull()
    val last = infos.firstOrNull { it.tags.contains("upload") }
    val busy = infos.any { !it.state.isFinished }

    val status = when {
        running?.tags?.contains("compress") == true -> "Сжимаем фото…"
        running?.tags?.contains("watermark") == true -> "Добавляем водяной знак…"
        running?.tags?.contains("upload") == true -> "Загружаем в облако…"
        busy -> "Ожидание следующего шага…"
        failed != null -> "Ошибка!"
        last?.state == WorkInfo.State.SUCCEEDED -> "Готово! Фото загружено"
        else -> "Выберите фото и нажмите кнопку"
    }
    val progress = running?.progress?.getInt(KEY_PROGRESS, 0) ?: 0

    fun start() {
        val src: File = picked?.let { uri ->
            File(ctx.cacheDir, "original.jpg").also { f ->
                ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
            }
        } ?: createDemoPhoto(ctx)
        val input = workDataOf(KEY_PATH to src.absolutePath, KEY_FAIL_STEP to failStep)
        val compress = OneTimeWorkRequestBuilder<CompressWorker>().setInputData(input).addTag("compress").build()
        val watermark = OneTimeWorkRequestBuilder<WatermarkWorker>().addTag("watermark").build()
        val upload = OneTimeWorkRequestBuilder<UploadWorker>().addTag("upload").build()
        // последовательная цепочка: каждый шаг зависит от предыдущего
        wm.beginUniqueWork(CHAIN, ExistingWorkPolicy.REPLACE, compress)
            .then(watermark)
            .then(upload)
            .enqueue()
    }

    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Обработка фото перед загрузкой", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        Text(status, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (running != null) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            Text("$progress %", modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(enabled = !busy, onClick = {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }) { Text(if (picked == null) "Выбрать фото (иначе — тестовое)" else "Фото выбрано ✓") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Сбой на шаге: ")
            listOf(0 to "нет", 1 to "1", 2 to "2", 3 to "3").forEach { (v, t) ->
                FilterChip(selected = failStep == v, onClick = { failStep = v }, label = { Text(t) },
                    modifier = Modifier.padding(horizontal = 2.dp))
            }
        }
        Button(enabled = !busy, onClick = ::start, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("Начать обработку и загрузку")
        }
        Spacer(Modifier.height(16.dp))
        // результат или ошибка
        when {
            failed != null -> Text(
                "${failed.outputData.getString(KEY_ERROR) ?: "Ошибка"}. Цепочка отменена, следующие шаги не выполнялись.",
                color = MaterialTheme.colorScheme.error
            )
            last?.state == WorkInfo.State.SUCCEEDED -> {
                val path = last.outputData.getString(KEY_PATH)
                Text("Файл: ${path?.let { File(it).name }}\n$path", style = MaterialTheme.typography.bodySmall)
                val bmp = remember(path) { path?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() } }
                bmp?.let {
                    Image(it, null, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(220.dp).padding(top = 8.dp))
                }
            }
        }
    }
}

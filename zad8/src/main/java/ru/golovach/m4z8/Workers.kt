package ru.golovach.m4z8

import android.content.Context
import android.graphics.*
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

const val KEY_PATH = "path"
const val KEY_PROGRESS = "progress"
const val KEY_FAIL_STEP = "fail_step"
const val KEY_ERROR = "error"

// Общая часть: имитация прогресса 0..100 % для каждого шага
abstract class StepWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    abstract val stepNumber: Int
    abstract suspend fun process(input: File): File

    override suspend fun doWork(): Result {
        val path = inputData.getString(KEY_PATH) ?: return Result.failure(workDataOf(KEY_ERROR to "нет входного файла"))
        for (p in 0..100 step 10) {
            setProgress(workDataOf(KEY_PROGRESS to p))
            delay(250)
        }
        // по флагу из UI можно смоделировать сбой шага — вся цепочка отменится
        if (inputData.getInt(KEY_FAIL_STEP, 0) == stepNumber)
            return Result.failure(workDataOf(KEY_ERROR to "Сбой на шаге $stepNumber"))
        return try {
            val out = withContext(Dispatchers.IO) { process(File(path)) }
            // выход шага становится входом следующего
            Result.success(workDataOf(KEY_PATH to out.absolutePath, KEY_FAIL_STEP to inputData.getInt(KEY_FAIL_STEP, 0)))
        } catch (e: Exception) {
            Result.failure(workDataOf(KEY_ERROR to (e.message ?: "ошибка")))
        }
    }
}

// Worker 1 — сжатие фото (уменьшение размера + JPEG 60 %)
class CompressWorker(ctx: Context, p: WorkerParameters) : StepWorker(ctx, p) {
    override val stepNumber = 1
    override suspend fun process(input: File): File {
        val src = BitmapFactory.decodeFile(input.absolutePath) ?: error("Не удалось прочитать фото")
        val scale = minOf(1f, 1280f / maxOf(src.width, src.height))
        val bmp = Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true)
        val out = File(applicationContext.cacheDir, "step1_compressed.jpg")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 60, it) }
        return out
    }
}

// Worker 2 — водяной знак (подпись в углу)
class WatermarkWorker(ctx: Context, p: WorkerParameters) : StepWorker(ctx, p) {
    override val stepNumber = 2
    override suspend fun process(input: File): File {
        val bmp = BitmapFactory.decodeFile(input.absolutePath).copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = bmp.width / 18f
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }
        val text = "© Головач Н.Е. ИКБО-63-23"
        c.drawText(text, bmp.width - paint.measureText(text) - 24f, bmp.height - 32f, paint)
        val out = File(applicationContext.cacheDir, "step2_watermark.jpg")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return out
    }
}

// Worker 3 — "загрузка в облако" (имитация: копирование в папку cloud)
class UploadWorker(ctx: Context, p: WorkerParameters) : StepWorker(ctx, p) {
    override val stepNumber = 3
    override suspend fun process(input: File): File {
        val dir = File(applicationContext.filesDir, "cloud").apply { mkdirs() }
        val name = "photo_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
        return input.copyTo(File(dir, name), overwrite = true)
    }
}

// Тестовое фото, если пользователь ничего не выбрал
fun createDemoPhoto(ctx: Context): File {
    val bmp = Bitmap.createBitmap(2400, 1600, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint().apply {
        shader = LinearGradient(0f, 0f, 2400f, 1600f, Color.rgb(33, 150, 243), Color.rgb(255, 152, 0), Shader.TileMode.CLAMP)
    }
    c.drawRect(0f, 0f, 2400f, 1600f, p)
    c.drawCircle(1700f, 500f, 260f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.YELLOW })
    val f = File(ctx.cacheDir, "original.jpg")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 100, it) }
    return f
}

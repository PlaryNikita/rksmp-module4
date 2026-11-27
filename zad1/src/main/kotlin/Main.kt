import kotlinx.coroutines.*
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import kotlin.random.Random
import kotlin.system.measureTimeMillis

// Задание 1. Параллельная загрузка и обработка нескольких источников данных

// Вероятность "случайного сбоя" каждой операции
const val FAIL_CHANCE = 0.25

class LoadException(message: String) : Exception(message)

suspend fun loadUsers(): List<String> {
    delay(1800)
    if (Random.nextDouble() < FAIL_CHANCE) throw LoadException("сервер пользователей не отвечает")
    return listOf("Анна", "Борис", "Виктор", "Галина", "Дмитрий")
}

suspend fun loadSales(): Map<String, Int> {
    delay(1200)
    if (Random.nextDouble() < FAIL_CHANCE) throw LoadException("ошибка чтения статистики продаж")
    return mapOf("Ноутбуки" to 14, "Смартфоны" to 37, "Наушники" to 52)
}

suspend fun loadWeather(): List<String> {
    delay(2500)
    if (Random.nextDouble() < FAIL_CHANCE) throw LoadException("сервис погоды недоступен")
    return listOf("Москва: -3°C", "Санкт-Петербург: -1°C", "Казань: -6°C")
}

// Результат одной задачи: либо данные, либо понятное сообщение об ошибке
sealed class Result<out T> {
    data class Ok<T>(val data: T) : Result<T>()
    data class Fail(val message: String) : Result<Nothing>()
}

// try-catch внутри async: исключение не "роняет" всю программу
fun <T> CoroutineScope.safeAsync(name: String, block: suspend () -> T): Deferred<Result<T>> = async {
    try {
        val start = System.currentTimeMillis()
        val r = block()
        println("  [${Thread.currentThread().name}] $name — готово за ${System.currentTimeMillis() - start} мс")
        Result.Ok(r)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        println("  [${Thread.currentThread().name}] $name — СБОЙ: ${e.message}")
        Result.Fail("$name: ${e.message}")
    }
}

fun main() = runBlocking {
    // вывод в UTF-8, чтобы кириллица в консоли IDE отображалась корректно
    System.setOut(PrintStream(FileOutputStream(FileDescriptor.out), true, "UTF-8"))
    println("=== Параллельная загрузка трёх источников ===")
    var users: Result<List<String>>
    var sales: Result<Map<String, Int>>
    var weather: Result<List<String>>

    val time = measureTimeMillis {
        val u = safeAsync("Пользователи") { loadUsers() }
        val s = safeAsync("Продажи") { loadSales() }
        val w = safeAsync("Погода") { loadWeather() }
        // ждём завершения ВСЕХ трёх задач
        users = u.await(); sales = s.await(); weather = w.await()
    }

    println()
    println("--- Результаты ---")
    when (val r = users) {
        is Result.Ok -> println("Пользователи (${r.data.size}): ${r.data.joinToString()}")
        is Result.Fail -> println("Не удалось загрузить пользователей -> ${r.message}")
    }
    when (val r = sales) {
        is Result.Ok -> println("Продажи за день: " + r.data.entries.joinToString { "${it.key} = ${it.value} шт." } +
                " (всего ${r.data.values.sum()} шт.)")
        is Result.Fail -> println("Не удалось загрузить продажи -> ${r.message}")
    }
    when (val r = weather) {
        is Result.Ok -> println("Погода: " + r.data.joinToString("; "))
        is Result.Fail -> println("Не удалось загрузить погоду -> ${r.message}")
    }
    val failed = listOf(users, sales, weather).count { it is Result.Fail }
    println()
    if (failed == 0) println("Все задачи выполнены успешно.")
    else println("Внимание: $failed из 3 задач завершились с ошибкой, остальные данные получены.")
    println("Общее время выполнения: $time мс (≈ ${"%.1f".format(time / 1000.0)} с; последовательно было бы ≈ 5.5 с)")
}

import kotlinx.coroutines.*
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import java.io.File
import java.security.MessageDigest

// Задание 2. Поиск дубликатов в больших файлах с timeout и отменой

// suspend-функция: SHA-256 содержимого файла (читаем блоками, проверяем отмену)
suspend fun sha256(file: File): String = withContext(Dispatchers.IO) {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            ensureActive()                       // корутина реагирует на отмену
            val n = input.read(buf)
            if (n <= 0) break
            md.update(buf, 0, n)
        }
    }
    // небольшая искусственная задержка, чтобы был виден эффект таймаута
    delay(SLOW_MS)
    md.digest().joinToString("") { "%02x".format(it) }
}

var SLOW_MS = 300L

// Один запуск поиска с заданным таймаутом
suspend fun search(dir: File, timeoutSec: Long) = coroutineScope {
    println("Таймаут: $timeoutSec с, имитация чтения: $SLOW_MS мс на файл")
    // все json-файлы в папке и подпапках
    val files = dir.walkTopDown().filter { it.isFile && it.extension.equals("json", true) }.toList()
    println("Найдено json-файлов: ${files.size}")

    val start = System.currentTimeMillis()
    val groups = withTimeoutOrNull(timeoutSec * 1000) {
        // параллельно считаем хэши всех файлов
        files.map { f ->
            async(Dispatchers.Default) {
                val h = sha256(f)
                println("  ${f.relativeTo(dir)} -> ${h.take(16)}…")
                f to h
            }
        }.awaitAll()
            .groupBy({ it.second }, { it.first })
            .filterValues { it.size > 1 }
    }
    val time = System.currentTimeMillis() - start

    if (groups == null) {
        // withTimeoutOrNull уже отменил все дочерние корутины
        println("Поиск прерван по таймауту (прошло $time мс)")
        return@coroutineScope
    }
    println("Поиск завершён за $time мс")
    if (groups.isEmpty()) {
        println("Дубликаты не найдены")
    } else {
        println("Найдено групп дубликатов: ${groups.size}")
        groups.entries.forEachIndexed { i, (hash, list) ->
            println("Группа ${i + 1} (SHA-256 ${hash.take(16)}…):")
            list.forEach { println("   - ${it.relativeTo(dir)} (${it.length()} байт)") }
        }
    }
}

fun main(args: Array<String>) = runBlocking {
    // вывод в UTF-8, чтобы кириллица в консоли IDE отображалась корректно
    System.setOut(PrintStream(FileOutputStream(FileDescriptor.out), true, "UTF-8"))
    // путь можно передать аргументом; по умолчанию — папка testdata модуля
    val dir = args.getOrNull(0)?.let { File(it) }
        ?: listOf(File("testdata"), File("zad2/testdata")).firstOrNull { it.isDirectory }
        ?: File(".")
    println("Папка поиска: ${dir.absolutePath}")

    println("\n=== Запуск 1: обычный поиск ===")
    SLOW_MS = 300
    search(dir, timeoutSec = args.getOrNull(1)?.toLongOrNull() ?: 5)

    println("\n=== Запуск 2: медленный диск, таймаут 1 с (демонстрация отмены) ===")
    SLOW_MS = 1500
    search(dir, timeoutSec = 1)
}

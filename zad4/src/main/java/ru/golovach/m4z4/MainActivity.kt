package ru.golovach.m4z4

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import org.json.JSONArray
import kotlin.random.Random

// ---------- модели ----------
data class Post(val id: Int, val author: String, val text: String, val likes: Int)
data class Comment(val postId: Int, val author: String, val text: String)

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val data: T) : Load<T>
    data class Error(val message: String) : Load<Nothing>
}

data class PostUi(
    val post: Post,
    val avatar: Load<Color> = Load.Loading,
    val comments: Load<List<Comment>> = Load.Loading
) {
    val state: String get() = when {
        avatar is Load.Loading || comments is Load.Loading -> "Loading"
        avatar is Load.Error || comments is Load.Error -> "Error"
        else -> "Ready"
    }
}

// ---------- "сеть" (имитация) ----------
object FakeApi {
    private val palette = listOf(0xFFE57373, 0xFF64B5F6, 0xFF81C784, 0xFFFFB74D, 0xFFBA68C8, 0xFF4DB6AC)

    // чтение JSON из assets — в IO-потоке
    suspend fun loadPosts(ctx: Context): List<Post> = withContext(Dispatchers.IO) {
        delay(700)
        val arr = JSONArray(ctx.assets.open("posts.json").bufferedReader().readText())
        (0 until arr.length()).map { i ->
            arr.getJSONObject(i).run { Post(getInt("id"), getString("author"), getString("text"), getInt("likes")) }
        }
    }

    suspend fun loadAvatar(post: Post): Color {
        delay(Random.nextLong(500, 3000))
        if (Random.nextInt(100) < 15) throw Exception("аватар не загрузился")
        return Color(palette[post.author.hashCode().mod(palette.size)])
    }

    suspend fun loadComments(ctx: Context, postId: Int): List<Comment> = withContext(Dispatchers.IO) {
        delay(Random.nextLong(800, 4000))
        if (Random.nextInt(100) < 15) throw Exception("ошибка загрузки комментариев")
        val arr = JSONArray(ctx.assets.open("comments.json").bufferedReader().readText())
        (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.getInt("postId") == postId }   // фильтр по postId
            .map { Comment(it.getInt("postId"), it.getString("author"), it.getString("text")) }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { FeedScreen() } } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()               // scope, привязанный к composable
    val posts = remember { mutableStateListOf<PostUi>() }
    var loadingFeed by remember { mutableStateOf(false) }
    var feedJob by remember { mutableStateOf<Job?>(null) }
    var reloads by remember { mutableIntStateOf(0) }

    fun update(id: Int, f: (PostUi) -> PostUi) {
        val i = posts.indexOfFirst { it.post.id == id }
        if (i >= 0) posts[i] = f(posts[i])
    }

    fun load() {
        feedJob?.cancel()                               // Job.cancel(): отменяем все дочерние загрузки
        posts.clear()
        feedJob = scope.launch {
            loadingFeed = true
            val list = try { FakeApi.loadPosts(ctx) } catch (e: Exception) { emptyList() }
            loadingFeed = false
            list.forEach { post ->
                posts.add(PostUi(post))                // карточка появляется сразу, в состоянии Loading
                launch {
                    // параллельная загрузка подзадач одного поста; сбой одной не отменяет другую
                    supervisorScope {
                        val avatar = async {
                            try { Load.Ready(FakeApi.loadAvatar(post)) }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { Load.Error(e.message ?: "ошибка") }
                        }
                        val comments = async {
                            try { Load.Ready(FakeApi.loadComments(ctx, post.id)) }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { Load.Error(e.message ?: "ошибка") }
                        }
                        // показываем результат каждой подзадачи по мере готовности
                        launch { val a = avatar.await(); update(post.id) { it.copy(avatar = a) } }
                        launch { val c = comments.await(); update(post.id) { it.copy(comments = c) } }
                    }
                }
                delay(150)
            }
        }
    }

    LaunchedEffect(Unit) { load() }

    val ready = posts.count { it.state == "Ready" }
    val errors = posts.count { it.state == "Error" }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Лента") },
            actions = {
                TextButton(onClick = { reloads++; load() }) {
                    Icon(Icons.Default.Refresh, null); Text(" Обновить")
                }
            }
        )
    }) { pad ->
        Column(Modifier.padding(pad)) {
            Text(
                "Постов: ${posts.size} • готово: $ready • ошибок: $errors • загружается: ${posts.size - ready - errors} • обновлений: $reloads",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
            if (loadingFeed) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(posts, key = { it.post.id }) { PostCard(it) }
            }
        }
    }
}

@Composable
fun PostCard(ui: PostUi) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(ui.avatar, ui.post.author)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(ui.post.author, fontWeight = FontWeight.Bold)
                    Text("♥ ${ui.post.likes}", style = MaterialTheme.typography.labelSmall)
                }
                StateChip(ui.state)
            }
            Text(ui.post.text, modifier = Modifier.padding(vertical = 8.dp))
            HorizontalDivider()
            when (val c = ui.comments) {
                Load.Loading -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("  Загрузка комментариев…", style = MaterialTheme.typography.bodySmall)
                }
                is Load.Error -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    Text("  Комментарии недоступны: ${c.message}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                is Load.Ready -> if (c.data.isEmpty())
                    Text("Комментариев нет", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                else Column(Modifier.padding(top = 6.dp)) {
                    Text("Комментарии (${c.data.size}):", style = MaterialTheme.typography.labelMedium)
                    c.data.forEach { Text("• ${it.author}: ${it.text}", style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
fun Avatar(state: Load<Color>, name: String) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(
            when (state) { is Load.Ready -> state.data; else -> Color.LightGray }
        ),
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            Load.Loading -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            is Load.Error -> Icon(Icons.Default.Warning, "ошибка", tint = Color.DarkGray)   // placeholder
            is Load.Ready -> Text(name.take(1), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun StateChip(state: String) {
    val color = when (state) { "Ready" -> Color(0xFF2E7D32); "Error" -> Color(0xFFC62828); else -> Color(0xFF757575) }
    Text(
        state, color = Color.White, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(CircleShape).background(color).padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

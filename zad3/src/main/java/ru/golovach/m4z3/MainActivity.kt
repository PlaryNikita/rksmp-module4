package ru.golovach.m4z3

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// ---------- модель и сеть ----------
data class Repo(val fullName: String, val description: String, val stars: Int, val language: String)

object GitHubApi {
    // поиск репозиториев через открытый REST API GitHub
    suspend fun search(query: String): List<Repo> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query, "UTF-8")
        val conn = URL("https://api.github.com/search/repositories?q=$q&sort=stars&per_page=20")
            .openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 10_000; conn.readTimeout = 10_000
        try {
            if (conn.responseCode == 403) throw Exception("Превышен лимит запросов GitHub, подождите минуту")
            if (conn.responseCode != 200) throw Exception("HTTP ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val items = json.getJSONArray("items")
            (0 until items.length()).map { i ->
                val o = items.getJSONObject(i)
                Repo(
                    fullName = o.getString("full_name"),
                    description = o.optString("description").takeIf { it != "null" } ?: "",
                    stars = o.optInt("stargazers_count"),
                    language = o.optString("language").takeIf { it != "null" } ?: "—"
                )
            }
        } finally { conn.disconnect() }
    }
}

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Success(val query: String, val repos: List<Repo>) : SearchState
    data class Error(val message: String) : SearchState
}

// ---------- ViewModel: debounce ----------
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel : ViewModel() {
    val query = MutableStateFlow("")
    val state = MutableStateFlow<SearchState>(SearchState.Idle)
    val keyPresses = MutableStateFlow(0)   // сколько раз менялся текст
    val requests = MutableStateFlow(0)     // сколько реально ушло запросов

    init {
        viewModelScope.launch {
            query
                .debounce(600)                       // ждём паузу в наборе 600 мс
                .map { it.trim() }
                .distinctUntilChanged()              // не повторяем одинаковый запрос
                .onEach { if (it.length < 2) state.value = SearchState.Idle }
                .filter { it.length >= 2 }
                .mapLatest { q ->                    // новый ввод отменяет старый запрос
                    state.value = SearchState.Loading
                    requests.value++
                    try { SearchState.Success(q, GitHubApi.search(q)) }
                    catch (e: Exception) { SearchState.Error(e.message ?: "Нет соединения") }
                }
                .collect { state.value = it }
        }
    }

    fun onQueryChange(text: String) {
        query.value = text
        keyPresses.value++
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { SearchScreen() } } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(vm: SearchViewModel = viewModel()) {
    val query by vm.query.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val presses by vm.keyPresses.collectAsStateWithLifecycle()
    val requests by vm.requests.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("Поиск репозиториев GitHub") }) }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = vm::onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                label = { Text("Название репозитория") }
            )
            Text(
                "Изменений текста: $presses  •  Запросов к API: $requests  (debounce 600 мс)",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 6.dp)
            )
            when (val s = state) {
                SearchState.Idle -> Hint("Введите минимум 2 символа — поиск начнётся после паузы в наборе")
                SearchState.Loading -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
                is SearchState.Error -> Hint("Ошибка: ${s.message}", MaterialTheme.colorScheme.error)
                is SearchState.Success ->
                    if (s.repos.isEmpty()) Hint("По запросу «${s.query}» ничего не найдено")
                    else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { Text("Найдено по запросу «${s.query}»:", fontWeight = FontWeight.Bold) }
                        items(s.repos, key = { it.fullName }) { RepoCard(it) }
                    }
            }
        }
    }
}

@Composable
fun Hint(text: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, color = color, modifier = Modifier.padding(top = 24.dp))

@Composable
fun RepoCard(r: Repo) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(r.fullName, fontWeight = FontWeight.Bold)
            if (r.description.isNotBlank())
                Text(r.description, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.Default.Star, null, Modifier.size(16.dp))
                Text(" ${r.stars}   •   ${r.language}", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

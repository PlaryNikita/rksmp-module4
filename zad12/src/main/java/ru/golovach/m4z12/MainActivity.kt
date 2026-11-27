package ru.golovach.m4z12

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlin.random.Random

val FACTS = listOf(
    "Сердце синего кита весит около 180 кг, а его стук слышно за несколько километров.",
    "Осьминог имеет три сердца и голубую кровь.",
    "Коровы заводят «лучших друзей» и нервничают, если их разлучают.",
    "Морские выдры держатся за лапы во сне, чтобы их не унесло течением.",
    "Улитка может спать до трёх лет подряд.",
    "Фламинго розовые из-за пигментов в рачках и водорослях, которыми питаются.",
    "Слоны — единственные млекопитающие, которые не умеют прыгать.",
    "У жирафа и человека одинаковое число шейных позвонков — семь.",
    "Пингвины-самцы дарят самкам гладкие камешки, ухаживая за ними.",
    "Колибри — единственная птица, которая умеет летать задом наперёд.",
    "Отпечатки носа у собак уникальны, как отпечатки пальцев у людей.",
    "Кошки проводят во сне около 70 % своей жизни.",
    "Ленивцы могут задерживать дыхание до 40 минут — дольше, чем дельфины.",
    "Муравьи никогда не спят в привычном смысле — они дремлют короткими периодами.",
    "Совы не могут вращать глазами, поэтому поворачивают голову почти на 270°.",
    "Утконос — млекопитающее, которое откладывает яйца и светится в ультрафиолете."
)

class FactsViewModel : ViewModel() {
    // cold Flow: код внутри flow {} выполняется заново при КАЖДОМ collect
    fun getRandomFact(): Flow<String> = flow {
        delay(Random.nextLong(1500, 3000))      // имитация загрузки
        emit(FACTS.random())
    }

    // состояние хранится во ViewModel и переживает поворот экрана
    private val _fact = MutableStateFlow<String?>(null)
    val fact = _fact.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()
    private val _count = MutableStateFlow(0)
    val count = _count.asStateFlow()
    private var job: Job? = null

    fun onNewFactClick() {
        job?.cancel()
        job = viewModelScope.launch {
            _loading.value = true
            getRandomFact().collect {                // новый collect -> новая генерация
                _fact.value = it
                _count.value++
            }
            _loading.value = false
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { FactsScreen() } } }
    }
}

@Composable
fun FactsScreen(vm: FactsViewModel = viewModel()) {
    val fact by vm.fact.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val count by vm.count.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("🐾 Факты о животных", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = 200.dp), contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator()
            else {
                // анимация появления новой карточки
                AnimatedContent(
                    targetState = fact,
                    transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith fadeOut() },
                    label = "fact"
                ) { f ->
                    if (f == null) Text("Нажмите кнопку, чтобы узнать новый факт", textAlign = TextAlign.Center)
                    else Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        elevation = CardDefaults.cardElevation(6.dp)
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            Text("Факт №$count", style = MaterialTheme.typography.labelLarge)
                            Text(f, fontSize = 20.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = vm::onNewFactClick, enabled = !loading) { Text("Новый факт!", fontSize = 18.sp) }
    }
}

package ru.golovach.m4z13

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class RateViewModel : ViewModel() {
    // StateFlow всегда хранит последнее значение — поворот экрана его не сбрасывает
    private val _rate = MutableStateFlow(90.5)
    val rate: StateFlow<Double> = _rate.asStateFlow()
    private val _previous = MutableStateFlow(90.5)
    val previous: StateFlow<Double> = _previous.asStateFlow()
    private val _updated = MutableStateFlow(now())
    val updated: StateFlow<String> = _updated.asStateFlow()

    init {
        // автообновление каждые 5 секунд
        viewModelScope.launch {
            while (isActive) {
                delay(5000)
                newRate()
            }
        }
    }

    fun refreshNow() = newRate()   // принудительное обновление по кнопке

    private fun newRate() {
        _previous.value = _rate.value
        _rate.value = 90.5 + Random.nextDouble(-2.0, 2.0)     // 90.5 ± 2.0
        _updated.value = now()
    }

    private fun now() = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { RateScreen() } } }
    }
}

@Composable
fun RateScreen(vm: RateViewModel = viewModel()) {
    val rate by vm.rate.collectAsStateWithLifecycle()
    val prev by vm.previous.collectAsStateWithLifecycle()
    val updated by vm.updated.collectAsStateWithLifecycle()
    val diff = rate - prev
    val up = diff >= 0
    val color = if (diff == 0.0) Color.Gray else if (up) Color(0xFF2E7D32) else Color(0xFFC62828)

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Курс доллара", style = MaterialTheme.typography.headlineSmall)
        Text("USD → RUB", color = MaterialTheme.colorScheme.outline)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 24.dp)) {
            Text("%.2f ₽".format(rate), fontSize = 56.sp, fontWeight = FontWeight.Bold)
            if (diff != 0.0) Icon(
                if (up) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (up) "вверх" else "вниз",
                tint = color, modifier = Modifier.size(64.dp)
            )
        }
        Text("%+.2f ₽ к предыдущему значению".format(diff), color = color, fontSize = 18.sp)
        Text("Обновлено в $updated (авто каждые 5 с)", modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall)
        Button(onClick = vm::refreshNow, modifier = Modifier.padding(top = 32.dp)) { Text("Обновить сейчас") }
    }
}

package ru.golovach.m4z14

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

// Азимут храним во ViewModel — поворот экрана его не сбрасывает
class CompassViewModel : ViewModel() {
    val azimuth = MutableStateFlow(0f)
    val sensorMissing = MutableStateFlow(false)
}

// Слушатель сенсоров: rotation vector, а если его нет — акселерометр + магнитометр
class CompassSensor(ctx: Context, private val onAzimuth: (Float) -> Unit) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotation = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnet = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private val r = FloatArray(9)
    private val orientation = FloatArray(3)

    val available get() = rotation != null || (accel != null && magnet != null)

    fun start() {
        if (rotation != null) sm.registerListener(this, rotation, SensorManager.SENSOR_DELAY_UI)
        else {
            sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
            sm.registerListener(this, magnet, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() = sm.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> SensorManager.getRotationMatrixFromVector(r, e.values)
            Sensor.TYPE_ACCELEROMETER -> { lowPass(e.values, gravity); if (!SensorManager.getRotationMatrix(r, null, gravity, geomagnetic)) return }
            Sensor.TYPE_MAGNETIC_FIELD -> { lowPass(e.values, geomagnetic); if (!SensorManager.getRotationMatrix(r, null, gravity, geomagnetic)) return }
        }
        SensorManager.getOrientation(r, orientation)
        val deg = (Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f
        onAzimuth(deg)
    }

    private fun lowPass(input: FloatArray, out: FloatArray) {     // сглаживание шума
        for (i in 0..2) out[i] = out[i] + 0.15f * (input[i] - out[i])
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF101418)) { CompassScreen() }
            }
        }
    }
}

fun direction(a: Int) = listOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")[((a + 22.5) / 45).toInt() % 8]

@Composable
fun CompassScreen(vm: CompassViewModel = viewModel()) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val azimuth by vm.azimuth.collectAsState()
    val missing by vm.sensorMissing.collectAsState()

    // слушатель включается в onResume и выключается в onPause
    DisposableEffect(lifecycle) {
        val sensor = CompassSensor(ctx) { vm.azimuth.value = it }
        vm.sensorMissing.value = !sensor.available
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (sensor.available) sensor.start()
                Lifecycle.Event.ON_PAUSE -> sensor.stop()
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); sensor.stop() }
    }

    // плавный поворот стрелки по кратчайшему пути (без скачка 359° -> 0°)
    val anim = remember { Animatable(-azimuth) }
    LaunchedEffect(azimuth) {
        val target = -azimuth
        var delta = (target - anim.value) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        anim.animateTo(anim.value + delta, tween(250))
    }

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Компас", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(top = 24.dp))
        if (missing) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Устройство не поддерживает датчик ориентации", color = Color(0xFFFF5252),
                    fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            return@Column
        }
        Spacer(Modifier.weight(1f))
        Text("N", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF5252))
        Box(
            Modifier.fillMaxWidth(0.78f).aspectRatio(1f).clip(CircleShape).background(Color(0xFF1E262E)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val c = center; val rad = size.minDimension / 2
                drawCircle(Color(0xFF90A4AE), rad - 4f, c, style = Stroke(4f))
                // деления шкалы
                for (i in 0 until 72) rotate(i * 5f + anim.value, c) {
                    val len = if (i % 18 == 0) 40f else if (i % 2 == 0) 20f else 10f
                    drawLine(Color(0xFF78909C), Offset(c.x, c.y - rad + 8f), Offset(c.x, c.y - rad + 8f + len), 3f)
                }
                // стрелка (~80 % диаметра): красная половина — на север, серая — на юг
                rotate(anim.value, c) {
                    val half = rad * 0.8f; val w = rad * 0.12f
                    drawPath(Path().apply { moveTo(c.x, c.y - half); lineTo(c.x - w, c.y); lineTo(c.x + w, c.y); close() }, Color(0xFFE53935))
                    drawPath(Path().apply { moveTo(c.x, c.y + half); lineTo(c.x - w, c.y); lineTo(c.x + w, c.y); close() }, Color(0xFFB0BEC5))
                }
                drawCircle(Color.White, rad * 0.05f, c)
            }
        }
        val a = azimuth.roundToInt() % 360
        Text("Азимут: $a°", fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(top = 24.dp))
        Text(direction(a), fontSize = 22.sp, color = Color(0xFF90A4AE))
        Spacer(Modifier.weight(1f))
    }
}

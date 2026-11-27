package ru.golovach.m4z10

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface UiState {
    data object Idle : UiState
    data object Loading : UiState
    data class Success(val address: String, val lat: Double, val lng: Double) : UiState
    data class Error(val message: String) : UiState
}

class LocationError(msg: String) : Exception(msg)

// Текущие координаты через FusedLocationProviderClient
@SuppressLint("MissingPermission")
suspend fun currentLocation(ctx: Context): Location {
    val lm = ctx.getSystemService(LocationManager::class.java)
    if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER) && !lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
        throw LocationError("Геолокация выключена. Включите GPS в настройках телефона")
    val client = LocationServices.getFusedLocationProviderClient(ctx)
    val cts = CancellationTokenSource()
    val loc: Location? = suspendCancellableCoroutine { cont ->
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resumeWithException(it) }
        cont.invokeOnCancellation { cts.cancel() }
    }
    return loc ?: suspendCancellableCoroutine<Location?> { cont ->
        client.lastLocation.addOnSuccessListener { cont.resume(it) }.addOnFailureListener { cont.resumeWithException(it) }
    } ?: throw LocationError("Не удалось определить координаты (нет сигнала GPS)")
}

// Обратное геокодирование: координаты -> адрес
suspend fun reverseGeocode(ctx: Context, loc: Location): String {
    if (!Geocoder.isPresent()) throw LocationError("Геокодер недоступен на устройстве")
    val geocoder = Geocoder(ctx, Locale("ru"))
    val list: List<Address> = try {
        if (Build.VERSION.SDK_INT >= 33) suspendCancellableCoroutine { cont ->
            geocoder.getFromLocation(loc.latitude, loc.longitude, 1, object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) = cont.resume(addresses)
                override fun onError(errorMessage: String?) = cont.resumeWithException(LocationError(errorMessage ?: "ошибка"))
            })
        } else withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(loc.latitude, loc.longitude, 1) ?: emptyList()
        }
    } catch (e: Exception) {
        throw LocationError("Не удалось получить адрес — проверьте подключение к интернету")
    }
    val a = list.firstOrNull() ?: throw LocationError("Адрес для этих координат не найден")
    return (0..a.maxAddressLineIndex).joinToString(", ") { a.getAddressLine(it) }.ifBlank {
        listOfNotNull(a.thoroughfare, a.subThoroughfare, a.locality, a.countryName).joinToString(", ")
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { AddressScreen() } } }
    }
}

@Composable
fun AddressScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UiState>(UiState.Idle) }

    fun load() = scope.launch {
        state = UiState.Loading
        state = try {
            val loc = currentLocation(ctx)
            UiState.Success(reverseGeocode(ctx, loc), loc.latitude, loc.longitude)
        } catch (e: Exception) {
            UiState.Error(e.message ?: "Неизвестная ошибка")
        }
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) load()
        else state = UiState.Error("Вы отказали в доступе к геолокации. Разрешите его, чтобы определить адрес")
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.LocationOn, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        when (val s = state) {
            UiState.Idle -> Text("Нажмите кнопку, чтобы узнать свой адрес", textAlign = TextAlign.Center)
            UiState.Loading -> { CircularProgressIndicator(Modifier.padding(16.dp)); Text("Определяем местоположение…") }
            is UiState.Success -> {
                Text(s.address, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 32.sp)
                Text("lat: %.5f / lng: %.5f".format(s.lat, s.lng), modifier = Modifier.padding(top = 12.dp),
                    color = MaterialTheme.colorScheme.outline)
            }
            is UiState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, fontSize = 18.sp)
        }
        Button(
            enabled = state != UiState.Loading,
            onClick = {
                val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (granted) load()
                else permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            modifier = Modifier.padding(top = 32.dp)
        ) { Text("Получить мой адрес") }
    }
}

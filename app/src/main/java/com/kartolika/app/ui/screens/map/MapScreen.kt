package com.kartolika.app.ui.screens.map

import android.graphics.PointF
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.map.CameraPosition
import com.yandex.mapkit.mapview.MapView
import com.yandex.mapkit.map.Map
import com.yandex.runtime.image.ImageProvider
import com.kartolika.app.R
import com.yandex.mapkit.map.IconStyle
import com.yandex.mapkit.map.InputListener
import com.yandex.mapkit.map.MapObjectTapListener
import com.yandex.mapkit.map.PlacemarkMapObject
import java.lang.ref.WeakReference

/**
 * Экран карты. mapId приходит из навигации: MapScreen(mapId = ..., onBack = ...).
 * Тап по карте создаёт метку, тап по плейсмарку открывает диалог.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    mapId: String,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val viewModel: MapViewModel = viewModel(factory = MapViewModel.factory(mapId))
    val mapData by viewModel.mapData.collectAsStateWithLifecycle()
    val markers by viewModel.markers.collectAsStateWithLifecycle()
    val selectedMarker by viewModel.selectedMarker.collectAsStateWithLifecycle()
    val pendingPoint by viewModel.pendingPoint.collectAsStateWithLifecycle()

    val markerIcon = remember { ImageProvider.fromResource(context, R.drawable.ic_marker) }
    val iconStyle = remember { IconStyle().apply { anchor = PointF(0.5f, 1.0f) } }

    // Поля диалога создания метки
    var newCategory by remember { mutableStateOf("") }
    var newPayload by remember { mutableStateOf("") }
    LaunchedEffect(pendingPoint) {
        if (pendingPoint == null) {
            newCategory = ""
            newPayload = ""
        }
    }

    // Карту создаём один раз и переживаем рекомпозиции
    val mapView = remember {
        MapView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // Стартовая точка: Москва, зум 14
            mapWindow.map.move(
                CameraPosition(Point(55.751574, 37.573856), 14f, 0f, 0f)
            )
        }
    }

    val inputListener = remember(mapId) {
        object : InputListener {
            // Создание через долгое зажатие.
            override fun onMapTap(map: Map, point: Point) = Unit

            override fun onMapLongTap(map: Map, point: Point) {
                viewModel.onMapLongTap(point)
            }
        }
    }

    // Сообщаем MapView о жизненном цикле: onStart/onStop обязателен
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.mapWindow.map.addInputListener(WeakReference(inputListener))
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.mapWindow.map.removeInputListener(WeakReference(inputListener))
            mapView.onStop()
        }
    }

    // Пул плейсмарков: id метки -> объект MapKit. Синхронизируем с Flow из Room.
    val placemarks = remember { mutableMapOf<String, PlacemarkMapObject>() }

    val tapListeners = remember { mutableMapOf<String, MapObjectTapListener>() }

    LaunchedEffect(markers) {
        val collection = mapView.mapWindow.map.mapObjects

        // Удаляем плейсмарки меток, которых больше нет
        val activeIds = markers.map { it.id }.toSet()
        placemarks.entries
            .filter { it.key !in activeIds }
            .toList()
            .forEach { [id, pm] ->
                collection.remove(pm)
                placemarks.remove(id)
                tapListeners.remove(id)
            }

        // Добавляем новые и обновляем позицию существующих
        markers.forEach { marker ->
            val existing = placemarks[marker.id]
            if (existing == null) {
                val listener = MapObjectTapListener { _, _ ->
                    viewModel.onMarkerTap(marker.id)
                    true
                }
                val pm = collection.addPlacemark(Point(marker.lat, marker.lng))
                pm.setIcon(markerIcon, iconStyle)
                pm.addTapListener(WeakReference(listener))
                placemarks[marker.id] = pm
                tapListeners[marker.id] = listener
            } else {
                existing.geometry = Point(marker.lat, marker.lng)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { mapView },
        )
    }

    // Диалог создания метки (после долгого зажатия)
    pendingPoint?.let { point ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissNewMarker() },
            title = { Text("Новая метка") },
            text = {
                Column {
                    Text(
                        "Широта: %.5f, долгота: %.5f".format(point.latitude, point.longitude),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newCategory,
                        onValueChange = { newCategory = it },
                        label = { Text("Категория (необязательно)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPayload,
                        onValueChange = { newPayload = it },
                        label = { Text("Заметка (необязательно)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveNewMarker(newCategory, newPayload)
                    }
                ) { Text("Создать") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissNewMarker() }) { Text("Отмена") }
            },
        )
    }

    // Диалог выбранной метки
    selectedMarker?.let { marker ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissMarker() },
            title = { Text(marker.category ?: "Метка") },
            text = {
                Column {
                    Text("Широта: %.5f".format(marker.lat))
                    Text("Долгота: %.5f".format(marker.lng))
                    marker.payload?.let {
                        Text(
                            it,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteSelectedMarker() }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissMarker() }) { Text("Закрыть") }
            },
        )
    }

    // Первый запуск: подтянуть свежие метки с сервера (если сеть доступна)
    LaunchedEffect(Unit) {
        viewModel.syncNow()
    }

    /*
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { mapView }
    )
     */
}
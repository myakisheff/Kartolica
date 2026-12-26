package com.kartolika.app.ui.screens.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PointF
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.map.CameraPosition
import com.yandex.mapkit.mapview.MapView
import com.yandex.mapkit.map.Map
import com.yandex.runtime.image.ImageProvider
import com.kartolika.app.R
import com.kartolika.app.ui.theme.LocalKartolikaColors
import com.kartolika.app.data.local.ImageStorage
import com.kartolika.app.data.local.MapThumbnailStorage
import com.kartolika.app.domain.model.MarkerPhoto
import com.yandex.mapkit.map.IconStyle
import com.yandex.mapkit.map.InputListener
import com.yandex.mapkit.map.MapObjectTapListener
import com.yandex.mapkit.map.PlacemarkMapObject
import com.yandex.mapkit.map.RotationType
import kotlinx.coroutines.delay
import java.io.File
import java.lang.ref.WeakReference
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.log2
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.graphics.createBitmap
import com.kartolika.app.data.local.PerfSettings
import com.yandex.mapkit.map.CameraListener
import com.yandex.mapkit.map.CameraUpdateReason
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds


/** Подпись даты создания метки: сегодня, вчера или дата. */
private fun createdLabel(createdAtMillis: Long): String {
    val created = Instant.ofEpochMilli(createdAtMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
    val today = LocalDate.now()
    return when (created) {
        today -> "Создано сегодня"
        today.minusDays(1) -> "Создано вчера"
        else -> "Создано " + created.format(DateTimeFormatter.ofPattern("d MMMM"))
    }
}

/**
 * Иконка позиции пользователя: teal-точка с белой обводкой и полупрозрачным ореолом.
 */
/**
 * Луч направления взгляда: teal-сектор вверх (север), вращается вокруг точки пользователя.
 */
private fun userHeadingBeamBitmap(density: Float): Bitmap {
    val size = (48 * density).toInt().coerceAtLeast(48)
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val c = size / 2f
    val r = 24 * density
    val rect = RectF(c - r, c - r, c + r, c + r)
    val path = Path()
    path.moveTo(c, c)
    path.arcTo(rect, -115f, 50f)
    path.close()
    canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x472E7D6B.toInt() })
    return bitmap
}

private fun userLocationBitmap(density: Float): Bitmap {
    val size = (52 * density).toInt().coerceAtLeast(52)
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val c = size / 2f
    // Ореол: teal 15%
    canvas.drawCircle(c, c, 24 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x262E7D6B
    })
    // Белая обводка точки
    canvas.drawCircle(c, c, 11 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
    })
    // Точка: teal
    canvas.drawCircle(c, c, 8 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2E7D6B.toInt()
    })
    return bitmap
}

/**
 * Экран карты. mapId приходит из навигации: MapScreen(mapId = ..., onBack = ...).
 * Тап по карте создаёт метку, тап по плейсмарку открывает диалог.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    mapId: String,
    onTitleChange: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val viewModel: MapViewModel = viewModel(factory = MapViewModel.factory(mapId))
    val mapData by viewModel.mapData.collectAsStateWithLifecycle()
    val markers by viewModel.markers.collectAsStateWithLifecycle()
    val selectedMarker by viewModel.selectedMarker.collectAsStateWithLifecycle()
    val pendingPoint by viewModel.pendingPoint.collectAsStateWithLifecycle()

    // Сообщаем шапке (AppNavigation) название текущей карты
    LaunchedEffect(mapData) {
        onTitleChange(mapData?.title.orEmpty())
    }

    val markerIcon = remember {
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_marker)
        if (drawable == null) {
            ImageProvider.fromResource(context, R.drawable.ic_marker)
        } else {
            val density = context.resources.displayMetrics.density
            // intrinsicWidth у вектора в dp — масштабируем в пиксели
            val w = ((drawable.intrinsicWidth.takeIf { it > 0 } ?: 24) * density)
                .toInt().coerceAtLeast(24)
            val h = ((drawable.intrinsicHeight.takeIf { it > 0 } ?: 24) * density)
                .toInt().coerceAtLeast(24)
            val bitmap = createBitmap(w, h)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            ImageProvider.fromBitmap(bitmap)
        }
    }
    val iconStyle = remember { IconStyle().apply { anchor = PointF(0.5f, 1.0f) } }

    val clusterIconStyle = remember { IconStyle().apply { anchor = PointF(0.5f, 0.5f) } }
    val density = context.resources.displayMetrics.density

    val clusteringEnabled by PerfSettings.clusteringEnabled.collectAsStateWithLifecycle()
    val perfPanelEnabled by PerfSettings.perfPanelEnabled.collectAsStateWithLifecycle()
    // Пул иконок кластеров: ImageProvider кэшируется по значению счётчика
    val clusterIcons = remember { mutableMapOf<Int, ImageProvider>() }

    // Поля диалога создания метки
    var newCategory by remember { mutableStateOf("") }
    var newPayload by remember { mutableStateOf("") }
    var pickedPhotoUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var viewingPhotoIndex by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(pendingPoint) {
        if (pendingPoint == null) {
            newCategory = ""
            newPayload = ""
            pickedPhotoUris = emptyList()
        }
    }

    // Системный Photo Picker: до 5 фото на метку
    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(ImageStorage.MAX_PHOTOS_PER_MARKER)
    ) { uris ->
        if (uris != null) {
            pickedPhotoUris = (pickedPhotoUris + uris).take(ImageStorage.MAX_PHOTOS_PER_MARKER)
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

    // ==== Моё местоположение ====
    val locationManager = remember {
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var showUserLocation by rememberSaveable { mutableStateOf(false) }
    val userIconStyle = remember {
        IconStyle().apply {
            anchor = PointF(0.5f, 0.5f)
            rotationType = RotationType.ROTATE
        }
    }
    val userLocationIcon = remember { ImageProvider.fromBitmap(userLocationBitmap(density)) }
    val userPlacemark = remember { mutableStateOf<PlacemarkMapObject?>(null) }
    val beamIconStyle = remember {
        IconStyle().apply {
            anchor = PointF(0.5f, 0.5f)
            rotationType = RotationType.ROTATE
        }
    }
    val beamIcon = remember { ImageProvider.fromBitmap(userHeadingBeamBitmap(density)) }
    val beamPlacemark = remember { mutableStateOf<PlacemarkMapObject?>(null) }
    // Компас есть не на всех устройствах: если датчика нет, луч не показываем
    val hasCompassSensor = remember {
        (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
            .getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null
    }

    val requestLocationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocationPermission = granted
        if (granted) showUserLocation = true
    }

    // Подписка на обновления позиции и метки на карте (жизненный цикл привязан к экрану)
    DisposableEffect(showUserLocation, hasLocationPermission) {
        val map = mapView.mapWindow.map

        fun ensurePlacemarks(pt: Point) {
            if (userPlacemark.value == null) {
                userPlacemark.value = map.mapObjects.addPlacemark(pt).apply {
                    setIcon(userLocationIcon, userIconStyle)
                    zIndex = 100f
                }
            }
            if (hasCompassSensor && beamPlacemark.value == null) {
                beamPlacemark.value = map.mapObjects.addPlacemark(pt).apply {
                    setIcon(beamIcon, beamIconStyle)
                    zIndex = 99f
                }
            }
        }

        val listener = object : LocationListener {
            var cameraCentered = false
            override fun onLocationChanged(location: Location) {
                val pt = Point(location.latitude, location.longitude)
                val pm = userPlacemark.value
                if (pm == null) {
                    ensurePlacemarks(pt)
                } else {
                    pm.geometry = pt
                    beamPlacemark.value?.geometry = pt
                }
                if (!cameraCentered) {
                    cameraCentered = true
                    map.move(CameraPosition(pt, 15f, 0f, 0f))
                }
            }
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        var lastHeading = -1f
        val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (rotationSensor == null) return
                val r = FloatArray(9)
                val out = FloatArray(9)
                val orientation = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(r, event.values)
                // Экран в портретной ориентации: X экрана -> X устройства, Z -> Z
                val ok = SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, out)
                if (!ok) return
                SensorManager.getOrientation(out, orientation)
                var heading = Math.toDegrees(orientation[0].toDouble()).toFloat() % 360f
                if (heading < 0) heading += 360f
                // Поправка на магнитное склонение: истинный север
                userPlacemark.value?.geometry?.let { pt ->
                    val field = GeomagneticField(pt.latitude.toFloat(), pt.longitude.toFloat(), 0f, System.currentTimeMillis())
                    heading = (heading + field.declination + 360f) % 360f
                }
                // Обновляем только при заметном повороте, чтобы не дёргать карту
                if (lastHeading < 0f || kotlin.math.abs(heading - lastHeading) > 2f) {
                    lastHeading = heading
                    beamPlacemark.value?.setDirection(heading)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (showUserLocation && hasLocationPermission) {
            // Мгновенный центр по последней известной позиции
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            )
            var lastLoc: Location? = null
            for (p in providers) {
                val enabled = runCatching { locationManager.isProviderEnabled(p) }.getOrDefault(false)
                if (!enabled) continue
                val loc = runCatching { locationManager.getLastKnownLocation(p) }.getOrNull()
                if (loc != null && (lastLoc == null || loc.accuracy < lastLoc!!.accuracy)) lastLoc = loc
            }
            if (lastLoc != null) {
                val pt = Point(lastLoc!!.latitude, lastLoc!!.longitude)
                ensurePlacemarks(pt)
                map.move(CameraPosition(pt, 15f, 0f, 0f))
            }
            for (p in providers) {
                val enabled = runCatching { locationManager.isProviderEnabled(p) }.getOrDefault(false)
                if (!enabled) continue
                runCatching { locationManager.requestLocationUpdates(p, 1000L, 1f, listener) }
            }
            if (rotationSensor != null) {
                runCatching {
                    sensorManager.registerListener(sensorListener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
                }
            }
        }

        onDispose {
            locationManager.removeUpdates(listener)
            sensorManager.unregisterListener(sensorListener)
            beamPlacemark.value?.let { map.mapObjects.remove(it) }
            beamPlacemark.value = null
            userPlacemark.value?.let { map.mapObjects.remove(it) }
            userPlacemark.value = null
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

    // Карта приаттачена к окну и готова к рендеру плейсмарков
    var mapReady by remember { mutableStateOf(false) }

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
        mapView.post { mapReady = true }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.mapWindow.map.removeInputListener(WeakReference(inputListener))
            mapView.onStop()
        }
    }

    // Пул плейсмарков: id метки -> объект MapKit. Синхронизируем с Flow из Room.
    val placemarks = remember { mutableMapOf<String, PlacemarkMapObject>() }

    val tapListeners = remember { mutableMapOf<String, MapObjectTapListener>() }

    // Камера уже выставлена под метки в этой сессии экрана
    var cameraCentered by remember { mutableStateOf(false) }

    LaunchedEffect(mapReady, markers, clusteringEnabled) {
        if (!mapReady) return@LaunchedEffect
        Log.d("MapScreen", "метки из Room: ${markers.size} (mapId=$mapId, mapReady=true)")
        val collection = mapView.mapWindow.map.mapObjects

        // При открытии карты центрируем камеру на метках. Без этого после возврата
        // камера стоит на дефолтной точке Москвы, и метки вне кадра «пропадают».
        if (!cameraCentered && markers.isNotEmpty()) {
            cameraCentered = true
            val lats = markers.map { it.lat }
            val lngs = markers.map { it.lng }
            val centerLat = (lats.min() + lats.max()) / 2.0
            val centerLng = (lngs.min() + lngs.max()) / 2.0
            // Подгоняем зум, чтобы все метки попали в кадр (с запасом по краям)
            val span = maxOf(
                (lats.max() - lats.min()).coerceAtLeast(0.002),
                (lngs.max() - lngs.min()).coerceAtLeast(0.002),
            ) * 1.4
            val zoom = log2(360.0 / span).toFloat().coerceIn(4f, 18f)
            mapView.mapWindow.map.move(
                CameraPosition(Point(centerLat, centerLng), zoom, 0f, 0f)
            )
        }

        fun syncPlacemarks(zoom: Float) {
            // Сеточная кластеризация: при выключенном переключателе каждая метка —
            // отдельный плейсмарк (как «до»)
            val clusters = if (clusteringEnabled) {
                ClusterEngine.cluster(markers, zoom.toDouble())
            } else {
                markers.map { Cluster("m:${it.id}", it.lat, it.lng, 1, false, listOf(it.id)) }
            }
            val desired = HashMap<String, Cluster>(clusters.size * 2)
            clusters.forEach { desired[it.id] = it }

            // Удаляем объекты, которых больше нет (метка удалена, кластер распался)
            placemarks.keys.toList().forEach { id ->
                if (id in desired) return@forEach
                collection.remove(placemarks.remove(id) ?: return@forEach)
                tapListeners.remove(id)
            }

            // Добавляем новые и обновляем существующие
            for ((id, cl) in desired) {
                val existing = placemarks[id]
                if (existing == null) {
                    val listener: MapObjectTapListener
                    if (cl.isCluster) {
                        // Тап по кластеру — зум внутрь до центра масс группы
                        listener = MapObjectTapListener { _, _ ->
                            val cp = mapView.mapWindow.map.cameraPosition
                            mapView.mapWindow.map.move(
                                CameraPosition(
                                    Point(cl.lat, cl.lng),
                                    (cp.zoom + 2f).coerceIn(4f, 18f),
                                    cp.azimuth,
                                    cp.tilt,
                                )
                            )
                            true
                        }
                    } else {
                        listener = MapObjectTapListener { _, _ ->
                            viewModel.onMarkerTap(cl.memberIds[0])
                            true
                        }
                    }
                    val pm = collection.addPlacemark(Point(cl.lat, cl.lng))
                    if (cl.isCluster) {
                        val icon = clusterIcons.getOrPut(cl.size) {
                            ImageProvider.fromBitmap(ClusterIconFactory.bitmap(cl.size, density))
                        }
                        pm.setIcon(icon, clusterIconStyle)
                    } else {
                        pm.setIcon(markerIcon, iconStyle)
                    }
                    pm.addTapListener(WeakReference(listener))
                    placemarks[id] = pm
                    tapListeners[id] = listener
                } else {
                    existing.geometry = Point(cl.lat, cl.lng)
                    if (cl.isCluster) {
                        // Счётчик кластера мог измениться — обновляем иконку
                        val icon = clusterIcons.getOrPut(cl.size) {
                            ImageProvider.fromBitmap(ClusterIconFactory.bitmap(cl.size, density))
                        }
                        existing.setIcon(icon, clusterIconStyle)
                    }
                }
            }
            Log.d(
                "MapScreen",
                "плейсмарки: меток=${markers.size}, объектов=${placemarks.size} " +
                        "(зум=$zoom, кластеризация=$clusteringEnabled)",
            )
        }

        // Поллинг зума: на смене целого значения пересчитываем кластеры
        var lastBucket = Int.MIN_VALUE
        while (isActive) {
            val zoom = mapView.mapWindow.map.cameraPosition.zoom
            val bucket = Math.round(zoom)
            if (bucket != lastBucket) {
                lastBucket = bucket
                syncPlacemarks(zoom)
            }
            delay(150)
        }
    }

    fun runRenderBenchmark(n: Int): String {
        val map = mapView.mapWindow.map
        val collection = map.mapObjects
        val zoom = map.cameraPosition.zoom
        val center = map.cameraPosition.target
        val rnd = kotlin.random.Random(42)
        val points = List(n) {
            Point(
                center.latitude + (rnd.nextDouble() - 0.5) * 0.02,
                center.longitude + (rnd.nextDouble() - 0.5) * 0.04,
            )
        }

        // A) Без кластеризации: N отдельных плейсмарков
        val t0 = SystemClock.elapsedRealtime()
        val pms = points.map { p ->
            collection.addPlacemark(p).also { it.setIcon(markerIcon, iconStyle) }
        }
        val directMs = SystemClock.elapsedRealtime() - t0
        pms.forEach { collection.remove(it) }

        // B) С кластеризацией: расчёт сетки + рендер кластеров
        val t1 = SystemClock.elapsedRealtime()
        val clusters = ClusterEngine.clusterPoints(points, zoom.toDouble())
        val clusterCalcMs = SystemClock.elapsedRealtime() - t1
        val t2 = SystemClock.elapsedRealtime()
        val clusterPms = clusters.map { c ->
            collection.addPlacemark(Point(c.lat, c.lng)).also { pm ->
                val icon = clusterIcons.getOrPut(c.size) {
                    ImageProvider.fromBitmap(ClusterIconFactory.bitmap(c.size, density))
                }
                pm.setIcon(icon, clusterIconStyle)
            }
        }
        val clusterRenderMs = SystemClock.elapsedRealtime() - t2
        clusterPms.forEach { collection.remove(it) }

        val result = "N=$n (зум=%.1f): прямые=%d мс | кластеров=%d, расчёт=%d мс, рендер=%d мс"
            .format(zoom, directMs, clusters.size, clusterCalcMs, clusterRenderMs)
        Log.i("KartolikaPerf", result)
        return result
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { mapView },
        )

        // Кнопка «Моё местоположение»: запрос разрешения и показ позиции на карте
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                    .clickable {
                        if (!hasLocationPermission) {
                            requestLocationPermission.launch(android.Manifest.permission.ACCESS_FINE_LOCATION)
                        } else {
                            showUserLocation = !showUserLocation
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.MyLocation,
                    contentDescription = if (showUserLocation) "Скрыть моё местоположение" else "Моё местоположение",
                    tint = if (showUserLocation) LocalKartolikaColors.current.accentTeal
                    else LocalKartolikaColors.current.iconGray,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        if (perfPanelEnabled) {
            val scope = rememberCoroutineScope()
            var fps by remember { mutableStateOf(0) }
            var benchResult by remember { mutableStateOf("Кнопка N — замер рендера N тестовых меток") }

            DisposableEffect(Unit) {
                val choreographer = Choreographer.getInstance()
                var frames = 0
                var last = SystemClock.elapsedRealtime()
                val cb = object : Choreographer.FrameCallback {
                    override fun doFrame(frameTimeNanos: Long) {
                        frames++
                        val now = SystemClock.elapsedRealtime()
                        if (now - last >= 1000) {
                            fps = frames
                            frames = 0
                            last = now
                        }
                        choreographer.postFrameCallback(this)
                    }
                }
                choreographer.postFrameCallback(cb)
                onDispose { choreographer.removeFrameCallback(cb) }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                    .padding(12.dp),
            ) {
                Text("FPS: $fps", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(100, 1000, 5000).forEach { n ->
                        OutlinedButton(onClick = { scope.launch { benchResult = runRenderBenchmark(n) } }) {
                            Text("$n")
                        }
                    }
                    OutlinedButton(onClick = { viewModel.insertMock() }) {
                        Text("Mock")
                    }
                    OutlinedButton(onClick = { viewModel.clearMock() }) {
                        Text("Убрать")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(benchResult, style = MaterialTheme.typography.labelSmall)
            }
        }
    }

    // Шит создания метки (после долгого зажатия) — по макету
    if (pendingPoint != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.dismissNewMarker() },
            sheetState = sheetState,
            containerColor = LocalKartolikaColors.current.sheetSurface,
            contentColor = LocalKartolikaColors.current.inkDark,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            ) {
                // Заголовок и «Отмена»
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Новая метка",
                        color = LocalKartolikaColors.current.inkDark,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { viewModel.dismissNewMarker() }) {
                        Text(
                            "Отмена",
                            color = LocalKartolikaColors.current.accentTeal,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = newCategory,
                    onValueChange = { newCategory = it },
                    placeholder = { Text("Название", color = LocalKartolikaColors.current.inkGray) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LocalKartolikaColors.current.accentTeal,
                        unfocusedBorderColor = LocalKartolikaColors.current.fieldBorder,
                        focusedContainerColor = LocalKartolikaColors.current.sheetSurface,
                        unfocusedContainerColor = LocalKartolikaColors.current.sheetSurface,
                        focusedTextColor = LocalKartolikaColors.current.inkDark,
                        unfocusedTextColor = LocalKartolikaColors.current.inkDark,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = newPayload,
                    onValueChange = { newPayload = it },
                    placeholder = { Text("Заметка", color = LocalKartolikaColors.current.inkGray) },
                    minLines = 4,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LocalKartolikaColors.current.accentTeal,
                        unfocusedBorderColor = LocalKartolikaColors.current.fieldBorder,
                        focusedContainerColor = LocalKartolikaColors.current.sheetSurface,
                        unfocusedContainerColor = LocalKartolikaColors.current.sheetSurface,
                        focusedTextColor = LocalKartolikaColors.current.inkDark,
                        unfocusedTextColor = LocalKartolikaColors.current.inkDark,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(16.dp))
                // Фотографии: заголовок + счётчик «N из 5»
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Фотографии",
                        color = LocalKartolikaColors.current.inkDark,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${pickedPhotoUris.size} из ${ImageStorage.MAX_PHOTOS_PER_MARKER}",
                        color = LocalKartolikaColors.current.inkGray,
                        fontSize = 13.sp,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(pickedPhotoUris) { index, uri ->
                        Box {
                            AsyncImage(
                                model = uri,
                                contentDescription = "Фото ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                            // Убрать выбранное фото из метки
                            Text(
                                "\u2715",
                                color = Color.White,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(RemoveBadge)
                                    .clickable {
                                        pickedPhotoUris = pickedPhotoUris.filterIndexed { i, _ -> i != index }
                                    },
                            )
                        }
                    }
                    // Плитка добавления: пунктирная рамка и «+»
                    if (pickedPhotoUris.size < ImageStorage.MAX_PHOTOS_PER_MARKER) {
                        item {
                            val dashColor = LocalKartolikaColors.current.accentTeal
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LocalKartolikaColors.current.sheetSurface)
                                    .drawBehind {
                                        drawRoundRect(
                                            color = dashColor,
                                            cornerRadius = CornerRadius(14.dp.toPx()),
                                            style = Stroke(
                                                width = 1.5.dp.toPx(),
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                                            ),
                                        )
                                    }
                                    .clickable {
                                        pickPhotos.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("+", color = LocalKartolikaColors.current.accentTeal, fontSize = 26.sp)
                            }
                        }
                    }
                    // Пустые слоты до лимита
                    val remaining = ImageStorage.MAX_PHOTOS_PER_MARKER - pickedPhotoUris.size -
                        if (pickedPhotoUris.size < ImageStorage.MAX_PHOTOS_PER_MARKER) 1 else 0
                    if (remaining > 0) {
                        items(remaining) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LocalKartolikaColors.current.placeholderBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = LocalKartolikaColors.current.placeholderIcon,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        viewModel.saveNewMarker(newCategory, newPayload, pickedPhotoUris.map { it.toString() })
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Сохранить", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // Шит карточки метки — по макету
    selectedMarker?.let { marker ->
        val displayPhotos = marker.photos.filter { !it.path.isNullOrEmpty() }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.dismissMarker() },
            sheetState = sheetState,
            containerColor = LocalKartolikaColors.current.sheetSurface,
            contentColor = LocalKartolikaColors.current.inkDark,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            ) {
                // Карусель фото с точками и крестиком закрытия
                if (displayPhotos.isNotEmpty()) {
                    val pagerState = rememberPagerState { displayPhotos.size }
                    Box {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp)),
                        ) { page ->
                            AsyncImage(
                                model = displayPhotos[page].path?.let { File(it) },
                                contentDescription = "Фото ${page + 1} из ${displayPhotos.size}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clickable { viewingPhotoIndex = page },
                            )
                        }
                        // Закрыть карточку
                        Text(
                            "\u2715",
                            color = Color.White,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(RemoveBadge)
                                .clickable { viewModel.dismissMarker() },
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(displayPhotos.size) { i ->
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (i == pagerState.currentPage) AccentCoral else LocalKartolikaColors.current.dotInactive
                                    ),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Название и заметка
                Text(
                    text = marker.category ?: "Без названия",
                    color = LocalKartolikaColors.current.inkDark,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                marker.payload?.takeIf { it.isNotBlank() }?.let { note ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = note,
                        color = LocalKartolikaColors.current.inkDark,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                // Дата создания
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = LocalKartolikaColors.current.inkGray,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = createdLabel(marker.createdAt),
                        color = LocalKartolikaColors.current.inkGray,
                        fontSize = 13.sp,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = LocalKartolikaColors.current.divider, thickness = 1.dp)
                Spacer(modifier = Modifier.height(6.dp))

                // Удаление
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.deleteSelectedMarker() }
                        .padding(vertical = 10.dp),
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = LocalKartolikaColors.current.deleteRed,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Удалить",
                        color = LocalKartolikaColors.current.deleteRed,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    // Полноэкранный просмотр фото (по тапу на миниатюру в диалоге метки)
    viewingPhotoIndex?.let { startIndex ->
        selectedMarker?.let { marker ->
            val displayPhotos = marker.photos.filter { !it.path.isNullOrEmpty() }
            PhotoViewerDialog(
                photos = displayPhotos,
                initialIndex = startIndex,
                onDismiss = { viewingPhotoIndex = null },
            )
        }
    }

    // Первый запуск: подтянуть свежие метки с сервера (если сеть доступна)
    LaunchedEffect(Unit) {
        viewModel.syncNow()
    }

    // Миниатюра карты: после рендера (и при изменении меток) снимаем реальную
    // отрисовку MapKit через PixelCopy и сохраняем квадратный JPEG локально.
    // Задержка даёт тайлам загрузиться; при каждом изменении markers эффект
    // перезапускается и отменяет предыдущую попытку — естественный дебаунс.
    LaunchedEffect(mapReady, markers) {
        if (!mapReady || markers.isEmpty()) return@LaunchedEffect
        delay(800.milliseconds)
        val bitmap = MapThumbnailStorage.captureBitmap(mapView)
        if (bitmap != null) {
            val saved = MapThumbnailStorage.saveSquare(context, mapId, bitmap)
            Log.d(
                "MapScreen",
                "миниатюра карты: ${if (saved != null) "сохранена" else "ошибка сохранения"}",
            )
        } else {
            Log.d("MapScreen", "миниатюра карты: PixelCopy не сработал")
        }
    }
}

/**
 * Полноэкранный просмотрщик фото: свайп между фото, счётчик и кнопка закрытия.
 * Фото — полноразмерные локальные копии (photo.path), не миниатюры.
 */
@Composable
private fun PhotoViewerDialog(
    photos: List<MarkerPhoto>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialIndex) { photos.size }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                AsyncImage(
                    model = photos[page].path?.let { File(it) },
                    contentDescription = "Фото ${page + 1} из ${photos.size}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Счётчик фото
            Text(
                "${pagerState.currentPage + 1} / ${photos.size}",
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp),
            )

            // Закрытие просмотра
            Text(
                "✕",
                color = Color.White,
                fontSize = 22.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .clickable { onDismiss() },
            )
        }
    }
}

// Коралл и бейдж удаления фото: одинаковы в обеих темах
private val AccentCoral = Color(0xFFF2794B)
private val RemoveBadge = Color(0xCC1F2933)

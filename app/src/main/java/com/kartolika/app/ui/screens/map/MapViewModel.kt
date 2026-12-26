package com.kartolika.app.ui.screens.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kartolika.app.data.local.MockMarkerFactory
import com.kartolika.app.data.local.PerfSettings
import com.kartolika.app.di.ServiceLocator
import com.kartolika.app.domain.model.MapMarkerModel
import com.kartolika.app.domain.model.MapModel
import com.kartolika.app.domain.repository.MapsRepository
import com.kartolika.app.domain.repository.MarkersRepository
import com.kartolika.app.domain.repository.SyncRepository
import com.yandex.mapkit.geometry.Point
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MapViewModel(
    private val mapId: String,
    private val mapsRepository: MapsRepository,
    private val markersRepository: MarkersRepository,
    private val syncRepository: SyncRepository,
) : ViewModel() {

    /** Данные карты из Room. */
    val mapData: StateFlow<MapModel?> = mapsRepository.observeMap(mapId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Метки карты из Room: изменения после любых правок и pull приходят сами. */
    val markers: StateFlow<List<MapMarkerModel>> = markersRepository.observeMarkers(mapId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Метка, по которой пользователь тапнул для диалога. */
    private val _selectedMarker = MutableStateFlow<MapMarkerModel?>(null)
    val selectedMarker: StateFlow<MapMarkerModel?> = _selectedMarker.asStateFlow()

    /** Точка, где пользователь зажал карту для диалога создания метки. */
    private val _pendingPoint = MutableStateFlow<Point?>(null)
    val pendingPoint: StateFlow<Point?> = _pendingPoint.asStateFlow()

    /** Долгое зажатие по карте открывает диалог создания метки в этой точке. */
    fun onMapLongTap(point: Point) {
        _pendingPoint.value = point
    }

    /*
    /** Тап по карте создает метку в этой точке (offline-first: сразу в Room). */
    fun onMapTap(point: Point) {
        viewModelScope.launch {
            try {
                markersRepository.addMarker(mapId, point.latitude, point.longitude)
            } catch (e: Exception) {
                // Метка не сохранена
                android.util.Log.e("MapViewModel", "addMarker failed", e)
            }
        }
    }

    /** Тап по плейсмарку — показываем диалог с информацией и удалением. */
    fun onMarkerTap(markerId: String) {
        viewModelScope.launch {
            _selectedMarker.value = markersRepository.getMarker(markerId)
        }
    }
     */

    fun dismissNewMarker() {
        _pendingPoint.value = null
    }

    /** Сохраняем метку с введёнными пользователем данными и фото (offline-first: сразу в Room). */
    fun saveNewMarker(category: String?, payload: String?, photoUris: List<String>) {
        val point = _pendingPoint.value ?: return
        viewModelScope.launch {
            try {
                markersRepository.addMarker(
                    mapId = mapId,
                    lat = point.latitude,
                    lng = point.longitude,
                    category = category?.takeIf { it.isNotBlank() },
                    payload = payload?.takeIf { it.isNotBlank() },
                    photoUris = photoUris,
                )
            } catch (e: Exception) {
                // Метка не сохранена
                android.util.Log.e("MapViewModel", "addMarker failed", e)
            }
            _pendingPoint.value = null
        }
    }

    /** Тап по плейсмарку показывает диалог с информацией и удалением. */
    fun onMarkerTap(markerId: String) {
        viewModelScope.launch {
            _selectedMarker.value = markersRepository.getMarker(markerId)
        }
    }

    fun dismissMarker() {
        _selectedMarker.value = null
    }

    fun deleteSelectedMarker() {
        val marker = _selectedMarker.value ?: return
        viewModelScope.launch {
            try {
                markersRepository.deleteMarker(marker.id)
                _selectedMarker.value = null
            } catch (e: Exception) {
                android.util.Log.e("MapViewModel", "deleteMarker failed", e)
            }
        }
    }

    /** Push локальных меток и pull чужих изменений с сервера. */
    fun syncNow() {
        viewModelScope.launch {
            try {
                syncRepository.syncNow()
                PerfSettings.setLastSyncAt(System.currentTimeMillis())
            } catch (e: Exception) {
                android.util.Log.e("MapViewModel", "syncNow failed", e)
            }
        }
    }

    /** N mock-меток прямо в Room (мимо sync_queue — на сервер не уйдут). */
    fun insertMock() {
        viewModelScope.launch {
            try {
                MockMarkerFactory.insert(
                    dao = ServiceLocator.database.markerDao(),
                    mapId = mapId,
                    author = ServiceLocator.currentUserId(),
                )
            } catch (e: Exception) {
                android.util.Log.e("MapViewModel", "insertMock failed", e)
            }
        }
    }

    fun clearMock() {
        viewModelScope.launch {
            try {
                ServiceLocator.database.markerDao().deleteMock()
            } catch (e: Exception) {
                android.util.Log.e("MapViewModel", "clearMock failed", e)
            }
        }
    }

    companion object {
        fun factory(mapId: String): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MapViewModel(
                    mapId = mapId,
                    mapsRepository = ServiceLocator.mapsRepository,
                    markersRepository = ServiceLocator.markersRepository,
                    syncRepository = ServiceLocator.syncRepository,
                ) as T
        }
    }
}
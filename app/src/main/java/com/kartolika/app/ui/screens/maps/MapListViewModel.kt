package com.kartolika.app.ui.screens.maps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kartolika.app.di.ServiceLocator
import com.kartolika.app.domain.model.MapModel
import com.kartolika.app.domain.repository.MapsRepository
import com.kartolika.app.domain.repository.SyncRepository
import com.kartolika.app.ui.screens.splash.StartupGate
import com.kartolika.app.util.StartupTimer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MapListViewModel(
    private val mapsRepository: MapsRepository,
    private val syncRepository: SyncRepository,
) : ViewModel() {

    /** Список карт из Room - обновляется сам после любой правки и после pull. */
    private var contentReadyLogged = false
    val maps: StateFlow<List<MapModel>> = mapsRepository.observeMaps()
        .onEach {
            // Раздел 2.9: фиксируем момент, когда данные готовы для первого экрана.
            if (!contentReadyLogged) {
                contentReadyLogged = true
                StartupTimer.mark("данные карт загружены из Room")
                StartupGate.contentReady = true
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun createMap(title: String, template: String = "custom") {
        if (title.isBlank()) return
        viewModelScope.launch {
            try {
                mapsRepository.createMap(title = title.trim(), template = template)
                // Сразу отправляем новую карту в Supabase (если сеть доступна).
                refresh()
            } catch (e: Exception) {
                _error.value = "Не удалось создать карту: ${e.message}"
            }
        }
    }

    fun deleteMap(mapId: String) {
        viewModelScope.launch {
            try {
                mapsRepository.deleteMap(mapId)
                refresh()
            } catch (e: Exception) {
                _error.value = "Не удалось удалить карту: ${e.message}"
            }
        }
    }

    /** Push отложенных операций + pull изменений. Оффлайн не падает - просто false. */
    fun refresh() {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val ok = syncRepository.syncNow()
                if (!ok) _error.value = "Не удалось синхронизироваться. Данные сохранены локально"
            } catch (e: Exception) {
                _error.value = "Ошибка синхронизации: ${e.message}"
            }
            _isSyncing.value = false
        }
    }

    fun dismissError() {
        _error.value = null
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MapListViewModel(
                    mapsRepository = ServiceLocator.mapsRepository,
                    syncRepository = ServiceLocator.syncRepository,
                ) as T
        }
    }
}
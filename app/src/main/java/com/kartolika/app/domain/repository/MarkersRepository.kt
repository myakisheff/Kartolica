package com.kartolika.app.domain.repository

import com.kartolika.app.domain.model.MapMarkerModel
import kotlinx.coroutines.flow.Flow

interface MarkersRepository {

    fun observeMarkers(mapId: String): Flow<List<MapMarkerModel>>

    suspend fun getMarker(markerId: String): MapMarkerModel?

    /** Добавляет метку локально (id генерируется на клиенте) и в очередь синхронизации. */
    suspend fun addMarker(
        mapId: String,
        lat: Double,
        lng: Double,
        category: String? = null,
        payload: String? = null,
        photoUris: List<String> = emptyList(),
    ): MapMarkerModel

    /** Обновляет метку; updatedAt и clientUpdatedAt пересчитываются. */
    suspend fun updateMarker(marker: MapMarkerModel)

    suspend fun deleteMarker(markerId: String)
}
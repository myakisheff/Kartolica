package com.kartolika.app.data.repository

import com.kartolika.app.data.local.ImageStorage
import com.kartolika.app.data.local.dao.MarkerDao
import com.kartolika.app.data.local.dao.SyncDao
import com.kartolika.app.data.local.entity.SyncQueueEntity
import com.kartolika.app.data.remote.SyncOps
import com.kartolika.app.data.remote.SyncTables
import com.kartolika.app.data.remote.supabaseJson
import com.kartolika.app.data.remote.toDomain
import com.kartolika.app.data.remote.toDto
import com.kartolika.app.data.remote.toEntity
import com.kartolika.app.di.ServiceLocator
import com.kartolika.app.domain.model.MapMarkerModel
import com.kartolika.app.domain.model.MarkerPhoto
import com.kartolika.app.domain.repository.MarkersRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.collections.emptyList

class MarkersRepositoryImpl(
    private val markerDao: MarkerDao,
    private val syncDao: SyncDao,
    private val imageStorage: ImageStorage,
) : MarkersRepository {

    override fun observeMarkers(mapId: String): Flow<List<MapMarkerModel>> =
        markerDao.observeByMapId(mapId).map { list -> list.map { it.toDomain() } }

    override suspend fun getMarker(markerId: String): MapMarkerModel? =
        markerDao.getById(markerId)?.toDomain()

    override suspend fun addMarker(
        mapId: String,
        lat: Double,
        lng: Double,
        category: String?,
        payload: String?,
        photoUris: List<String>,
    ): MapMarkerModel {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        // Копируем выбранные фото в filesDir и строим миниатюры ДО вставки в Room,
        // чтобы метка в базе сразу содержала готовые пути.
        val photos = if (photoUris.isEmpty()) {
            android.util.Log.d("MarkersRepo", "addMarker: photoUris пуст - фото не выбираны")
            emptyList()
        } else {
            withContext(Dispatchers.IO) {
                imageStorage.persistPickedPhotos(id, photoUris)
            }
        }
        android.util.Log.d("MarkersRepo", "addMarker: сохранено фото = ${photos.size}, photoPath = ${photos.isNotEmpty()}")
        val marker = MapMarkerModel(
            id = id,
            mapId = mapId,
            author = ServiceLocator.currentUserId(),
            lat = lat,
            lng = lng,
            category = category,
            payload = payload,
            photos = photos,
            photoPath = null,
            photoWidth = null,
            photoHeight = null,
            clientUpdatedAt = now,
            createdAt = now,
            updatedAt = now,
        )
        markerDao.upsert(marker.toEntity())
        enqueueUpsert(marker)
        return marker
    }

    override suspend fun updateMarker(marker: MapMarkerModel) {
        val now = System.currentTimeMillis()
        val updated = marker.copy(updatedAt = now, clientUpdatedAt = now)
        markerDao.upsert(updated.toEntity())
        enqueueUpsert(updated)
    }

    override suspend fun deleteMarker(markerId: String) {
        // author нужен push-у для удаления фото из бакета (<uid>/<markerId>/) —
        // после удаления строки из Room он больше нигде не хранится.
        val marker = markerDao.getById(markerId)
        markerDao.deleteById(markerId)
        imageStorage.deleteMarkerPhotos(markerId)
        syncDao.enqueue(
            SyncQueueEntity(
                tableName = SyncTables.MARKERS,
                recordId = markerId,
                opType = SyncOps.DELETE,
                payload = marker?.let { supabaseJson.encodeToString(it.toDomain().toDto()) },
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    private suspend fun enqueueUpsert(marker: MapMarkerModel) {
        syncDao.enqueue(
            SyncQueueEntity(
                tableName = SyncTables.MARKERS,
                recordId = marker.id,
                opType = SyncOps.UPSERT,
                payload = supabaseJson.encodeToString(marker.toDto()),
                createdAt = System.currentTimeMillis(),
            )
        )
    }
}
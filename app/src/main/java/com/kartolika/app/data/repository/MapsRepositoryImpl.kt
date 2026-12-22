package com.kartolika.app.data.repository

import com.kartolika.app.data.local.dao.MapDao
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
import com.kartolika.app.domain.model.MapModel
import com.kartolika.app.domain.repository.MapsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class MapsRepositoryImpl(
    private val mapDao: MapDao,
    private val markerDao: MarkerDao,
    private val syncDao: SyncDao,
) : MapsRepository {

    override fun observeMaps(): Flow<List<MapModel>> =
        mapDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeMap(mapId: String): Flow<MapModel?> =
        mapDao.observeById(mapId).map { it?.toDomain() }

    override fun observeCount(): Flow<Int> = mapDao.observeCount()

    override fun observeSyncedCount(): Flow<Int> = mapDao.observeSyncedCount()

    override suspend fun createMap(
        title: String,
        template: String,
        color: String?,
        icon: String?,
    ): MapModel {
        val now = System.currentTimeMillis()
        val map = MapModel(
            id = UUID.randomUUID().toString(),
            owner = ServiceLocator.currentUserId(),
            title = title,
            template = template,
            color = color,
            icon = icon,
            shareCode = null,
            isPublished = false,
            createdAt = now,
            updatedAt = now,
        )
        mapDao.upsert(map.toEntity())
        enqueueUpsert(SyncTables.MAPS, map.id, supabaseJson.encodeToString(map.toDto()))
        return map
    }

    override suspend fun updateMap(map: MapModel) {
        val updated = map.copy(updatedAt = System.currentTimeMillis())
        mapDao.upsert(updated.toEntity())
        enqueueUpsert(SyncTables.MAPS, updated.id, supabaseJson.encodeToString(updated.toDto()))
    }

    override suspend fun deleteMap(mapId: String) {
        mapDao.deleteById(mapId)
        // Локальные метки карты удаляем
        markerDao.deleteByMapId(mapId)
        syncDao.enqueue(
            SyncQueueEntity(
                tableName = SyncTables.MAPS,
                recordId = mapId,
                opType = SyncOps.DELETE,
                payload = null,
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    private suspend fun enqueueUpsert(tableName: String, recordId: String, dtoJson: String) {
        syncDao.enqueue(
            SyncQueueEntity(
                tableName = tableName,
                recordId = recordId,
                opType = SyncOps.UPSERT,
                payload = dtoJson,
                createdAt = System.currentTimeMillis(),
            )
        )
    }
}
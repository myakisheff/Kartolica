package com.kartolika.app.data.repository

import com.kartolika.app.data.local.dao.MapDao
import com.kartolika.app.data.local.dao.MarkerDao
import com.kartolika.app.data.local.dao.SyncDao
import com.kartolika.app.data.local.entity.SyncStateEntity
import com.kartolika.app.data.remote.MapDto
import com.kartolika.app.data.remote.MarkerDto
import com.kartolika.app.data.remote.SupabaseClientProvider
import com.kartolika.app.data.remote.SyncOps
import com.kartolika.app.data.remote.SyncTables
import com.kartolika.app.data.remote.toEntity
import com.kartolika.app.data.remote.toIsoTimestamp
import com.kartolika.app.domain.repository.SyncRepository
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

class SyncRepositoryImpl(
    private val syncDao: SyncDao,
    private val mapDao: MapDao,
    private val markerDao: MarkerDao,
) : SyncRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun syncNow(): Boolean {
        val pushOk = pushPending()
        val pullOk = pullMaps() && pullMarkers()
        return pushOk && pullOk
    }

    // ── push: отправляем отложенные операции из sync_queue ────────────────────

    private suspend fun pushPending(): Boolean {
        val pending = syncDao.pending()
        if (pending.isEmpty()) return true

        val client = SupabaseClientProvider.client
        val processed = mutableListOf<Long>()

        for (op in pending) {
            try {
                when (op.tableName) {
                    SyncTables.MAPS -> when (op.opType) {
                        SyncOps.DELETE -> client.from(SyncTables.MAPS).delete { filter { eq("id", op.recordId) } }
                        else -> client.from(SyncTables.MAPS).upsert(json.decodeFromString<MapDto>(op.payload!!))
                    }
                    SyncTables.MARKERS -> when (op.opType) {
                        SyncOps.DELETE -> client.from(SyncTables.MARKERS).delete { filter { eq("id", op.recordId) } }
                        else -> client.from(SyncTables.MARKERS).upsert(json.decodeFromString<MarkerDto>(op.payload!!))
                    }
                }
                processed += op.id
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Сеть/сервер недоступны или ошибка на стороне Supabase:
                // прерываем, очередь сохраняется и дотянем при следующем syncNow().
                break
            }
        }

        if (processed.isNotEmpty()) syncDao.deleteByIds(processed)
        return processed.size == pending.size
    }

    // pull: забираем изменения с последней синхронизации, last-write-wins

    private suspend fun pullMaps(): Boolean {
        val since = (syncDao.getState(SyncTables.MAPS)?.lastSyncedAt ?: 0L).toIsoTimestamp()
        val dtos = try {
            SupabaseClientProvider.client
                .from(SyncTables.MAPS)
                .select { filter { gt("updated_at", since) } }
                .decodeList<MapDto>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false
        }

        for (dto in dtos) {
            val remote = dto.toEntity()
            val local = mapDao.getById(remote.id)
            // Last-write-wins: не затираем локальную несинхронизированную правку более старой удалённой
            if (local == null || remote.updatedAt > local.updatedAt) {
                mapDao.upsert(remote)
            }
        }
        syncDao.upsertState(SyncStateEntity(SyncTables.MAPS, System.currentTimeMillis()))
        return true
    }

    private suspend fun pullMarkers(): Boolean {
        val since = (syncDao.getState(SyncTables.MARKERS)?.lastSyncedAt ?: 0L).toIsoTimestamp()
        val dtos = try {
            SupabaseClientProvider.client
                .from(SyncTables.MARKERS)
                .select { filter { gt("updated_at", since) } }
                .decodeList<MarkerDto>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false
        }

        for (dto in dtos) {
            val remote = dto.toEntity()
            val local = markerDao.getById(remote.id)
            if (local == null || remote.updatedAt > local.updatedAt) {
                markerDao.upsert(remote)
            }
        }
        syncDao.upsertState(SyncStateEntity(SyncTables.MARKERS, System.currentTimeMillis()))
        return true
    }
}
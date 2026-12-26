package com.kartolika.app.data.repository

import android.util.Log
import com.kartolika.app.data.local.dao.MapDao
import com.kartolika.app.data.local.entity.MarkerEntity
import com.kartolika.app.data.local.dao.MarkerDao
import com.kartolika.app.data.local.dao.SyncDao
import com.kartolika.app.data.local.entity.SyncQueueEntity
import com.kartolika.app.data.local.entity.SyncStateEntity
import com.kartolika.app.data.remote.MapDto
import com.kartolika.app.data.remote.MarkerDto
import com.kartolika.app.data.remote.SupabaseClientProvider
import com.kartolika.app.data.remote.SyncOps
import com.kartolika.app.data.remote.SyncTables
import com.kartolika.app.data.remote.supabaseJson
import com.kartolika.app.data.remote.toDomain
import com.kartolika.app.data.remote.toDto
import com.kartolika.app.data.remote.toEntity
import com.kartolika.app.data.remote.toIsoTimestamp
import com.kartolika.app.domain.repository.SyncRepository
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

class SyncRepositoryImpl(
    private val syncDao: SyncDao,
    private val mapDao: MapDao,
    private val markerDao: MarkerDao,
) : SyncRepository {

    private val json = Json { ignoreUnknownKeys = true }

    /** Сколько недостающих карт вернули в очередь за последний pushPending(). */
    private var repairedMapOps = 0

    override suspend fun syncNow(): Boolean {
        // Синхронизация только для авторизованного пользователя: у гостя RLS
        // (owner/author = auth.uid()) всё равно отклонит и push, и pull.
        if (SupabaseClientProvider.client.auth.currentSessionOrNull() == null) {
            Log.i(TAG, "sync пропущена: пользователь не авторизован")
            return false
        }
        var pushOk = pushPending()
        // Если при push вернули в очередь недостающие карты (самовосстановление
        // после FK) — сразу второй заход: карты уходят на сервер, а их метки
        // следуют за ними без повторного нажатия «Синхронизировать».
        if (!pushOk && repairedMapOps > 0) {
            pushOk = pushPending()
        }
        val pullOk = pullMaps() && pullMarkers()
        return pushOk && pullOk
    }

    // ── push: отправляем отложенные операции из sync_queue ────────────────────

    /**
     * Push в два прохода: сначала все операции по maps (родители), затем markers
     * (дети) — FK markers.map_id требует, чтобы карта существовала на сервере.
     * Ошибка одной метки не рвёт очередь: если её карты нет на сервере, но она
     * есть локально — upsert карты снова ставится в очередь (самовосстановление).
     */
    private suspend fun pushPending(): Boolean {
        val pending = syncDao.pending()
        if (pending.isEmpty()) return true
        repairedMapOps = 0
        val reEnqueuedMapIds = mutableSetOf<String>()

        val processed = mutableListOf<Long>()
        var mapsBlocked = false

        // 1) maps
        for (op in pending.filter { it.tableName == SyncTables.MAPS }) {
            if (!pushOne(op, processed)) {
                mapsBlocked = true
                break // сеть/RLS: дальше толкать бессмысленно, очередь сохранится
            }
        }

        // 2) markers — только если maps не упёрлись в сеть/сервер
        if (!mapsBlocked) {
            for (op in pending.filter { it.tableName == SyncTables.MARKERS }) {
                if (op.id in processed) continue
                if (pushOne(op, processed)) continue // успех

                // Возможная причина — FK: карты метки нет на сервере.
                val mapId = op.payload?.let {
                    runCatching { json.decodeFromString<MarkerDto>(it).mapId }.getOrNull()
                }
                if (op.opType == SyncOps.UPSERT && mapId != null) {
                    val local = mapDao.getById(mapId)
                    if (local != null) {
                        // Одну и ту же карту достаточно вернуть в очередь один раз.
                        if (reEnqueuedMapIds.add(mapId)) {
                            syncDao.enqueue(
                                SyncQueueEntity(
                                    tableName = SyncTables.MAPS,
                                    recordId = mapId,
                                    opType = SyncOps.UPSERT,
                                    payload = supabaseJson.encodeToString(local.toDomain().toDto()),
                                    createdAt = System.currentTimeMillis(),
                                )
                            )
                            repairedMapOps++
                            Log.w(
                                TAG,
                                "markers: карты $mapId нет на сервере — пере-поставил upsert карты в очередь, метка ${op.recordId} ждёт второго захода",
                            )
                        }
                        continue // операция метки остаётся в очереди
                    }
                    // Карты нет и локально — метка-сирота: чистим её и операцию.
                    markerDao.deleteById(op.recordId)
                    syncDao.deleteByIds(listOf(op.id))
                    processed.add(op.id) // чтобы счётчик считал её обработанной
                    Log.w(TAG, "markers: метка ${op.recordId} ссылается на удалённую карту — удалил сироту")
                }
            }
        }

        if (processed.isNotEmpty()) syncDao.deleteByIds(processed)
        return processed.size == pending.size
    }

    /** Push одной операции; false — сеть/сервер/RLS (очередь не трогаем). */
    private suspend fun pushOne(op: SyncQueueEntity, processed: MutableList<Long>): Boolean {
        val client = SupabaseClientProvider.client
        return try {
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
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Сеть/сервер недоступны или ошибка на стороне Supabase.
            Log.e(
                TAG,
                "push FAILED: table=${op.tableName} op=${op.opType} " +
                        "record=${op.recordId} payload=${op.payload?.take(300)}",
                e,
            )
            false
        }
    }

    // ── pull: забираем изменения с последней синхронизации, last-write-wins ───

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
            Log.e(TAG, "pullMaps FAILED: since=$since", e)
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
        Log.i(TAG, "pullMaps OK: pulled=${dtos.size}")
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
            Log.e(TAG, "pullMarkers FAILED: since=$since", e)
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
        Log.i(TAG, "pullMarkers OK: pulled=${dtos.size}")
        return true
    }

    companion object {
        private const val TAG = "KartolikaSync"
    }
}
package com.kartolika.app.data.repository

import android.util.Log
import com.kartolika.app.data.local.ImageStorage
import com.kartolika.app.data.local.dao.MapDao
import com.kartolika.app.data.local.entity.MarkerEntity
import com.kartolika.app.data.local.dao.MarkerDao
import com.kartolika.app.data.local.dao.SyncDao
import com.kartolika.app.data.local.entity.SyncQueueEntity
import com.kartolika.app.data.local.entity.SyncStateEntity
import com.kartolika.app.data.remote.MapDto
import com.kartolika.app.data.remote.MarkerDto
import com.kartolika.app.data.remote.PhotoRef
import com.kartolika.app.data.remote.SupabaseClientProvider
import com.kartolika.app.data.remote.SyncOps
import com.kartolika.app.data.remote.SyncTables
import com.kartolika.app.data.remote.YandexStorageProvider
import com.kartolika.app.data.remote.supabaseJson
import com.kartolika.app.data.remote.toDomain
import com.kartolika.app.data.remote.toDto
import com.kartolika.app.data.remote.toEntity
import com.kartolika.app.data.remote.toIsoTimestamp
import com.kartolika.app.data.remote.toPhotoPathJson
import com.kartolika.app.data.remote.toPhotoRefs
import com.kartolika.app.domain.repository.SyncRepository
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

class SyncRepositoryImpl(
    private val syncDao: SyncDao,
    private val mapDao: MapDao,
    private val markerDao: MarkerDao,
    private val imageStorage: ImageStorage,
    private val fallbackPhotoAuthor: () -> String,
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
        // Догрузка фото из бакета: и для только что подтянутых меток, и для тех,
        // у кого скачивание не удалось при прошлых синках (markerDao.getAll()).
        if (pullOk) photoBackfillAll()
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
                    SyncOps.DELETE -> {
                        client.from(SyncTables.MARKERS).delete { filter { eq("id", op.recordId) } }
                        // Строка на сервере удалена — чистим фото в бакете, чтобы не
                        // копить сироты. Если удаление не удалось (нет прав/сеть) —
                        // не блокируем синхронизацию, остатки досмотрит бэкенд.
                        deleteRemotePhotos(op)
                    }
                    else -> client.from(SyncTables.MARKERS).upsert(prepareMarkerDto(op))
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

    /**
     * Загружает ещё не отправленные фото метки в Yandex Object Storage и вписывает
     * публичные URL в photo_path. Сбой загрузки фото не блокирует строку метки:
     * remote_path остаётся пустым, фото догрузится при следующей синхронизации
     * (photo_path в очереди обновится только после успешной загрузки — поэтому
     * операция может пере-залить фото ещё раз, PUT идемпотентен).
     */
    private suspend fun prepareMarkerDto(op: SyncQueueEntity): MarkerDto {
        val dto = json.decodeFromString<MarkerDto>(op.payload!!)
        if (!YandexStorageProvider.isConfigured) return dto
        val refs = dto.photoPath?.toPhotoRefs() ?: return dto
        if (refs.none { it.remotePath.isNullOrBlank() && it.path != null }) return dto

        val updated = refs.toMutableList()
        for (index in refs.indices) {
            val ref = updated[index]
            if (!ref.remotePath.isNullOrBlank()) continue
            val prepared = runCatching { imageStorage.readForUpload(ref.path, ref.thumbPath) }.getOrNull()
            if (prepared == null) {
                Log.w(TAG, "photos: нет локального файла фото #$index метки ${dto.id} — пропускаю")
                continue
            }
            val (fullBytes, thumbBytes) = prepared
            val fullPath = YandexStorageProvider.objectPath(dto.author, dto.id, index, thumb = false)
            val thumbPath = YandexStorageProvider.objectPath(dto.author, dto.id, index, thumb = true)
            val ok = YandexStorageProvider.upload(fullPath, fullBytes, "image/jpeg") &&
                    YandexStorageProvider.upload(thumbPath, thumbBytes, "image/jpeg")
            if (ok) {
                updated[index] = ref.copy(
                    remotePath = YandexStorageProvider.publicUrl(fullPath),
                    remoteThumbPath = YandexStorageProvider.publicUrl(thumbPath),
                )
                Log.i(TAG, "photos: фото #$index метки ${dto.id} залито в бакет ${YandexStorageProvider.bucket}")
            } else {
                Log.w(TAG, "photos: фото #$index метки ${dto.id} не залито — попробую при следующем синке")
            }
        }
        val newJson = updated.toPhotoPathJson()
        return if (newJson != dto.photoPath) dto.copy(photoPath = newJson) else dto
    }

    /** Удаляет объекты фото удалённой метки из бакета (prefix <author>/<markerId>/). */
    private suspend fun deleteRemotePhotos(op: SyncQueueEntity) {
        val dto = op.payload?.let { runCatching { json.decodeFromString<MarkerDto>(it) }.getOrNull() }
        val author = dto?.author ?: fallbackPhotoAuthor()
        val removed = YandexStorageProvider.deleteFolder(author, op.recordId)
        if (removed > 0) Log.i(TAG, "photos: удалено объектов $removed (метка ${op.recordId})")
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
                // Фото с публичными URL без локальных копий скачиваем сразу —
                // UI грузит фото только по локальным path.
                markerDao.upsert(enrichPhotos(remote))
            }
        }
        syncDao.upsertState(SyncStateEntity(SyncTables.MARKERS, System.currentTimeMillis()))
        Log.i(TAG, "pullMarkers OK: pulled=${dtos.size}")
        return true
    }

    // ── фото: догрузка из бакета на принимающей стороне ──────────────────────

    /** Возвращает сущность с локальными путями скачанных фото (если скачалось). */
    private suspend fun enrichPhotos(entity: MarkerEntity): MarkerEntity {
        val refs = entity.photoPath?.toPhotoRefs() ?: return entity
        val updated = downloadMissing(entity.id, refs)
        if (updated === refs) return entity
        return entity.copy(photoPath = updated.toPhotoPathJson())
    }

    /**
     * Догружает фото из бакета для всех меток, у которых есть публичные URL,
     * но нет локальных файлов. Ловит и неудачи прошлых синков: запускается
     * после каждого успешного pull. Точечное обновление photo_path не задевает
     * остальные поля и не создаёт операций в очереди.
     */
    private suspend fun photoBackfillAll() {
        if (!YandexStorageProvider.isConfigured) return
        var touched = 0
        for (entity in markerDao.getAll()) {
            val refs = entity.photoPath?.toPhotoRefs() ?: continue
            val updated = downloadMissing(entity.id, refs)
            if (updated !== refs) {
                markerDao.updatePhotoPath(entity.id, updated.toPhotoPathJson())
                touched++
            }
        }
        if (touched > 0) Log.i(TAG, "photos: догружено фото у меток: $touched")
    }

    /** Скачивает отсутствующие локальные копии; возвращает исходный список, если нечего менять. */
    private suspend fun downloadMissing(markerId: String, refs: List<PhotoRef>): List<PhotoRef> {
        if (refs.none {
                    (!it.remotePath.isNullOrBlank() && (it.path == null || !File(it.path).exists())) ||
                    (!it.remoteThumbPath.isNullOrBlank() && (it.thumbPath == null || !File(it.thumbPath).exists()))
                }) return refs
        val out = refs.toMutableList()
        var changed = false
        for ((index, ref) in refs.withIndex()) {
            val fullFile = imageStorage.photoFile(markerId, index)
            val thumbFile = imageStorage.thumbFile(markerId, index)
            var newPath = ref.path
            var newThumb = ref.thumbPath
            val needFull = !ref.remotePath.isNullOrBlank() && (ref.path == null || !File(ref.path).exists())
            val needThumb = !ref.remoteThumbPath.isNullOrBlank() && (ref.thumbPath == null || !File(ref.thumbPath).exists())
            if (needFull && YandexStorageProvider.download(ref.remotePath!!, fullFile)) newPath = fullFile.absolutePath
            if (needThumb && YandexStorageProvider.download(ref.remoteThumbPath!!, thumbFile)) newThumb = thumbFile.absolutePath
            if (newPath != ref.path || newThumb != ref.thumbPath) {
                out[index] = ref.copy(path = newPath, thumbPath = newThumb)
                changed = true
                Log.i(TAG, "photos: скачано фото #$index метки $markerId")
            }
        }
        return if (changed) out else refs
    }

    companion object {
        private const val TAG = "KartolikaSync"
    }
}

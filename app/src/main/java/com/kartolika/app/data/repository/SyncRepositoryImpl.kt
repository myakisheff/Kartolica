package com.kartolika.app.data.repository

import android.util.Log
import com.kartolika.app.data.local.dao.MapDao
import com.kartolika.app.data.local.ImageStorage
import com.kartolika.app.data.local.entity.MarkerEntity
import com.kartolika.app.data.local.dao.MarkerDao
import com.kartolika.app.data.local.dao.SyncDao
import com.kartolika.app.data.local.entity.SyncQueueEntity
import com.kartolika.app.data.local.entity.SyncStateEntity
import com.kartolika.app.data.remote.MapDto
import com.kartolika.app.data.remote.PhotoRef
import com.kartolika.app.data.remote.MarkerDto
import com.kartolika.app.data.remote.SupabaseClientProvider
import com.kartolika.app.data.remote.SyncOps
import com.kartolika.app.data.remote.SyncTables
import com.kartolika.app.data.remote.supabaseJson
import com.kartolika.app.data.remote.toPhotoPathJson
import com.kartolika.app.data.remote.toPhotoRefs
import com.kartolika.app.data.remote.toDomain
import com.kartolika.app.data.remote.toDto
import com.kartolika.app.data.remote.toEntity
import com.kartolika.app.data.remote.toIsoTimestamp
import com.kartolika.app.domain.repository.SyncRepository
import com.kartolika.app.di.ServiceLocator
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.storage.storage
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

class SyncRepositoryImpl(
    private val syncDao: SyncDao,
    private val mapDao: MapDao,
    private val markerDao: MarkerDao,
    private val imageStorage: ImageStorage,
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
        var pending = syncDao.pending()
        backfillPhotoUploads(pending)
        pending = syncDao.pending()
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

    /**
     * Самовосстановление фото: если фото метки так и не загрузилось в Storage
     * (сбой сети/RLS при живой строке на сервере) — ставим метку обратно в очередь.
     * Чтобы не зациклиться, берём только метки, у которых хотя бы одно фото реально
     * лежит локально, и не дублируем уже стоящие в очереди операции.
     */
    private suspend fun backfillPhotoUploads(pending: List<SyncQueueEntity>) {
        val queuedMarkerIds = pending
            .filter { it.tableName == SyncTables.MARKERS && it.opType == SyncOps.UPSERT }
            .mapTo(mutableSetOf()) { it.recordId }
        var enqueued = 0
        for (marker in markerDao.pendingPhotoUploads()) {
            if (!queuedMarkerIds.add(marker.id)) continue
            val photos = marker.toDomain().photos
            val hasLocal = photos.any { photo ->
                photo.remotePath == null && photo.path != null && File(photo.path).exists()
            }
            if (!hasLocal) continue
            syncDao.enqueue(
                SyncQueueEntity(
                    tableName = SyncTables.MARKERS,
                    recordId = marker.id,
                    opType = SyncOps.UPSERT,
                    payload = supabaseJson.encodeToString(marker.toDomain().toDto()),
                    createdAt = System.currentTimeMillis(),
                )
            )
            enqueued++
            Log.i(TAG, "photo backfill: метка ${marker.id} снова в очереди — фото без remote-пути")
        }
        if (enqueued > 0) Log.i(TAG, "photo backfill: вернул в очередь $enqueued меток с нелокализованными фото")
    }

    /** Сеть РФ↔Supabase нестабильна: до трёх попыток загрузки с растущей паузой. */
    private suspend fun uploadWithRetry(key: String, bytes: ByteArray): Boolean {
        repeat(UPLOAD_RETRIES) { attempt ->
            val ok = runCatching {
                SupabaseClientProvider.client.storage.from(BUCKET).upload(key, bytes) { upsert = true }
            }.isSuccess
            if (ok) return true
            if (attempt < UPLOAD_RETRIES - 1) delay(UPLOAD_RETRY_DELAY_MS * (attempt + 1))
        }
        return false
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
                    else -> {
                        // Фото грузим в Storage ДО upsert строки, чтобы photo_path ссылался на уже существующие объекты.
                        // Если хоть одно фото не загрузилось — строку НЕ пушим: операция остаётся в очереди
                        // и фото будут ретраиться на следующем синке.
                        val dto = json.decodeFromString<MarkerDto>(op.payload!!)
                        val (ready, allUploaded) = uploadMarkerPhotos(op.recordId, dto)
                        if (!allUploaded) return false
                        client.from(SyncTables.MARKERS).upsert(ready)
                    }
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

    // ── фото в Supabase Storage ──────────────────────────────────────────────

    private var storageBucketReady = false

    /** Идемпотентно гарантирует публичный bucket markers (без прав — только лог). */
    private suspend fun ensureStorageBucket() {
        if (storageBucketReady) return
        storageBucketReady = true
        runCatching {
            SupabaseClientProvider.client.storage.createBucket(BUCKET) { public = true }
            Log.i(TAG, "storage: создан публичный bucket $BUCKET")
        }.onFailure {
            Log.i(TAG, "storage: bucket $BUCKET уже существует или создать не удалось (${it.message})")
        }
    }

    /**
     * Загружает в Storage фото метки без remote-пути. Возвращает DTO с обновлённым
     * photo_path и признак «все фото загружены»: при сбое хотя бы одного фото строка
     * не пушится (операция остаётся в очереди). Сбой одного фото не отменяет попытки
     * остальных.
     */
    private suspend fun uploadMarkerPhotos(markerId: String, dto: MarkerDto): Pair<MarkerDto, Boolean> {
        val refs = dto.photoPath.toPhotoRefs()
        if (refs.isEmpty()) return Pair(dto, true)
        ensureStorageBucket()
        val client = SupabaseClientProvider.client
        val uid = ServiceLocator.currentUserId()
        var changed = false
        var allUploaded = true
        val updated = refs.mapIndexed { i, ref ->
            var r = ref
            val fullFile = r.path?.takeIf { File(it).exists() }
            if (r.remotePath == null && fullFile != null) {
                val key = "$uid/$markerId/$i.jpg"
                if (uploadWithRetry(key, File(fullFile).readBytes())) {
                    r = r.copy(remotePath = key)
                    changed = true
                    Log.d(TAG, "storage: фото $i метки $markerId загружено ($key)")
                } else {
                    allUploaded = false
                    Log.e(TAG, "storage: не удалось загрузить фото $i метки $markerId (после ретраев)")
                }
            }
            val thumbFile = r.thumbPath?.takeIf { File(it).exists() }
            if (r.remoteThumbPath == null && thumbFile != null) {
                val key = "$uid/$markerId/${i}_thumb.jpg"
                if (uploadWithRetry(key, File(thumbFile).readBytes())) {
                    r = r.copy(remoteThumbPath = key)
                    changed = true
                } else {
                    allUploaded = false
                    Log.e(TAG, "storage: не удалось загрузить миниатюру $i метки $markerId (после ретраев)")
                }
            }
            r
        }
        if (!changed) return Pair(dto, allUploaded)
        // Запоминаем remote-пути локально, чтобы повторный push не перекачивал файлы
        mergeRemotePaths(markerId, updated)
        return Pair(dto.copy(photoPath = updated.toPhotoPathJson()), allUploaded)
    }

    /** Переносит remote-пути из успешно загруженных ссылок в локальную запись метки. */
    private suspend fun mergeRemotePaths(markerId: String, uploaded: List<PhotoRef>) {
        val entity = markerDao.getById(markerId) ?: return
        val current = entity.photoPath.toPhotoRefs()
        if (current.size != uploaded.size) return
        val merged = current.mapIndexed { i, ref ->
            ref.copy(
                remotePath = ref.remotePath ?: uploaded[i].remotePath,
                remoteThumbPath = ref.remoteThumbPath ?: uploaded[i].remoteThumbPath,
            )
        }
        markerDao.upsert(entity.copy(photoPath = merged.toPhotoPathJson()))
    }

    /** Скачивает фото метки из Storage, если локальных файлов нет; повторно использует уже скачанные. */
    private suspend fun hydrateMarkerPhotos(entity: MarkerEntity) {
        val refs = entity.photoPath.toPhotoRefs()
        if (refs.isEmpty()) return
        val client = SupabaseClientProvider.client
        val markerId = entity.id
        var changed = false
        val merged = refs.mapIndexed { i, ref ->
            var r = ref
            if (r.path == null || !File(r.path).exists()) {
                // Уже скачанное фото? Переиспользуем без сети
                val reused = imageStorage.existingRemotePhotoPath(markerId, i)
                if (reused != null) {
                    r = r.copy(path = reused)
                    changed = true
                } else if (r.remotePath != null) {
                    runCatching {
                        val bytes = client.storage.from(BUCKET).downloadPublic(r.remotePath!!)
                        val saved = imageStorage.persistRemotePhoto(markerId, i, bytes)
                        r = r.copy(path = saved.path, width = saved.width, height = saved.height)
                        changed = true
                        Log.d(TAG, "storage: фото $i метки $markerId скачано")
                    }.onFailure { Log.e(TAG, "storage: не удалось скачать фото $i метки $markerId", it) }
                }
            }
            if (r.thumbPath == null || !File(r.thumbPath!!).exists()) {
                val reusedThumb = imageStorage.existingRemoteThumbPath(markerId, i)
                if (reusedThumb != null) {
                    r = r.copy(thumbPath = reusedThumb)
                    changed = true
                } else if (r.remoteThumbPath != null) {
                    runCatching {
                        val bytes = client.storage.from(BUCKET).downloadPublic(r.remoteThumbPath!!)
                        r = r.copy(thumbPath = imageStorage.persistRemotePhotoThumb(markerId, i, bytes))
                        changed = true
                    }.onFailure { Log.e(TAG, "storage: не удалось скачать миниатюру $i метки $markerId", it) }
                }
            }
            r
        }
        if (changed) markerDao.upsert(entity.copy(photoPath = merged.toPhotoPathJson()))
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
                // Файлы фото догружаем из Storage, чтобы они появились офлайн
                hydrateMarkerPhotos(remote)
            }
        }
        syncDao.upsertState(SyncStateEntity(SyncTables.MARKERS, System.currentTimeMillis()))
        Log.i(TAG, "pullMarkers OK: pulled=${dtos.size}")
        return true
    }

    companion object {
        private const val TAG = "KartolikaSync"
        private const val BUCKET = "markers"
        private const val UPLOAD_RETRIES = 3
        private const val UPLOAD_RETRY_DELAY_MS = 1_500L
    }
}
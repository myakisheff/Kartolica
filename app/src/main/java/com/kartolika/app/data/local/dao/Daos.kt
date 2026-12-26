package com.kartolika.app.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Upsert
import com.kartolika.app.data.local.entity.MapEntity
import com.kartolika.app.data.local.entity.MarkerEntity
import com.kartolika.app.data.local.entity.SyncQueueEntity
import com.kartolika.app.data.local.entity.SyncStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MapDao {

    @Query("SELECT * FROM maps ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MapEntity>>

    @Query("SELECT * FROM maps WHERE id = :id")
    fun observeById(id: String): Flow<MapEntity?>

    @Query("SELECT COUNT(*) FROM maps")
    fun observeCount(): Flow<Int>

    /** Карты без необработанных операций в очереди — считаем их синхронизированными. */
    @Query(
        "SELECT COUNT(*) FROM maps " +
                "WHERE id NOT IN (SELECT recordId FROM sync_queue WHERE tableName = 'maps')",
    )
    fun observeSyncedCount(): Flow<Int>

    @Query("SELECT * FROM maps WHERE id = :id")
    suspend fun getById(id: String): MapEntity?

    @Upsert
    suspend fun upsert(map: MapEntity)

    @Upsert
    suspend fun upsertAll(maps: List<MapEntity>)

    @Query("DELETE FROM maps WHERE id = :id")
    suspend fun deleteById(id: String)

    /** Перепривязка владельца локальных карт к реальному uid после первого входа. */
    @Query("UPDATE maps SET owner = :newOwner WHERE owner != :newOwner")
    suspend fun rebindOwner(newOwner: String)
}

@Dao
interface MarkerDao {

    @Query("SELECT * FROM markers WHERE mapId = :mapId ORDER BY createdAt ASC")
    fun observeByMapId(mapId: String): Flow<List<MarkerEntity>>

    @Query("SELECT * FROM markers WHERE id = :id")
    suspend fun getById(id: String): MarkerEntity?

    @Upsert
    suspend fun upsert(marker: MarkerEntity)

    @Upsert
    suspend fun upsertAll(markers: List<MarkerEntity>)

    @Query("DELETE FROM markers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM markers WHERE mapId = :mapId")
    suspend fun deleteByMapId(mapId: String)

    /** Все метки без сортировки — для догрузки фото из бакета. */
    @Query("SELECT * FROM markers")
    suspend fun getAll(): List<MarkerEntity>

    /** Точечное обновление photo_path (догрузка фото), остальное не трогаем. */
    @Query("UPDATE markers SET photoPath = :photoPath WHERE id = :id")
    suspend fun updatePhotoPath(id: String, photoPath: String?)

    /** Перепривязка автора локальных меток к реальному uid после первого входа. */
    @Query("UPDATE markers SET author = :newOwner WHERE author != :newOwner")
    suspend fun rebindAuthor(newOwner: String)
    /** Удаление всех mock-меток одной строкой (моки не попадают в push). */
    @Query("DELETE FROM markers WHERE category = 'mock'")
    suspend fun deleteMock()
}

@Dao
interface SyncDao {

    @Insert
    suspend fun enqueue(op: SyncQueueEntity)

    @Query("SELECT * FROM sync_queue ORDER BY id ASC")
    suspend fun pending(): List<SyncQueueEntity>

    @Query("DELETE FROM sync_queue WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT * FROM sync_state WHERE tableName = :tableName")
    suspend fun getState(tableName: String): SyncStateEntity?

    @Upsert
    suspend fun upsertState(state: SyncStateEntity)

    /** Переписываем owner внутри JSON payload, чтобы push прошёл RLS после входа. */
    @Query(
        "UPDATE sync_queue SET payload = json_set(payload, '$.owner', :newOwner) " +
                "WHERE tableName = 'maps' AND json_valid(payload) " +
                "AND json_extract(payload, '$.owner') != :newOwner",
    )
    suspend fun rebindQueueMapsOwner(newOwner: String)

    @Query(
        "UPDATE sync_queue SET payload = json_set(payload, '$.author', :newOwner) " +
                "WHERE tableName = 'markers' AND json_valid(payload) " +
                "AND json_extract(payload, '$.author') != :newOwner",
    )
    suspend fun rebindQueueMarkersAuthor(newOwner: String)
}

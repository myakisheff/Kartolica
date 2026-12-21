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

    @Query("SELECT * FROM maps WHERE id = :id")
    suspend fun getById(id: String): MapEntity?

    @Upsert
    suspend fun upsert(map: MapEntity)

    @Upsert
    suspend fun upsertAll(maps: List<MapEntity>)

    @Query("DELETE FROM maps WHERE id = :id")
    suspend fun deleteById(id: String)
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
}
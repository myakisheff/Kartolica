package com.kartolika.app.data.local.entity

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(tableName = "maps")
data class MapEntity(
    @PrimaryKey val id: String,
    val owner: String,
    val title: String,
    val template: String,
    val color: String? = null,
    val icon: String? = null,
    val shareCode: String? = null,
    val isPublished: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "markers",
    indices = [
        Index("mapId"),
        Index("mapId", "clientUpdatedAt"),
    ],
)
data class MarkerEntity(
    @PrimaryKey val id: String,
    val mapId: String,
    val author: String,
    val lat: Double,
    val lng: Double,
    val category: String? = null,
    /** Произвольное содержимое метки в виде JSON-строки (в Supabase — payload jsonb). */
    val payload: String? = null,
    val photoPath: String? = null,
    val photoWidth: Int? = null,
    val photoHeight: Int? = null,
    val clientUpdatedAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Отложенная операция для push в Supabase (offline-first очередь). */
@Entity(tableName = "sync_queue", indices = [Index("tableName", "recordId")])
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Таблица назначения в Supabase: maps | markers */
    val tableName: String,
    val recordId: String,
    /** UPSERT | DELETE */
    val opType: String,
    /** Снимок записи на момент изменения (DTO в JSON). Для DELETE — null. */
    val payload: String? = null,
    val createdAt: Long,
)

/** Дата последнего успешного pull по каждой таблице (для инкрементальной загрузки). */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val tableName: String,
    val lastSyncedAt: Long,
)
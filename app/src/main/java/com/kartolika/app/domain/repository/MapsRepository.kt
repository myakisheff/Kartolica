package com.kartolika.app.domain.repository

import com.kartolika.app.domain.model.MapModel
import kotlinx.coroutines.flow.Flow

/**
 * Репозиторий карт. Все чтения из локальной Room (offline-first),
 * все записи локально + постановка в очередь синхронизации.
 */
interface MapsRepository {

    fun observeMaps(): Flow<List<MapModel>>

    fun observeMap(mapId: String): Flow<MapModel?>

    /** Число карт в локальной базе. */
    fun observeCount(): Flow<Int>

    /** Число карт без необработанных операций в очереди (считаем синхронизированными). */
    fun observeSyncedCount(): Flow<Int>

    /** Создаёт карту локально, id генерируется на клиенте (uuid). */
    suspend fun createMap(
        title: String,
        template: String,
        color: String? = null,
        icon: String? = null,
    ): MapModel

    /**
     * Обновляет карту. updatedAt пересчитывается на клиенте (last-write-wins),
     * поля owner/createdAt/id не трогаются.
     */
    suspend fun updateMap(map: MapModel)

    /** Удаляет карту вместе с локальными метками и ставит DELETE в очередь. */
    suspend fun deleteMap(mapId: String)
}
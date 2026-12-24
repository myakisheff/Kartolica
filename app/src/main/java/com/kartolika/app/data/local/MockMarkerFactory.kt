package com.kartolika.app.data.local

import com.kartolika.app.data.local.dao.MarkerDao
import com.kartolika.app.data.local.entity.MarkerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

/** Генерирует тестовые метки прямо в Room, минуя очередь синхронизации. */
object MockMarkerFactory {

    const val MOCK_CATEGORY = "mock"
    const val DEFAULT_COUNT = 5000

    /**
     * Вставляет count меток в Room вокруг центра (lat, lng).
     * Не пишет в sync_queue — метки чисто локальные и никогда не пушатся.
     */
    suspend fun insert(
        dao: MarkerDao,
        mapId: String,
        author: String,
        count: Int = DEFAULT_COUNT,
        centerLat: Double = 58.6035,
        centerLng: Double = 49.6679,
    ) {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val rnd = Random(42)
            val markers = List(count) {
                MarkerEntity(
                    id = "mock-$now-$it",
                    mapId = mapId,
                    author = author,
                    lat = centerLat + (rnd.nextDouble() - 0.5) * 0.20,
                    lng = centerLng + (rnd.nextDouble() - 0.5) * 0.40,
                    category = MOCK_CATEGORY,
                    payload = null,
                    photoPath = null,
                    photoWidth = null,
                    photoHeight = null,
                    clientUpdatedAt = now,
                    createdAt = now,
                    updatedAt = now,
                )
            }
            dao.upsertAll(markers)
        }
    }
}

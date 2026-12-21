package com.kartolika.app.data.local

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.kartolika.app.data.local.dao.MapDao
import com.kartolika.app.data.local.dao.MarkerDao
import com.kartolika.app.data.local.dao.SyncDao
import com.kartolika.app.data.local.entity.MapEntity
import com.kartolika.app.data.local.entity.MarkerEntity
import com.kartolika.app.data.local.entity.SyncQueueEntity
import com.kartolika.app.data.local.entity.SyncStateEntity

@Database(
    entities = [
        MapEntity::class,
        MarkerEntity::class,
        SyncQueueEntity::class,
        SyncStateEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class KartolikaDatabase : RoomDatabase() {

    abstract fun mapDao(): MapDao
    abstract fun markerDao(): MarkerDao
    abstract fun syncDao(): SyncDao

    companion object {
        fun build(context: Context): KartolikaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                KartolikaDatabase::class.java,
                "kartolika.db",
            )
                // На этапе разработки: при смене схемы база пересоздаётся, а не падает.
                // Перед финальноым релизом заменить на нормальные миграции.
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
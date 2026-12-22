package com.kartolika.app.di

import android.content.Context
import com.kartolika.app.BuildConfig
import com.kartolika.app.data.local.ImageStorage
import com.kartolika.app.data.local.KartolikaDatabase
import com.kartolika.app.data.remote.SupabaseClientProvider
import com.kartolika.app.data.repository.MapsRepositoryImpl
import com.kartolika.app.data.repository.MarkersRepositoryImpl
import com.kartolika.app.data.repository.SyncRepositoryImpl
import com.kartolika.app.domain.repository.MapsRepository
import com.kartolika.app.domain.repository.MarkersRepository
import com.kartolika.app.domain.repository.SyncRepository
import java.util.UUID

object ServiceLocator {

    lateinit var appContext: Context
        private set

    val database: KartolikaDatabase by lazy { KartolikaDatabase.build(appContext) }

    val mapsRepository: MapsRepository by lazy {
        MapsRepositoryImpl(database.mapDao(), database.markerDao(), database.syncDao())
    }

    val markersRepository: MarkersRepository by lazy {
        MarkersRepositoryImpl(database.markerDao(), database.syncDao(), imageStorage)
    }

    val imageStorage: ImageStorage by lazy { ImageStorage(appContext) }

    val syncRepository: SyncRepository by lazy {
        SyncRepositoryImpl(database.syncDao(), database.mapDao(), database.markerDao())
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        SupabaseClientProvider.init(
            url = BuildConfig.SUPABASE_URL,
            anonKey = BuildConfig.SUPABASE_ANON_KEY,
        )
    }

    /**
     * ВРЕМЕННО: локальный стаб идентификатора пользователя.
     * После реализации авторизации (Supabase Auth) заменить на реальный uid из сессии,
     * иначе RLS будет отклонять записи с owner/author != auth.uid().
     */
    fun currentUserId(): String {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_USER_ID, null)
            ?: UUID.randomUUID().toString().also { id ->
                prefs.edit().putString(KEY_USER_ID, id).apply()
            }
    }

    private const val PREFS_NAME = "kartolika_prefs"
    private const val KEY_USER_ID = "local_user_id"
}
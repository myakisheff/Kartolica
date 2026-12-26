package com.kartolika.app.di

import android.content.Context
import android.util.Log
import com.kartolika.app.BuildConfig
import com.kartolika.app.data.local.ImageStorage
import com.kartolika.app.data.local.KartolikaDatabase
import com.kartolika.app.data.remote.SupabaseClientProvider
import com.kartolika.app.data.repository.AuthRepositoryImpl
import com.kartolika.app.data.repository.MapsRepositoryImpl
import com.kartolika.app.data.repository.MarkersRepositoryImpl
import com.kartolika.app.data.repository.SyncRepositoryImpl
import com.kartolika.app.domain.repository.AuthRepository
import com.kartolika.app.domain.repository.MapsRepository
import com.kartolika.app.domain.repository.MarkersRepository
import com.kartolika.app.domain.repository.SyncRepository
import java.util.UUID
import androidx.core.content.edit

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
        SyncRepositoryImpl(
            syncDao = database.syncDao(),
            mapDao = database.mapDao(),
            markerDao = database.markerDao(),
            imageStorage = imageStorage,
            // У старых delete-операций в очереди payload пустой — автор берём из сессии.
            fallbackPhotoAuthor = { currentUserId() },
        )
    }

    val authRepository: AuthRepository by lazy { AuthRepositoryImpl() }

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
        // Реальный uid из Supabase Auth, если пользователь уже входил.
        runCatching { authRepository.currentUserId() }.getOrNull()?.let { return it }
        // Иначе — локальный стаб (первый запуск, гость).
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_USER_ID, null)
            ?: UUID.randomUUID().toString().also { id ->
                prefs.edit { putString(KEY_USER_ID, id) }
            }
    }

    /**
     * Перепривязывает локальные данные к реальному uid после входа в аккаунт.
     * Карты/метки, созданные до первого входа, остались со стаб-uid — RLS
     * отклонял их push (row-level security policy). Делается один раз на каждый
     * новый uid: правит и сами строки в Room, и JSON payload внутри очереди.
     */
    suspend fun rebindOwnerToCurrentUser() {
        val uid = runCatching { authRepository.currentUserId() }.getOrNull() ?: return
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_BOUND_UID, null) == uid) return

        val db = database
        db.mapDao().rebindOwner(uid)
        db.markerDao().rebindAuthor(uid)
        db.syncDao().rebindQueueMapsOwner(uid)
        db.syncDao().rebindQueueMarkersAuthor(uid)
        prefs.edit { putString(KEY_BOUND_UID, uid)}
        Log.i("KartolikaSync", "owner перепривязан на uid=${uid.take(8)}…")
    }

    private const val PREFS_NAME = "kartolika_prefs"
    private const val KEY_USER_ID = "local_user_id"
    private const val KEY_BOUND_UID = "owner_bound_uid"
}
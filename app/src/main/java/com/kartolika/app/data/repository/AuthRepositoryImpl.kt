package com.kartolika.app.data.repository

import android.content.Context
import com.kartolika.app.data.remote.SupabaseClientProvider
import com.kartolika.app.di.ServiceLocator
import com.kartolika.app.domain.repository.AuthRepository
import com.kartolika.app.domain.repository.AuthSession
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import androidx.core.content.edit

class AuthRepositoryImpl : AuthRepository {

    private val auth get() = SupabaseClientProvider.client.auth

    private val prefs get() = ServiceLocator.appContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override val session: Flow<AuthSession?> = auth.sessionStatus.map { status ->
        when (status) {
            is SessionStatus.Authenticated -> status.session.user?.let { user ->
                AuthSession(user.id, user.email)
            }
            // Loading и NetworkError на старте трактуем как «гость»,
            // пока сессия не восстановится — UI потом сам переключится на профиль
            else -> null
        }
    }

    override suspend fun signUp(email: String, password: String): Boolean {
        // подтверждении email.
        val user = auth.signUpWith(Email) {
            this.email = email
            this.password = password
        }
        user?.id?.let { saveUid(it) }
        // Сессия есть сразу только если подтверждение email в Supabase отключено.
        return auth.currentSessionOrNull() != null
    }

    override suspend fun signIn(email: String, password: String) {
        auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
        auth.currentUserOrNull()?.let { saveUid(it.id) }
    }

    override suspend fun signOut() {
        auth.signOut()
        // Сохранённый uid не удаляем: локальные карты остаются привязанными
        // к аккаунту, чтобы после повторного входа push прошёл с тем же owner.
    }

    override suspend fun restoreSession() {
        runCatching { auth.currentSessionOrNull() }
    }

    override fun currentUserId(): String? = prefs.getString(KEY_UID, null)

    private fun saveUid(uid: String) {
        prefs.edit { putString(KEY_UID, uid) }
    }

    companion object {
        private const val PREFS_NAME = "kartolika_prefs"
        private const val KEY_UID = "auth_user_id"
    }
}
package com.kartolika.app.domain.repository

import kotlinx.coroutines.flow.Flow

/** Текущая сессия пользователя (null — гость). */
data class AuthSession(
    val userId: String,
    val email: String?,
)

interface AuthRepository {

    /** Поток сессии: null, если не авторизован, иначе uid и email. */
    val session: Flow<AuthSession?>

    /**
     * Регистрация по email и паролю. Возвращает true, если сессия получена сразу
     * (подтверждение email отключено в Supabase), false, если нужно подтвердить email.
     */
    suspend fun signUp(email: String, password: String): Boolean

    /** Вход по email и паролю. При ошибке бросает исключение. */
    suspend fun signIn(email: String, password: String)

    suspend fun signOut()

    /** Восстанавливает сессию из хранилища при старте приложения (если была). */
    suspend fun restoreSession()

    /** Локально сохранённый uid последней сессии (для RLS) или null, если не входил. */
    fun currentUserId(): String?
}
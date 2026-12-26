package com.kartolika.app.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage


object SupabaseClientProvider {
    @Volatile
    private var _client: SupabaseClient? = null

    val client: SupabaseClient
        get() = _client
            ?: error("Supabase не инициализирован. Вызовать ServiceLocator.init()")

    /** Вызывается один раз из ServiceLocator.init(). */
    fun init(url: String, anonKey: String) {
        if (_client != null) return
        _client = createSupabaseClient(url, anonKey) {
            install(Postgrest)
            install(Storage)
            install(Auth)
            // Сеть РФ↔Supabase нестабильна: коннект фейлим быстро (быстрее сработает
            // ретрай), а на общее время запроса отводим 3 минуты — большие фото
            // по медленному каналу не должны обрываться на 60-й секунде.
            httpConfig {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 180_000
            }
        }
    }
}
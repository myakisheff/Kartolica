package com.kartolika.app.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import kotlin.time.Duration.Companion.seconds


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
            requestTimeout = 60.seconds
        }
    }
}
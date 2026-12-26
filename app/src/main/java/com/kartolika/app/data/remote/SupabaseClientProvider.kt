package com.kartolika.app.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit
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
            // Сеть РФ↔Supabase нестабильна: на коннект даём 15 с (быстрый фейл ->
            // срабатывает ретрай uploadWithRetry), а общий лимит запроса поднят
            // до 2 минут, чтобы большое фото не обрывалось на медленном канале.
            httpEngine = OkHttp.create {
                config {
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(120, TimeUnit.SECONDS)
                    writeTimeout(120, TimeUnit.SECONDS)
                }
            }
            requestTimeout = 120.seconds
        }
    }
}
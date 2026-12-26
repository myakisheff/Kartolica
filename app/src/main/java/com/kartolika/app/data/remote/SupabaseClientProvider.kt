package com.kartolika.app.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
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
            // ВАЖНО: у Postgrest свой таймаут с дефолтом 30 с, который применяется
            // per-request (PostgrestImpl: timeout { requestTimeoutMillis = config.timeout })
            // и ПЕРЕКРЫВАЕТ requestTimeout ниже. Без этого любой POST к таблицам
            // обрывается на 30-й секунде, а не на 120-й (видно в логах: request_timeout=30000).
            install(Postgrest) { timeout = 120.seconds }
            install(Auth)
            // Сеть РФ↔Supabase нестабильна: на коннект даём 15 с (быстрый фейл
            // вместо 60-секундного зависания), общий лимит запроса — 2 минуты.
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
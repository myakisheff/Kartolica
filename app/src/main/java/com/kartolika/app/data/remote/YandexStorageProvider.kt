package com.kartolika.app.data.remote

import android.util.Log
import com.kartolika.app.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Фото меток: Yandex Object Storage (S3-совместимый, регион ru-central1).
 *
 * Имя бакета и ключи приходят из keys.properties (YS3_BUCKET, YS3_ACCESS_KEY_ID,
 * YS3_SECRET_ACCESS_KEY) и зашиваются в BuildConfig. Пока ключи пустые, провайдер
 * «не настроен»: фото остаются только локально, синхронизация строк в Supabase
 * работает как раньше.
 *
 * Подпись запросов — AWS Signature V4, реализована на месте (javax.crypto):
 * для PUT/GET/DELETE этого достаточно без AWS SDK и лишних мегабайт в APK.
 * Схема путей — <uid>/<markerId>/<i>.jpg и <i>_thumb.jpg: тот же принцип,
 * что был в Supabase Storage.
 */
object YandexStorageProvider {

    private const val TAG = "KartolikaYs3"
    private const val ENDPOINT = "https://storage.yandexcloud.net"
    private const val HOST = "storage.yandexcloud.net"
    private const val REGION = "ru-central1"
    private const val SERVICE = "s3"

    val bucket: String get() = BuildConfig.YS3_BUCKET

    val isConfigured: Boolean
        get() = bucket.isNotBlank() &&
                BuildConfig.YS3_ACCESS_KEY_ID.isNotBlank() &&
                BuildConfig.YS3_SECRET_ACCESS_KEY.isNotBlank()

    /** Публичный URL объекта (бакет с публичным чтением объектов). */
    fun publicUrl(objectPath: String): String = "$ENDPOINT/$bucket/$objectPath"

    /** Путь объекта в бакете: <uid>/<markerId>/<i>.jpg или <i>_thumb.jpg. */
    fun objectPath(authorUid: String, markerId: String, index: Int, thumb: Boolean): String =
        "$authorUid/$markerId/$index${if (thumb) "_thumb" else ""}.jpg"

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            // DNS-резолв в connectTimeout не входит: callTimeout ограничивает
            // вызов целиком, чтобы зависший DNS не подвешивал синхронизацию.
            .callTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Все сетевые вызовы выполняются на Dispatchers.IO: syncNow крутится на
     * Compose UI-диспетчере, а блокирующий OkHttp на главном потоке ловит
     * NetworkOnMainThreadException (StrictMode).
     */

    /** PUT объекта. true — объект залит (ответ 2xx). */
    suspend fun upload(objectPath: String, bytes: ByteArray, contentType: String): Boolean {
        if (!isConfigured) return false
        return withContext(Dispatchers.IO) {
            execute(
                signedRequest("PUT", "/$bucket/$objectPath", bytes, contentType),
                "upload $objectPath",
            )
        }
    }

    /** DELETE объекта. */
    suspend fun delete(objectPath: String): Boolean {
        if (!isConfigured) return false
        return withContext(Dispatchers.IO) {
            execute(signedRequest("DELETE", "/$bucket/$objectPath", ByteArray(0), null), "delete $objectPath")
        }
    }

    /**
     * Удаляет все объекты префикса <uid>/<markerId>/ — сироты после удаления метки.
     * Возвращает число удалённых; при отсутствии права удаления (роль uploader)
     * вернёт 0, это не ошибка синхронизации.
     */
    suspend fun deleteFolder(authorUid: String, markerId: String): Int {
        if (!isConfigured) return 0
        val keys = runCatching { listKeys("$authorUid/$markerId/") }.getOrDefault(emptyList())
        var deleted = 0
        for (key in keys) {
            if (delete(key)) deleted++
        }
        return deleted
    }

    /**
     * GET объекта по публичному URL в локальный файл. Для публичного чтения подпись
     * не нужна, но OkHttp тот же, поэтому и таймауты единые.
     */
    suspend fun download(url: String, dest: File): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.e(TAG, "download $url: HTTP ${resp.code} ${resp.message}")
                        false
                    } else {
                        dest.parentFile?.mkdirs()
                        dest.outputStream().use { out ->
                            resp.body?.byteStream()?.copyTo(out) ?: return@use false
                        }
                        Log.d(TAG, "download ${dest.absolutePath}: OK")
                        true
                    }
                }
            } catch (e: IOException) {
                Log.e(TAG, "download $url: сеть", e)
                false
            }
        }
    }

    private suspend fun listKeys(prefix: String): List<String> {
        val query = "list-type=2&prefix=${URLEncoder.encode(prefix, "UTF-8")}"
        val request = signedRequest("GET", "/$bucket?$query", ByteArray(0), null)
        return try {
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.e(TAG, "list $prefix: HTTP ${resp.code} ${resp.message}")
                    emptyList()
                } else {
                    val xml = resp.body?.string().orEmpty()
                    Regex("<Key>(.*?)</Key>").findAll(xml).map { it.groupValues[1] }.toList()
                }
            }
        } catch (e: IOException) {
            Log.e(TAG, "list $prefix: сеть", e)
            emptyList()
        }
    }

    private fun execute(request: Request, what: String): Boolean {
        return try {
            http.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    Log.d(TAG, "$what: OK")
                    true
                } else {
                    val err = resp.body?.string()?.take(300).orEmpty()
                    Log.e(TAG, "$what: HTTP ${resp.code} ${resp.message} $err")
                    false
                }
            }
        } catch (e: IOException) {
            Log.e(TAG, "$what: сеть", e)
            false
        }
    }

    // ── AWS Signature V4 ──────────────────────────────────────────────────────

    /** Собирает подписанный запрос: canonical request → string-to-sign → ключ → подпись. */
    private fun signedRequest(
        method: String,
        pathWithQuery: String,
        payload: ByteArray,
        contentType: String?,
    ): Request {
        val now = Date()
        val amzDate = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(now)
        val dateStamp = amzDate.substring(0, 8)
        val payloadHash = sha256Hex(payload)

        // Канонические заголовки: host и x-amz-* обязательны; content-type — если есть.
        val headers = sortedMapOf(
            "x-amz-content-sha256" to payloadHash,
            "x-amz-date" to amzDate,
        )
        if (contentType != null) headers["content-type"] = contentType
        headers["host"] = HOST
        val signedHeaders = headers.keys.joinToString(";")
        val canonicalHeaders = headers.entries.joinToString("") { "${it.key}:${it.value.trim()}\n" }

        val queryIndex = pathWithQuery.indexOf('?')
        val uri = if (queryIndex >= 0) pathWithQuery.substring(0, queryIndex) else pathWithQuery
        val query = if (queryIndex >= 0) pathWithQuery.substring(queryIndex + 1) else ""

        val canonicalRequest = buildString {
            append(method).append('\n')
            append(uri).append('\n')
            append(query).append('\n')
            append(canonicalHeaders).append('\n')
            append(signedHeaders).append('\n')
            append(payloadHash)
        }
        val stringToSign = buildString {
            append("AWS4-HMAC-SHA256\n")
            append(amzDate).append('\n')
            append("$dateStamp/$REGION/$SERVICE/aws4_request\n")
            append(sha256Hex(canonicalRequest.toByteArray(Charsets.UTF_8)))
        }
        // Ключ подписи: HMAC(HMAC(HMAC(HMAC("AWS4"+secret, дата), регион), сервис), "aws4_request").
        // ВАЖНО: все 4 раунда — только derivation; сама подпись = HMAC(ключ, stringToSign).
        // Раньше stringToSign передавался 4-м раундом цепочки (без "aws4_request") —
        // Яндекс отвечал 403 SignatureDoesNotMatch (воспроизведено и подтверждено живым PUT).
        val derivedKey = hmacSha256(
            hmacSha256(
                hmacSha256(
                    hmacSha256(
                        ("AWS4" + BuildConfig.YS3_SECRET_ACCESS_KEY).toByteArray(Charsets.UTF_8),
                        dateStamp,
                    ),
                    REGION,
                ),
                SERVICE,
            ),
            "aws4_request",
        )
        val signature = hmacSha256(derivedKey, stringToSign).joinToString("") { "%02x".format(it) }

        val builder = Request.Builder()
            .url("$ENDPOINT$pathWithQuery")
            .header("x-amz-date", amzDate)
            .header("x-amz-content-sha256", payloadHash)
            .header(
                "Authorization",
                "AWS4-HMAC-SHA256 Credential=${BuildConfig.YS3_ACCESS_KEY_ID}/$dateStamp/$REGION/$SERVICE/aws4_request, " +
                        "SignedHeaders=$signedHeaders, Signature=$signature",
            )
        return when (method) {
            "PUT" -> builder.put(payload.toRequestBody(contentType?.toMediaType()))
            "DELETE" -> builder.delete()
            else -> builder.get()
        }.build()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun hmacSha256(key: ByteArray, data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }
}

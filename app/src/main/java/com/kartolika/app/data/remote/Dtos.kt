package com.kartolika.app.data.remote

import com.kartolika.app.data.local.entity.MapEntity
import com.kartolika.app.data.local.entity.MarkerEntity
import com.kartolika.app.domain.model.MapMarkerModel
import com.kartolika.app.domain.model.MapModel
import com.kartolika.app.domain.model.MarkerPhoto
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.serialization.encodeToString

// Контракт синхронизации

object SyncTables {
    const val MAPS = "maps"
    const val MARKERS = "markers"
}

object SyncOps {
    const val UPSERT = "UPSERT"
    const val DELETE = "DELETE"
}

/** Общая конфигурация сериализации для очереди и сети. */
val supabaseJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

// Времена: Supabase отдаёт/принимает timestamptz как ISO-8601 строки

fun Long.toIsoTimestamp(): String = Instant.ofEpochMilli(this).toString()

fun String.toEpochMillis(): Long = OffsetDateTime.parse(this).toInstant().toEpochMilli()

fun String?.toJsonElementOrNull(): JsonElement? =
    runCatching { this?.let { supabaseJson.parseToJsonElement(it) } }.getOrNull()

// DTO таблицы maps

@kotlinx.serialization.Serializable
data class MapDto(
    @SerialName("id") val id: String,
    @SerialName("owner") val owner: String,
    @SerialName("title") val title: String,
    @SerialName("template") val template: String,
    @SerialName("color") val color: String? = null,
    @SerialName("icon") val icon: String? = null,
    @SerialName("share_code") val shareCode: String? = null,
    @SerialName("is_published") val isPublished: Boolean = false,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

// DTO таблицы markers

@kotlinx.serialization.Serializable
data class MarkerDto(
    @SerialName("id") val id: String,
    @SerialName("map_id") val mapId: String,
    @SerialName("author") val author: String,
    @SerialName("lat") val lat: Double,
    @SerialName("lng") val lng: Double,
    @SerialName("category") val category: String? = null,
    /** jsonb: на принимающей стороне — произвольный JSON. */
    @SerialName("payload") val payload: JsonElement? = null,
    @SerialName("photo_path") val photoPath: String? = null,
    @SerialName("photo_width") val photoWidth: Int? = null,
    @SerialName("photo_height") val photoHeight: Int? = null,
    @SerialName("client_updated_at") val clientUpdatedAt: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

/**
 * JSON-представление одного фото метки (хранится массивом в колонке photo_path).
 * path/thumb_path — локальные файлы (в Supabase — null), remote_path/remote_thumb_path —
 * пути объектов в Supabase Storage (локально — null до первой отправки).
 */
@kotlinx.serialization.Serializable
data class PhotoRef(
    @SerialName("path") val path: String? = null,
    @SerialName("thumb_path") val thumbPath: String? = null,
    @SerialName("remote_path") val remotePath: String? = null,
    @SerialName("remote_thumb_path") val remoteThumbPath: String? = null,
    @SerialName("width") val width: Int? = null,
    @SerialName("height") val height: Int? = null,
)

fun String?.toPhotoRefs(): List<PhotoRef> =
    if (this == null) emptyList()
    else runCatching { supabaseJson.decodeFromString<List<PhotoRef>>(this) }.getOrDefault(emptyList())

fun MarkerPhoto.toPhotoRef(): PhotoRef = PhotoRef(
    path = path,
    thumbPath = thumbPath,
    remotePath = remotePath,
    remoteThumbPath = remoteThumbPath,
    width = width.takeIf { it > 0 },
    height = height.takeIf { it > 0 },
)

fun List<PhotoRef>.toPhotoPathJson(): String? {
    if (isEmpty()) return null
    return supabaseJson.encodeToString(this)
}

/** JSON для колонки photo_path из доменной модели (список MarkerPhoto). */
private fun List<MarkerPhoto>.toPhotosJson(): String? =
    if (isEmpty()) null
    else supabaseJson.encodeToString(map { it.toPhotoRef() })

// Мапперы: Entity <-> Domain <-> DTO

fun MapEntity.toDomain(): MapModel = MapModel(
    id = id,
    owner = owner,
    title = title,
    template = template,
    color = color,
    icon = icon,
    shareCode = shareCode,
    isPublished = isPublished,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MapModel.toEntity(): MapEntity = MapEntity(
    id = id,
    owner = owner,
    title = title,
    template = template,
    color = color,
    icon = icon,
    shareCode = shareCode,
    isPublished = isPublished,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MapModel.toDto(): MapDto = MapDto(
    id = id,
    owner = owner,
    title = title,
    template = template,
    color = color,
    icon = icon,
    shareCode = shareCode,
    isPublished = isPublished,
    createdAt = createdAt.toIsoTimestamp(),
    updatedAt = updatedAt.toIsoTimestamp(),
)

fun MapDto.toEntity(): MapEntity = MapEntity(
    id = id,
    owner = owner,
    title = title,
    template = template,
    color = color,
    icon = icon,
    shareCode = shareCode,
    isPublished = isPublished,
    createdAt = createdAt.toEpochMillis(),
    updatedAt = updatedAt.toEpochMillis(),
)

fun MarkerEntity.toDomain(): MapMarkerModel = MapMarkerModel(
    id = id,
    mapId = mapId,
    author = author,
    lat = lat,
    lng = lng,
    category = category,
    payload = payload,
    photos = photoPath.toPhotoRefs().map { ref ->
        MarkerPhoto(
            path = ref.path,
            thumbPath = ref.thumbPath,
            remotePath = ref.remotePath,
            remoteThumbPath = ref.remoteThumbPath,
            width = ref.width ?: 0,
            height = ref.height ?: 0,
        )
    },
    photoPath = photoPath,
    photoWidth = photoWidth,
    photoHeight = photoHeight,
    clientUpdatedAt = clientUpdatedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MapMarkerModel.toEntity(): MarkerEntity = MarkerEntity(
    id = id,
    mapId = mapId,
    author = author,
    lat = lat,
    lng = lng,
    category = category,
    payload = payload,
    photoPath = photos.toPhotosJson(),
    photoWidth = null,
    photoHeight = null,
    clientUpdatedAt = clientUpdatedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MapMarkerModel.toDto(): MarkerDto = MarkerDto(
    id = id,
    mapId = mapId,
    author = author,
    lat = lat,
    lng = lng,
    category = category,
    payload = payload.toJsonElementOrNull(),
    photoPath = photos.toPhotosJson(),
    photoWidth = null,
    photoHeight = null,
    clientUpdatedAt = clientUpdatedAt.toIsoTimestamp(),
    createdAt = createdAt.toIsoTimestamp(),
    updatedAt = updatedAt.toIsoTimestamp(),
)

fun MarkerDto.toEntity(): MarkerEntity = MarkerEntity(
    id = id,
    mapId = mapId,
    author = author,
    lat = lat,
    lng = lng,
    category = category,
    payload = payload?.toString(),
    photoPath = photoPath,
    photoWidth = photoWidth,
    photoHeight = photoHeight,
    clientUpdatedAt = clientUpdatedAt.toEpochMillis(),
    createdAt = createdAt.toEpochMillis(),
    updatedAt = updatedAt.toEpochMillis(),
)
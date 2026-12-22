package com.kartolika.app.domain.model

/**
 * Метка на карте. Соответствует таблице markers в Supabase.
 * payload — произвольное содержимое метки в виде JSON-строки
 */
data class MapMarkerModel(
    val id: String,
    val mapId: String,
    val author: String,
    val lat: Double,
    val lng: Double,
    val category: String? = null,
    val payload: String? = null,
    /**
     * До 5 фото. Пока локально: полный файл + миниатюра в filesDir;
     * после подключения Supabase Storage path заменится на storage-ссылку.
     */
    val photos: List<MarkerPhoto> = emptyList(),
    /**
     * Устаревшие одиночные поля схемы; сейчас в photo_path храним JSON-массив
     * MarkerPhoto (см. PhotoRef в data/remote/Dtos.kt). Оставлены для совместимости БД.
     */
    val photoPath: String? = null,
    val photoWidth: Int? = null,
    val photoHeight: Int? = null,
    val clientUpdatedAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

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
    val photoPath: String? = null,
    val photoWidth: Int? = null,
    val photoHeight: Int? = null,
    val clientUpdatedAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

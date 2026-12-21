package com.kartolika.app.domain.model

/**
 * Карта (список пользователя). Соответствует таблице maps в Supabase.
 * Времена хранятся как epoch millis.
 */
data class MapModel(
    val id: String,
    val owner: String,
    val title: String,
    val template: String,
    val color: String? = null,
    val icon: String? = null,
    val shareCode: String? = null,
    val isPublished: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

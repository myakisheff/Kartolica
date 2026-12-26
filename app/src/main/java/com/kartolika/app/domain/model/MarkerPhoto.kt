package com.kartolika.app.domain.model

/**
 * Фото метки. path/thumbPath — локальные файлы (могут быть null у метки,
 * подтянутой с другого устройства до загрузки файлов). remotePath/remoteThumbPath —
 * пути в Supabase Storage (заполняются при push).
 */
data class MarkerPhoto(
    val path: String? = null,
    val thumbPath: String? = null,
    val remotePath: String? = null,
    val remoteThumbPath: String? = null,
    val width: Int = 0,
    val height: Int = 0,
)

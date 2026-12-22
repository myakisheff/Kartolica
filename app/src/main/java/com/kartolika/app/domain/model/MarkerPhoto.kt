package com.kartolika.app.domain.model

data class MarkerPhoto(
    val path: String,
    val thumbPath: String? = null,
    val width: Int = 0,
    val height: Int = 0,
)

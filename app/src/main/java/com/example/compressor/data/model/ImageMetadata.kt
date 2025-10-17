package com.example.compressor.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ImageMetadata(
    val filename: String,
    val mimeType: String,
    val byteCount: Int
)
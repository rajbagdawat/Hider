package com.example.compressor.domain.repository

import android.net.Uri
import kotlinx.coroutines.flow.Flow

interface SteganographyRepository {
    fun encode(imageUris: List<Uri>, outputUri: Uri): Flow<Float>
    fun decode(videoUri: Uri): Flow<Float>
}
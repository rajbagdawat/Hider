package com.example.compressor.domain.usecase

import android.net.Uri
import com.example.compressor.domain.repository.SteganographyRepository
import javax.inject.Inject

class EncodeImagesUseCase @Inject constructor(
    private val repository: SteganographyRepository
) {
    operator fun invoke(imageUris: List<Uri>, outputUri: Uri) = repository.encode(imageUris, outputUri)
}
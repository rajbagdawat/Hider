package com.example.compressor.domain.usecase

import android.net.Uri
import com.example.compressor.domain.repository.SteganographyRepository
import javax.inject.Inject

class DecodeVideoUseCase @Inject constructor(
    private val repository: SteganographyRepository
) {
    operator fun invoke(videoUri: Uri) = repository.decode(videoUri)
}
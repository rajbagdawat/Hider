package com.example.compressor.data.repository

import android.net.Uri
import com.example.compressor.data.local.VideoSteganographyDecoder
import com.example.compressor.data.local.VideoSteganographyEncoder
import com.example.compressor.domain.repository.SteganographyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton


@Singleton
class SteganographyRepositoryImpl @Inject constructor(
    private val encoder: VideoSteganographyEncoder,
    private val decoder: VideoSteganographyDecoder
) : SteganographyRepository {

    override fun encode(imageUris: List<Uri>, outputUri: Uri): Flow<Float> = callbackFlow {
        try {
            encoder.encode(imageUris, outputUri) { progress ->
                trySend(progress)
            }
        } catch (e: Exception) {
            close(e)
        } finally {
            trySendBlocking(1.0f)
            channel.close()
        }
        awaitClose {}
    }.flowOn(Dispatchers.IO)

    override fun decode(videoUri: Uri): Flow<Float> = callbackFlow {
        try {
            decoder.decode(videoUri) { progress ->
                trySend(progress)
            }
        } catch (e: Exception) {
            close(e)
        } finally {
            trySendBlocking(1.0f)
            channel.close()
        }
        awaitClose { }
    }.flowOn(Dispatchers.IO)
}
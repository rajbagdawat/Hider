    package com.example.compressor.presentation

    import android.app.Application
    import android.net.Uri
    import androidx.compose.runtime.mutableStateOf
    import androidx.lifecycle.AndroidViewModel
    import androidx.lifecycle.viewModelScope
    import com.example.compressor.data.local.MediaStoreHelper
    import com.example.compressor.domain.usecase.DecodeVideoUseCase
    import com.example.compressor.domain.usecase.EncodeImagesUseCase
    import dagger.hilt.android.lifecycle.HiltViewModel
    import kotlinx.coroutines.flow.catch
    import kotlinx.coroutines.flow.launchIn
    import kotlinx.coroutines.flow.onCompletion
    import kotlinx.coroutines.flow.onEach
    import kotlinx.coroutines.flow.onStart
    import kotlinx.coroutines.launch
    import javax.inject.Inject

    @HiltViewModel
    class MainViewModel @Inject constructor(
        private val encodeImagesUseCase: EncodeImagesUseCase,
        private val decodeVideoUseCase: DecodeVideoUseCase,
        application: Application // Hilt can provide this automatically
    ) : AndroidViewModel(application) {

        val isProcessing = mutableStateOf(false)
        val statusMessage = mutableStateOf("")
        val selectedImageUris = mutableStateOf<List<Uri>>(emptyList())
        val selectedVideoUri = mutableStateOf<Uri?>(null)

        fun onImagesSelected(uris: List<Uri>) {
            selectedImageUris.value = uris
            statusMessage.value =
                if (uris.isNotEmpty()) "${uris.size} images selected." else "No images selected."
            selectedVideoUri.value = null
        }

        fun onVideoSelected(uri: Uri?) {
            selectedVideoUri.value = uri
            statusMessage.value =
                if (uri != null) "Video selected for decoding." else "No video selected."
            selectedImageUris.value = emptyList()
        }

        fun runEncoding() {
            if (isProcessing.value) return
            val images = selectedImageUris.value
            if (images.isEmpty()) {
                statusMessage.value = "Error: Please select at least one image."
                return
            }
            isProcessing.value = true
            statusMessage.value = "Preparing to encode..."

            val outputUri = MediaStoreHelper.createVideoUri(
                getApplication(),
                "encoded_video_${System.currentTimeMillis()}.mp4"
            )
            if (outputUri == null) {
                statusMessage.value = "Error: Could not create output video file."
                isProcessing.value = false
                return
            }
            if (outputUri == null) {
                statusMessage.value = "Error: Could not create output video file."
                isProcessing.value = false // Reset state on failure
                return
            }

            encodeImagesUseCase(images, outputUri)
                .onEach { progress ->
                    statusMessage.value = "Encoding... ${(progress * 100).toInt()}%"
                }
                .catch { e ->
                    statusMessage.value = "Error: ${e.message}"
                    e.printStackTrace()
                }
                .onCompletion {
                    if (it == null) {
                        statusMessage.value = "Success! Video saved to Movies folder."
                        selectedImageUris.value = emptyList()
                    }
                    isProcessing.value = false
                }
                .launchIn(viewModelScope)
        }
        fun runDecoding() {
            if (isProcessing.value) return
            val video = selectedVideoUri.value
            if (video == null) {
                statusMessage.value = "Error: Please select a video to decode."
                return
            }
            isProcessing.value = true
            statusMessage.value = "Decoding started..."

            decodeVideoUseCase(video)
                .onEach { progress ->
                    statusMessage.value = "Decoding... ${(progress * 100).toInt()}%"
                }
                .catch { e ->
                    statusMessage.value = "Error: ${e.message}"
                    e.printStackTrace()
                }
                .onCompletion {
                    if (it == null) {
                        statusMessage.value = "Success! Images restored to Pictures folder."
                        selectedVideoUri.value = null
                    }
                    isProcessing.value = false
                }
                .launchIn(viewModelScope)
        }

    }
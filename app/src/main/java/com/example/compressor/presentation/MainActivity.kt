package com.example.compressor.presentation

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.compressor.data.local.NativeStegoLib
import com.example.compressor.ui.theme.CompressorTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // Enable drawing behind system bars
//        NativeStegoLib.load()
        setContent {
            CompressorTheme {
                // Permission handling
                val permissionsToRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                } else {
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                    onResult = { /* You can handle permission results here if needed */ }
                )
                LaunchedEffect(Unit) {
                    val allGranted = permissionsToRequest.all {
                        ContextCompat.checkSelfPermission(this@MainActivity, it) == PackageManager.PERMISSION_GRANTED
                    }
                    if (!allGranted) {
                        permissionLauncher.launch(permissionsToRequest)
                    }
                }

                // File pickers
                val imagePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickMultipleVisualMedia(),
                    onResult = { uris -> viewModel.onImagesSelected(uris) }
                )
                val videoPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent(),
                    onResult = { uri -> viewModel.onVideoSelected(uri) }
                )

                MainScreen(
                    viewModel = viewModel,
                    onSelectImages = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onSelectVideo = { videoPicker.launch("video/*") }
                )
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onSelectImages: () -> Unit,
    onSelectVideo: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hider") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { innerPadding -> // Use the padding provided by Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding) // Apply the padding here
                .padding(16.dp), // Then apply our own content padding
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Status Section
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (viewModel.isProcessing.value) {
                    CircularProgressIndicator()
                }
                Text(
                    text = viewModel.statusMessage.value.ifEmpty { "Select images to encode or a video to decode." },
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
            }

            // --- Encoder Section ---
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Encoder", style = MaterialTheme.typography.titleLarge)
                    Text("Hides images inside a new video file.")
                    Button(onClick = onSelectImages, enabled = !viewModel.isProcessing.value) {
                        Text("1. Select Images")
                    }
                    if (viewModel.selectedImageUris.value.isNotEmpty()) {
                        Text("${viewModel.selectedImageUris.value.size} image(s) ready.")
                    }
                    Button(
                        onClick = { viewModel.runEncoding() },
                        enabled = !viewModel.isProcessing.value && viewModel.selectedImageUris.value.isNotEmpty()
                    ) {
                        Text("2. Encode Images to Video")
                    }
                }
            }

            // --- Decoder Section ---
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Decoder", style = MaterialTheme.typography.titleLarge)
                    Text("Restores hidden images from a video file.")
                    Button(onClick = onSelectVideo, enabled = !viewModel.isProcessing.value) {
                        Text("1. Select Video")
                    }
                    if (viewModel.selectedVideoUri.value != null) {
                        Text("Video ready to be decoded.")
                    }
                    Button(
                        onClick = { viewModel.runDecoding() },
                        enabled = !viewModel.isProcessing.value && viewModel.selectedVideoUri.value != null
                    ) {
                        Text("2. Decode Video to Images")
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    CompressorTheme {
//        MainScreen(
//            viewModel = MainViewModel(Application()),
//            onSelectImages = {},
//            onSelectVideo = {}
//        )
    }
}
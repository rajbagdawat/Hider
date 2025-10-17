package com.example.compressor.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.compressor.data.model.ImageMetadata
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
// --- NEW/REQUIRED IMPORTS FOR OPENCV AND NATIVE LIBRARY ---
import com.example.compressor.data.local.NativeStegoLib
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import kotlin.math.min

class VideoSteganographyDecoder(private val context: Context) {

    private val LOG_TAG = "StegoDecoder"

    // Get constants from the Encoder to ensure they are always in sync
    private val BLOCK_SIZE = VideoSteganographyEncoder.BLOCK_SIZE
    private val BLOCKS_WIDE = VideoSteganographyEncoder.BLOCKS_WIDE
    private val BITS_PER_FRAME = VideoSteganographyEncoder.BITS_PER_FRAME
    private val BYTES_PER_FRAME = VideoSteganographyEncoder.BYTES_PER_FRAME
    private val MAGIC_BYTES = VideoSteganographyEncoder.MAGIC_BYTES

    fun decode(videoUri: Uri, onProgress: (Float) -> Unit) {
        val retriever = MediaMetadataRetriever()
        try {
            context.contentResolver.openFileDescriptor(videoUri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
            }

            Log.d(LOG_TAG, "--- DECODING PROCESS STARTED ---")
            onProgress(0.0f)

            // This high-level call remains the same, but its internal implementation is now native.
            val fullData = extractPayloadFromFrames(retriever, onProgress)
            if (fullData.isEmpty()) {
                throw Exception("Failed to extract any data from the video frames.")
            }
            Log.i(LOG_TAG, "Extracted a total of ${fullData.size} raw bytes from video.")
            onProgress(0.85f)

            parseAndSaveImages(fullData)

            onProgress(1.0f)
            Log.i(LOG_TAG, "--- DECODING PROCESS SUCCEEDED ---")

        } catch (e: Exception) {
            Log.e(LOG_TAG, "--- DECODING PROCESS FAILED ---", e)
            throw Exception("Decoding failed: ${e.message}", e)
        } finally {
            retriever.release()
        }
    }

    private fun extractPayloadFromFrames(retriever: MediaMetadataRetriever, onProgress: (Float) -> Unit): ByteArray {
        val frameCountStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
        val frameCount = frameCountStr?.toIntOrNull() ?: 0

        if (frameCount == 0) {
            Log.e(LOG_TAG, "Video has 0 frames according to metadata.")
            return ByteArray(0)
        }
        Log.d(LOG_TAG, "Video has approximately $frameCount frames.")

        val fullDataBuffer = ByteArrayOutputStream()
        for (i in 0 until frameCount) {
            // Retrieve the bitmap for the current frame
            val bitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                // BEST METHOD: Reliable, frame-by-frame extraction
                retriever.getFrameAtIndex(i)
            } else {
                // FALLBACK METHOD: Less reliable, may skip frames
                val frameTimeUs = i * 1_000_000L / VideoSteganographyEncoder.VIDEO_FRAME_RATE
                retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }

            if (bitmap != null) {
                // Call the more robust block extraction function
                val recoveredChunk = extractDataFromBlocks(bitmap)
                fullDataBuffer.write(recoveredChunk)
                bitmap.recycle()
            } else {
                Log.w(LOG_TAG, "Could not retrieve frame at index $i. Stopping extraction. Data may be incomplete!")
                // Stop here because any further data will be out of order.
                break
            }
            onProgress(i.toFloat() / frameCount.toFloat() * 0.8f)
        }
        return fullDataBuffer.toByteArray()
    }

    private fun getAverageLuminanceFromCenterOfBlock(pixels: IntArray, width: Int, blockX: Int, blockY: Int): Int {
        val sampleAreaSize = BLOCK_SIZE / 2
        val startOffset = BLOCK_SIZE / 4

        var totalLuminance = 0L
        val numPixelsToSample = sampleAreaSize * sampleAreaSize

        val startX = blockX + startOffset
        val startY = blockY + startOffset
        val endX = startX + sampleAreaSize
        val endY = startY + sampleAreaSize


        for (y in startY until endY) {
            for (x in startX until endX) {
                val pixelColor = pixels[y * width + x]
                // Using a simple but effective luminance calculation
                totalLuminance += Color.red(pixelColor) + Color.green(pixelColor) + Color.blue(pixelColor)
            }
        }

        if (numPixelsToSample == 0) return 0
        return (totalLuminance / (numPixelsToSample * 3)).toInt()
    }


//    private fun extractDataFromBlocks(bitmap: Bitmap): ByteArray {
//        val outputStream = ByteArrayOutputStream(BYTES_PER_FRAME)
//        var currentByte = 0
//        var bitCount = 0
//
//        for (bitIndex in 0 until BITS_PER_FRAME) {
//            // Calculate the top-left corner of the current block
//            val blockX = (bitIndex % (VIDEO_WIDTH / BLOCK_SIZE)) * BLOCK_SIZE
//            val blockY = (bitIndex / (VIDEO_WIDTH / BLOCK_SIZE)) * BLOCK_SIZE
//
//            // Calculate the coordinates of the dead center of the block
//            val sampleX = blockX + BLOCK_SIZE / 2
//            val sampleY = blockY + BLOCK_SIZE / 2
//
//            // Get the color of that single, central pixel
//            val pixelColor = bitmap.getPixel(sampleX, sampleY)
//
//            // Determine the bit based on the color's brightness.
//            // Since white and black are grayscale, any channel (R, G, or B) works.
//            // We'll use Red as it's conventional.
//            val redValue = Color.red(pixelColor)
//
//            // If the pixel is light (whitish, >128), it's a 0. If dark (blackish, <128), it's a 1.
//            // This matches the encoder's logic: white for 0, black for 1.
//            val bit = if (redValue > 128) 0 else 1
//
//            currentByte = (currentByte shl 1) or bit
//            bitCount++
//
//            if (bitCount == 8) {
//                outputStream.write(currentByte)
//                currentByte = 0
//                bitCount = 0
//            }
//        }
//        return outputStream.toByteArray()
//    }

    /**
     * **NEW NATIVE IMPLEMENTATION**
     * Extracts data from a frame's Luma (brightness) channel using the native C++ library.
     * This is robust against video compression.
     */
    // In VideoSteganographyDecoder.kt

        private fun extractDataWithNativeLib(bitmap: Bitmap): ByteArray {
        // 1. Convert the input RGBA Bitmap to an OpenCV Mat.
        val rgbaMat = Mat()
        Utils.bitmapToMat(bitmap, rgbaMat)

        // 2. Split it into R, G, B, and A channels.
        val channels = ArrayList<Mat>()
        Core.split(rgbaMat, channels)
        rgbaMat.release() // clean up
        // R = channels[0], G = channels[1], B = channels[2], A = channels[3]
        val blueChannel = channels[2]

        // 3. Get the raw byte data from the Blue channel.
        val blueChannelBytes = ByteArray(blueChannel.total().toInt() * blueChannel.channels())
        blueChannel.get(0, 0, blueChannelBytes)

        // 4. Clean up all channel Mats now that we have the bytes.
        channels.forEach { it.release() }

        // 5. Define how many BITS to extract.
        val bitsToExtract = BYTES_PER_FRAME * 8

        // 6. Call the NATIVE function with the Blue channel data.
        return NativeStegoLib.extractDataFromLuma(
            lumaChannel = blueChannelBytes,
            width = bitmap.width,
            height = bitmap.height,
            bitsToExtract = bitsToExtract
        )
    }
    /**
     * --- OBSOLETE METHOD ---
     * This method is no longer used. It has been replaced by extractDataWithNativeLib.
     * It was sensitive to compression because it relied on pure black/white pixel values.
     * Kept here commented out for reference.
     */
    private fun extractDataFromBlocks(bitmap: Bitmap): ByteArray {

        val outputStream = ByteArrayOutputStream(BYTES_PER_FRAME)
        var currentByte = 0
        var bitCount = 0

        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)


        for (bitIndex in 0 until BITS_PER_FRAME) {
            val blockX = (bitIndex % BLOCKS_WIDE) * BLOCK_SIZE
            val blockY = (bitIndex / BLOCKS_WIDE) * BLOCK_SIZE

            val averageLuminance = getAverageLuminanceFromCenterOfBlock(pixels, bitmap.width, blockX, blockY)

            // If the average brightness is > 128 (closer to white), the bit is 1. Otherwise, it's 0.
            val bitValue = if (averageLuminance > 128) 1 else 0

            currentByte = (currentByte shl 1) or bitValue
            bitCount++

            if (bitCount == 8) {
                outputStream.write(currentByte)
                currentByte = 0
                bitCount = 0
            }
        }
        return outputStream.toByteArray()
    }

    private fun detectBitFromBlock(bitmap: Bitmap, blockX: Int, blockY: Int): Int {
        var blackCount = 0
        var totalSamples = 0

        // Sample multiple points in the center of the block to avoid edge artifacts
        val sampleOffset = BLOCK_SIZE / 4
        val sampleSize = BLOCK_SIZE / 2

        for (x in blockX + sampleOffset until min(blockX + BLOCK_SIZE - sampleOffset, bitmap.width)) {
            for (y in blockY + sampleOffset until min(blockY + BLOCK_SIZE - sampleOffset, bitmap.height)) {
                val pixel = bitmap.getPixel(x, y)
                val luminance = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3

                // Count pixels that are closer to black than white
                if (luminance < 128) {
                    blackCount++
                }
                totalSamples++
            }
        }

        // If more than 50% of samples are dark, consider it a '1' bit
        return if (totalSamples > 0 && blackCount > totalSamples / 2) 1 else 0
    }

    // --- Utility and Parsing Functions (These remain unchanged) ---

    private fun parseAndSaveImages(data: ByteArray) {
        val magicIndex = findMagicBytes(data)
        if (magicIndex == -1) {
            val rawDataHex = data.take(32).joinToString(" ") { "%02x".format(it) }
            Log.e(LOG_TAG, "Magic bytes not found!")
            Log.e(LOG_TAG, "Expected: ${MAGIC_BYTES.joinToString(" ") { "%02x".format(it) }}")
            Log.e(LOG_TAG, "Actual start: $rawDataHex")
            throw Exception("Magic bytes not found in extracted data.")
        }
        Log.d(LOG_TAG, "Found magic bytes at index $magicIndex")

        var currentIndex = magicIndex + MAGIC_BYTES.size

        // 1. Read Header Size
        if (currentIndex + 4 > data.size) throw Exception("Data stream too short to read header size.")
        val headerSizeBytes = data.sliceArray(currentIndex until currentIndex + 4)
        val headerSize = headerSizeBytes.toInt()
        currentIndex += 4
        if (headerSize <= 0 || headerSize > data.size) throw Exception("Invalid header size: $headerSize")
        Log.d(LOG_TAG, "Header size from video: $headerSize bytes")

        // 2. Read and Parse Header
        if (currentIndex + headerSize > data.size) throw Exception("Data stream too short to read header.")
        val headerBytes = data.sliceArray(currentIndex until currentIndex + headerSize)
        val rawHeaderString = String(headerBytes, Charsets.UTF_8)
        Log.d(LOG_TAG, "Decoding Raw Header String: $rawHeaderString")

        val metadataList = try {
            Json.decodeFromString<List<ImageMetadata>>(rawHeaderString)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "JSON parsing failed! The raw header string is likely corrupted.", e)
            throw Exception("Failed to parse JSON header. Data is corrupt.")
        }

        currentIndex += headerSize
        Log.i(LOG_TAG, "Successfully parsed header for ${metadataList.size} images.")

        // 3. Loop through metadata, extract each image's data, and save it.
        for (metadata in metadataList) {
            Log.d(LOG_TAG, "Extracting '${metadata.filename}' (${metadata.byteCount} bytes) with MIME type '${metadata.mimeType}'...")

            if (currentIndex + metadata.byteCount > data.size) {
                Log.e(LOG_TAG, "Data stream ended prematurely. Not enough data for ${metadata.filename}")
                throw Exception("Incomplete data stream for file: ${metadata.filename}")
            }

            val imageData = data.sliceArray(currentIndex until currentIndex + metadata.byteCount)
            MediaStoreHelper.saveImageToPictures(context, imageData, metadata.filename, metadata.mimeType)
            currentIndex += metadata.byteCount
        }
    }

    private fun ByteArray.toInt(): Int {
        if (this.size != 4) throw IllegalArgumentException("Byte array must be 4 bytes long to convert to Int.")
        return ByteBuffer.wrap(this).int
    }

    private fun findMagicBytes(data: ByteArray): Int {
        for (i in 0..(data.size - MAGIC_BYTES.size)) {
            if (data.sliceArray(i until i + MAGIC_BYTES.size).contentEquals(MAGIC_BYTES)) {
                return i
            }
        }
        return -1
    }
}
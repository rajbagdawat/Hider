package com.example.compressor.data.local

import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.compressor.data.model.ImageMetadata
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import java.io.FileDescriptor
import kotlin.math.min

class VideoSteganographyEncoder(private val context: Context) {

    // --- MediaCodec Configuration ---
    private lateinit var codec: MediaCodec
    private lateinit var muxer: MediaMuxer
    private lateinit var inputSurface: Surface
    private var videoTrackIndex: Int = -1
    private val paint = Paint()

    companion object {
        const val VIDEO_WIDTH = 1920
        const val VIDEO_HEIGHT = 1080
        const val VIDEO_MIME_TYPE = "video/avc"
        const val VIDEO_BIT_RATE = 25_000_000
        const val I_FRAME_INTERVAL = 1
        const val VIDEO_FRAME_RATE = 10
        const val BLOCK_SIZE = 8
        val BLOCKS_WIDE = VIDEO_WIDTH / BLOCK_SIZE // Now this works!
        val BLOCKS_HIGH = VIDEO_HEIGHT / BLOCK_SIZE // And this works too!
        val BITS_PER_FRAME = BLOCKS_WIDE * BLOCKS_HIGH
        val BYTES_PER_FRAME = BITS_PER_FRAME / 8

        val MAGIC_BYTES = byteArrayOf(
            0x13.toByte(), 0x37.toByte(), 0xBE.toByte(), 0xEF.toByte(),
            0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte()
        )
    }

    @Throws(IOException::class)
    fun encode(imageUris: List<Uri>, outputUri: Uri, onProgress: (Float) -> Unit) {
        val pfd = context.contentResolver.openFileDescriptor(outputUri, "w")
            ?: throw IOException("Failed to open file descriptor for $outputUri")

        try {
            setupMedia(pfd.fileDescriptor)
            val fullDataBlock = createFullPayload(imageUris)
            Log.i("Encoder", "Total payload size: ${fullDataBlock.size} bytes. Each frame holds $BYTES_PER_FRAME bytes.")
            onProgress(0.1f)

            encodePayload(fullDataBlock, onProgress)

            drainEncoder(true)
            Log.i("Encoder", "Encoding finished successfully.")
        } finally {
            cleanup()
            pfd.close()
        }
    }

    private fun encodePayload(data: ByteArray, onProgress: (Float) -> Unit) {
        val chunks = data.asSequence().chunked(BYTES_PER_FRAME).toList()
        val totalFramesToEncode = chunks.size
        Log.d("Encoder", "Payload requires $totalFramesToEncode frames.")

        for (frameIndex in 0 until totalFramesToEncode) {
            drainEncoder(false)
            val canvas = inputSurface.lockCanvas(null)
            try {
                val dataChunk = chunks[frameIndex].toByteArray()
                encodeFrameWithBlocks(canvas, dataChunk)
            } finally {
                inputSurface.unlockCanvasAndPost(canvas)
            }
            val progress = 0.1f + ((frameIndex + 1).toFloat() / totalFramesToEncode.toFloat() * 0.9f)
            onProgress(progress.coerceAtMost(1.0f))
        }
    }

    private fun encodeFrameWithBlocks(canvas: Canvas, dataChunk: ByteArray) {
        var bitIndex = 0
        canvas.drawColor(Color.BLACK)
        for (byte in dataChunk) {
            // 3. Iterate through each bit in the byte (MSB to LSB)
            for (bitPosition in 7 downTo 0) {
                if (bitIndex >= BITS_PER_FRAME) {
                    Log.w("Encoder", "Ran out of blocks in frame for data chunk.")
                    break
                }

                // 4. Check if the bit is 1
                val bitValue = (byte.toInt() shr bitPosition) and 1
                if (bitValue == 1) {
                    // 5. Calculate this bit's block coordinates
                    val blockX = (bitIndex % BLOCKS_WIDE) * BLOCK_SIZE
                    val blockY = (bitIndex / BLOCKS_WIDE) * BLOCK_SIZE

                    // 6. Set paint to white (representing '1' bit)
                    paint.color = Color.WHITE

                    // 7. Draw the white block
                    canvas.drawRect(
                        blockX.toFloat(),
                        blockY.toFloat(),
                        (blockX + BLOCK_SIZE).toFloat(),
                        (blockY + BLOCK_SIZE).toFloat(),
                        paint
                    )
                }
                // (If bitValue is 0, we do nothing, leaving the black background)
                bitIndex++
            }
            if (bitIndex >= BITS_PER_FRAME) break
        }
        // Any remaining blocks on the frame are already black, representing '0'
    }

//    /**
//     * **THE ONLY FRAME ENCODER**
//     * Encodes data by modifying the Blue channel of a noisy image via the native C++ library.
//     */
//    private fun encodeFrameWithNativeLib(canvas: Canvas, dataChunk: ByteArray) {
//        // 1. Create a noisy RGBA Mat.
//        val rgbaMat = Mat(VIDEO_HEIGHT, VIDEO_WIDTH, CvType.CV_8UC4)
//        Core.randu(rgbaMat, 0.0, 255.0)
//
//        // 2. Split it into R, G, B, and A channels.
//        val channels = ArrayList<Mat>()
//        Core.split(rgbaMat, channels)
//        val blueChannel = channels[2] // Blue is the 3rd channel in RGBA
//
//        // 3. Get the raw byte data from the Blue channel.
//        val blueChannelBytes = ByteArray(blueChannel.total().toInt() * blueChannel.channels())
//        blueChannel.get(0, 0, blueChannelBytes)
//
//        // 4. Call the NATIVE function to embed data.
//        NativeStegoLib.embedDataInLuma(blueChannelBytes, VIDEO_WIDTH, VIDEO_HEIGHT, dataChunk)
//
//        // 5. Put the modified bytes back into the Blue channel Mat.
//        blueChannel.put(0, 0, blueChannelBytes)
//
//        // 6. Merge channels back into a single RGBA Mat.
//        Core.merge(channels, rgbaMat)
//
//        // 7. Clean up the individual channel Mats.
//        channels.forEach { it.release() }
//
//        // 8. Convert the final RGBA Mat back to a Bitmap.
//        val finalBitmap = Bitmap.createBitmap(VIDEO_WIDTH, VIDEO_HEIGHT, Bitmap.Config.ARGB_8888)
//        Utils.matToBitmap(rgbaMat, finalBitmap)
//        rgbaMat.release()
//
//        // 9. Draw the bitmap onto the encoder's surface.
//        canvas.drawBitmap(finalBitmap, 0f, 0f, null)
//        finalBitmap.recycle()
//    }

    //
    // --- THE OBSOLETE encodeFrameWithBlocks() FUNCTION HAS BEEN DELETED ---
    //

    private fun createFullPayload(imageUris: List<Uri>): ByteArray {
        val metadataList = mutableListOf<ImageMetadata>()
        val allImageData = ByteArrayOutputStream()

        imageUris.forEach { uri ->
            val filename = getFileNameFromUri(uri)
            val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
            val imageData = readBytesFromUri(uri)
            metadataList.add(ImageMetadata(filename, mimeType, imageData.size))
            allImageData.write(imageData)
        }

        val headerJson = Json.encodeToString(metadataList)
        val headerBytes = headerJson.toByteArray(Charsets.UTF_8)
        val headerSizeBytes = headerBytes.size.toByteArray()

        val payload = ByteArrayOutputStream()
        payload.write(MAGIC_BYTES)
        payload.write(headerSizeBytes)
        payload.write(headerBytes)
        payload.write(allImageData.toByteArray())
        return payload.toByteArray()
    }

    // --- Boilerplate MediaCodec and Utility functions (unchanged) ---

    private fun setupMedia(fileDescriptor: FileDescriptor) {
        val format = MediaFormat.createVideoFormat(VIDEO_MIME_TYPE, VIDEO_WIDTH, VIDEO_HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BIT_RATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FRAME_RATE)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
        }
        codec = MediaCodec.createEncoderByType(VIDEO_MIME_TYPE)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = codec.createInputSurface()
        codec.start()
        muxer = MediaMuxer(fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        videoTrackIndex = -1
    }

    private fun drainEncoder(endOfStream: Boolean) {
        val bufferInfo = MediaCodec.BufferInfo()
        if (endOfStream) {
            codec.signalEndOfInputStream()
        }
        while (true) {
            val encoderStatus = codec.dequeueOutputBuffer(bufferInfo, 10000L)
            when {
                encoderStatus == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                encoderStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (videoTrackIndex >= 0) throw RuntimeException("Format changed twice")
                    videoTrackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                }
                encoderStatus < 0 -> {}
                else -> {
                    val encodedData: ByteBuffer = codec.getOutputBuffer(encoderStatus)
                        ?: throw RuntimeException("encoderOutputBuffer $encoderStatus was null")
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size != 0) {
                        if (videoTrackIndex < 0) throw RuntimeException("Muxer not started")
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                    }
                    codec.releaseOutputBuffer(encoderStatus, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    private fun cleanup() {
        try { codec.stop(); codec.release() } catch (e: Exception) { e.printStackTrace() }
        try { muxer.stop(); muxer.release() } catch (e: Exception) { e.printStackTrace() }
    }

    private fun Int.toByteArray(): ByteArray = ByteBuffer.allocate(4).putInt(this).array()

    private fun readBytesFromUri(uri: Uri): ByteArray {
        return context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("Could not read bytes from uri: $uri")
    }

    private fun getFileNameFromUri(uri: Uri): String {
        var fileName: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val displayNameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (displayNameIndex != -1) {
                        fileName = cursor.getString(displayNameIndex)
                    }
                }
            }
        }
        if (fileName == null) {
            fileName = uri.path
            val cut = fileName?.lastIndexOf('/')
            if (cut != null && cut != -1) {
                fileName = fileName?.substring(cut + 1)
            }
        }
        if (fileName.isNullOrBlank()) {
            fileName = "image_${System.currentTimeMillis()}.jpg"
        }
        return fileName!!.replace(Regex("[\\\\/:*?\"<>|]"), "_")
    }
}
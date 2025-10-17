package com.example.compressor.data.local

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.compressor.data.local.MediaStoreHelper.getMimeTypeFromFilename
import java.io.IOException

object MediaStoreHelper {

    /**
     * Saves a byte array as an image to the device's public "Pictures" directory.
     *
     * @param context The application context.
     * @param data The raw byte data of the image.
     * @param filename The desired filename for the image (e.g., "restored_image.jpg").
     * @return The Uri of the newly saved image, or null if saving failed.
     */
    fun saveImageToPictures(context: Context, imageData: ByteArray, filename: String, mimeType: String) {
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType) // Use the correct MIME type
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)

        if (uri == null) {
            Log.e("MediaStoreHelper", "Failed to create new MediaStore record.")
            return
        }

        try {
            resolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(imageData)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
            Log.i("MediaStoreHelper", "Successfully saved image to $uri")
        } catch (e: Exception) {
            Log.e("MediaStoreHelper", "Failed to save image", e)
            // If something went wrong, delete the incomplete entry
            resolver.delete(uri, null, null)
        }
    }

    /**
     * Creates a new video file entry in the device's public "Movies" directory.
     * This provides a Uri to which the encoder can write the video data.
     *
     * @param context The application context.
     * @param filename The desired filename for the video (e.g., "encoded_video.mp4").
     * @return The Uri for the new video file, or null if creation failed.
     */
    fun createVideoUri(context: Context, filename: String): Uri? {
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES)
            }
        }
        return context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
    }

    private fun getMimeTypeFromFilename(filename: String): String {
        return when (filename.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            else -> "application/octet-stream" // A generic fallback
        }
    }
}
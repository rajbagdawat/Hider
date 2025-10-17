package com.example.compressor.data.local

import android.util.Log
import org.opencv.android.OpenCVLoader

object NativeStegoLib {

    // A flag to ensure we only try to load the library once.
    private var isLoaded = false
    private val TAG = "NativeStegoLib"

    fun load() {
        if (!isLoaded) {
            if (OpenCVLoader.initDebug()) {
                Log.d(TAG,"OpenCV loaded successfully")
                System.loadLibrary("steganography_native")
                Log.d(TAG,"Native steganography library loaded.")
                isLoaded = true
            } else {
                Log.d(TAG,"FATAL: Unable to load OpenCV!")
            }
        }
    }

    /**
     * Modifies a frame's luma channel in-place to embed payload data.
     *
     * @param lumaChannel A flat ByteArray of the 8-bit single-channel luma data.
     * @param width The width of the frame.
     * @param height The height of the frame.
     * @param payload The data to embed.
     * @return The number of BITS successfully embedded into the frame.
     */
    external fun embedDataInLuma(lumaChannel: ByteArray, width: Int, height: Int, payload: ByteArray): Int

    /**
     * Extracts payload data from a frame's luma channel.
     *
     * @param lumaChannel A flat ByteArray of the 8-bit single-channel luma data.
     * @param width The width of the frame.
     * @param height The height of the frame.
     * @param bitsToExtract The exact number of bits to attempt to recover.
     * @return The recovered data as a ByteArray.
     */
    external fun extractDataFromLuma(lumaChannel: ByteArray, width: Int, height: Int, bitsToExtract: Int): ByteArray
}
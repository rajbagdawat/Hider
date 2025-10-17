#include <jni.h>
#include <vector>
#include <cmath>
#include <opencv2/opencv.hpp>
#include <android/log.h>

#define LOG_TAG "NativeStegoLib"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

// --- Configuration ---
const int BLOCK_SIZE = 8;
const cv::Point p1(1, 2);
const float QUANTIZATION_STEP = 32.0f;

// --- embedBit and extractBit functions are correct, leave them as they are ---

void embedBit(cv::Mat& block, int bit) {
    cv::Mat dctBlock;
    cv::dct(block, dctBlock);
    float& coeff = dctBlock.at<float>(p1);
    float bin_index = floor(coeff / QUANTIZATION_STEP);
    if ((static_cast<int>(bin_index) % 2) != bit) {
        bin_index += 1;
    }
    coeff = (bin_index + 0.5f) * QUANTIZATION_STEP;
    cv::idct(dctBlock, block);
}

int extractBit(const cv::Mat& block) {
    cv::Mat dctBlock;
    cv::dct(block, dctBlock);
    float coeff = dctBlock.at<float>(p1);
    int bin_index = static_cast<int>(floor(coeff / QUANTIZATION_STEP));
    return bin_index % 2;
}

// --- JNI Functions ---

extern "C" JNIEXPORT jint JNICALL
Java_com_example_compressor_data_local_NativeStegoLib_embedDataInLuma(
        JNIEnv *env, jobject, jbyteArray luma_channel,
        jint width, jint height, jbyteArray payload) {

    jbyte *luma_bytes = env->GetByteArrayElements(luma_channel, nullptr);
    cv::Mat lumaMat(height, width, CV_8UC1, luma_bytes);

    jbyte *payload_bytes = env->GetByteArrayElements(payload, nullptr);
    jsize payload_len = env->GetArrayLength(payload);

    cv::Mat luma32f;
    lumaMat.convertTo(luma32f, CV_32F);

    int bits_embedded = 0;
    int payload_bits_total = payload_len * 8;

    for (int y = 0; y <= height - BLOCK_SIZE; y += BLOCK_SIZE) {
        for (int x = 0; x <= width - BLOCK_SIZE; x += BLOCK_SIZE) {
            if (bits_embedded >= payload_bits_total) goto end_loop;

            cv::Rect blockRect(x, y, BLOCK_SIZE, BLOCK_SIZE);
            cv::Mat block(luma32f, blockRect);

            int byte_index = bits_embedded / 8;
            int bit_index = 7 - (bits_embedded % 8);
            int bit_to_embed = (payload_bytes[byte_index] >> bit_index) & 1;

            embedBit(block, bit_to_embed);
            bits_embedded++;
        }
    }

    end_loop:;
    // SIMPLIFIED AND SAFER: Convert back to 8-bit, automatically clamping values [0, 255].
    // This will write the modified float data back into the original byte array's memory region.
    luma32f.convertTo(lumaMat, CV_8U);

    env->ReleaseByteArrayElements(luma_channel, luma_bytes, 0); // 0 = copy back changes
    env->ReleaseByteArrayElements(payload, payload_bytes, JNI_ABORT);

    return bits_embedded;
}

// The extractDataFromLuma function is correct and does not need changes.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_compressor_data_local_NativeStegoLib_extractDataFromLuma(
        JNIEnv *env, jobject, jbyteArray luma_channel,
        jint width, jint height, jint bits_to_extract) {
    // ... (no changes needed here)
    jbyte *luma_bytes = env->GetByteArrayElements(luma_channel, nullptr);
    cv::Mat lumaMat(height, width, CV_8UC1, luma_bytes);

    cv::Mat luma32f;
    lumaMat.convertTo(luma32f, CV_32F);

    std::vector<char> recovered_bytes;
    char current_byte = 0;
    int bits_recovered = 0;

    for (int y = 0; y <= height - BLOCK_SIZE; y += BLOCK_SIZE) {
        for (int x = 0; x <= width - BLOCK_SIZE; x += BLOCK_SIZE) {
            if (bits_recovered >= bits_to_extract) goto end_extract_loop;

            cv::Rect blockRect(x, y, BLOCK_SIZE, BLOCK_SIZE);
            cv::Mat block(luma32f, blockRect);

            int bit = extractBit(block);
            current_byte = (current_byte << 1) | bit;

            if ((bits_recovered + 1) % 8 == 0) {
                recovered_bytes.push_back(current_byte);
                current_byte = 0;
            }
            bits_recovered++;
        }
    }

    end_extract_loop:;
    env->ReleaseByteArrayElements(luma_channel, luma_bytes, JNI_ABORT);

    jbyteArray result = env->NewByteArray(recovered_bytes.size());
    env->SetByteArrayRegion(result, 0, recovered_bytes.size(),
                            reinterpret_cast<const jbyte *>(recovered_bytes.data()));
    return result;
}
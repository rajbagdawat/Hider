# CMakeLists.txt

cmake_minimum_required(VERSION 3.22.1) # Match the version in your build.gradle.kts
project("steganography_native")

# IMPORTANT: Update this path to your unzipped OpenCV SDK location
# Use a relative path from your project root or an environment variable for better portability
# Example: set(OpenCV_DIR ${CMAKE_SOURCE_DIR}/../../../SDKs/OpenCV-Android-sdk/sdk/native/jni)
#set(OpenCV_DIR "/path/to/your/OpenCV-Android-sdk/sdk/native/jni")
set(OpenCV_DIR "/home/sonia/Android/opencv-4.12.0-android-sdk/OpenCV-android-sdk/sdk/native/jni")
find_package(OpenCV REQUIRED)

add_library(
        steganography_native # This is the name you load in System.loadLibrary()
        SHARED
        native-lib.cpp) # Your C++ source file

# Find and link the Android logging library
find_library(
        log-lib
        log)

# Link your library against OpenCV and the Android log library
target_link_libraries(
        steganography_native
        ${OpenCV_LIBS}
        ${log-lib})
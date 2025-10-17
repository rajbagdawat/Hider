    import org.gradle.kotlin.dsl.implementation

    plugins {
        alias(libs.plugins.android.application)
        alias(libs.plugins.kotlin.android)
        alias(libs.plugins.kotlin.compose)
        id("kotlin-kapt")
        id("com.google.dagger.hilt.android")
        id("org.jetbrains.kotlin.plugin.serialization") version "2.1.10"
    }

    android {
        namespace = "com.example.compressor"
        compileSdk = 35

        defaultConfig {
            applicationId = "com.example.compressor"
            minSdk = 26
            targetSdk = 35
            versionCode = 1
            versionName = "1.0"

            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

            vectorDrawables {
                useSupportLibrary = true
            }

//            externalNativeBuild {
//                cmake {
//                    // You can pass arguments to C++, e.g., for release builds
//                    // cppFlags += "-O2 -DNDEBUG"
//                    // For Hilt, if you have native components
//                    arguments += "-DANDROID_STL=c++_shared"
//                }
//            }
        }

        buildTypes {
            release {
                isMinifyEnabled = false
                proguardFiles(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro"
                )
            }
        }

        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        kotlinOptions {
            jvmTarget = "17"
        }
        buildFeatures {
            compose = true
        }

        packaging {
            resources {
                excludes += "/META-INF/{AL2.0,LGPL2.1}"
            }
        }

        // Point to your CMakeLists.txt file
//        externalNativeBuild {
//            cmake {
//                path = file("src/main/cpp/CMakeLists.txt")
//                version = "3.22.1" // Use a version available in your SDK
//            }
//        }

    }

    dependencies {

        implementation(libs.androidx.core.ktx)
        implementation(libs.androidx.lifecycle.runtime.ktx)
        implementation(libs.androidx.activity.compose)
        implementation(platform(libs.androidx.compose.bom))
        implementation(libs.androidx.ui)
        implementation(libs.androidx.ui.graphics)
        implementation(libs.androidx.ui.tooling.preview)
        implementation(libs.androidx.material3)
        testImplementation(libs.junit)
        androidTestImplementation(libs.androidx.junit)
        androidTestImplementation(libs.androidx.espresso.core)
        androidTestImplementation(platform(libs.androidx.compose.bom))
        androidTestImplementation(libs.androidx.ui.test.junit4)
        debugImplementation(libs.androidx.ui.tooling)
        debugImplementation(libs.androidx.ui.test.manifest)
        implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")

        // For modern photo/video pickers
        implementation("androidx.activity:activity-compose:1.10.1")

        // For easy JSON serialization/deserialization
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")

        implementation("com.google.dagger:hilt-android:2.56.2")
        kapt("com.google.dagger:hilt-compiler:2.56.2")

        implementation(project(":opencv"))

    }

    kapt {
        correctErrorTypes = true
    }
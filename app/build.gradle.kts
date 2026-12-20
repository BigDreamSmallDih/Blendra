plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.blendra.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.blendra.app"
        // Filament requires API 21+; API 26 keeps adaptive icons simple and
        // still covers the vast majority of low-resource devices.
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // Limit native libraries to the ABIs real devices use. Keeps the APK
        // small; add x86_64 locally if you test on an emulator.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // A fixed debug key (a public, throwaway one: the password is "android"), so every CI build has the same
    // SHA-1 and Google Sign-In can recognise the app. Never use it for releases.
    signingConfigs {
        getByName("debug") {
            storeFile = file("blendra-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            // x86_64 only so debug builds also run on emulators; release stays ARM-only.
            ndk { abiFilters += listOf("x86_64") }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
    }

    // Filament ships .filamat/.glb style binaries; never compress them.
    androidResources {
        noCompress += listOf("filamat", "ktx", "glb", "gltf")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Filament: core renderer, runtime material compiler (filamat), glTF/GLB
    // loader (for the import/export phase) and Kotlin helpers. See docs/decisions/0002-filament.md.
    implementation(libs.filament.android)
    implementation(libs.filamat.android)
    implementation(libs.gltfio.android)
    implementation(libs.filament.utils.android)

    implementation(libs.okhttp)
    // Google Sign-In through Credential Manager (new: needed for "Continue with Google"; see docs/google-sign-in-setup.md).
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)
    testImplementation(libs.junit)
}

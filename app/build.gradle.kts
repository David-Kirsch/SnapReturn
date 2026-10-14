

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.davidkirsch.snapreturn"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.davidkirsch.snapreturn"
        minSdk = 26
        targetSdk = 36
        versionCode = 105
        versionName = "1.2.1"

        testInstrumentationRunner = "com.davidkirsch.snapreturn.HiltTestRunner"
        vectorDrawables {
            useSupportLibrary = true
        }


    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    bundle {
        // Enable ABI splits for proper 16KB alignment on Android 15+ devices
        abi {
            enableSplit = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "2.2.10"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // Disable legacy packaging to ensure native libraries remain uncompressed and properly aligned
        jniLibs {
            useLegacyPackaging = false
        }
    }

    ndkVersion = "27.0.12077973"
}

dependencies {
    // Compose BOM and Core UI
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.hilt.navigation.compose)

    // Core Android
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Hilt - Dependency Injection
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.hilt.work)
    ksp(libs.hilt.compiler.ext)

    // Room - Local Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // CameraX - Camera Integration
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.extensions)

    // Accompanist Permissions - Runtime permission handling
    implementation(libs.accompanist.permissions)

    // ML Kit - OCR
    implementation(libs.mlkit.text.recognition)

    // Jetpack Graphics Path - Compose graphics (with 16KB alignment support)
    implementation(libs.androidx.graphics.path)

    // Firebase Functions (for backend Cloud Function proxy calls)
    implementation("com.google.firebase:firebase-functions")

    // WorkManager - Background Tasks & Notifications
    implementation(libs.androidx.work.runtime.ktx)

    // Kotlin Coroutines & Serialization
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Glance Widgets
    implementation(libs.androidx.glance)
    implementation(libs.androidx.glance.material3)

    // Moshi - JSON Serialization
    implementation(libs.moshi)
    implementation(libs.moshi.kotlin)
    ksp(libs.moshi.codegen)

    // Coil - Image Loading
    implementation(libs.coil.compose)
    implementation(libs.haze)
    implementation(libs.haze.materials)

    // Browser - Custom Tabs
    implementation("androidx.browser:browser:1.8.0")

    // Splash Screen
    implementation(libs.androidx.core.splashscreen)

    // Document Scanner
    implementation(libs.play.services.mlkit.document.scanner)

    // Barcode Support
    implementation(libs.zxing.core)
    implementation(libs.mlkit.barcode.scanning)
    // Google code scanner (no camera permission): scans a product's UPC to re-match it exactly
    implementation(libs.play.services.code.scanner)

    implementation(libs.okhttp)

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.0")

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation("com.google.dagger:hilt-android-testing:2.60.1")
    kspAndroidTest(libs.hilt.android.compiler)

    // Debug
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    //konfetti
    implementation("nl.dionsegijn:konfetti-compose:2.0.4")

    //Firebase
    implementation(platform("com.google.firebase:firebase-bom:34.17.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-crashlytics")

    // Firebase Authentication
    implementation("com.google.firebase:firebase-auth")
    // Cloud Firestore
    implementation("com.google.firebase:firebase-firestore")
    // Firebase Storage
    implementation("com.google.firebase:firebase-storage")
    // Firebase Messaging
    implementation("com.google.firebase:firebase-messaging")
    // Firebase App Check
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    implementation("com.google.firebase:firebase-appcheck-debug")

    // Credential Manager libraries for Google Sign-In
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Google Mobile Ads (AdMob)
    implementation("com.google.android.gms:play-services-ads:23.6.0")

    // Google Play Billing
    implementation(libs.billing.ktx)
}
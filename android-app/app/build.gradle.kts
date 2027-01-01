plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.amusicas.vlcsync"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.amusicas.vlcsync"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"

        ndk {
            // Focus on arm64-v8a for smaller APK (Galaxy A37 and modern phones)
            abiFilters += "arm64-v8a"
        }
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("../AndroidManifest.xml")
            java.srcDirs("../src", "src/main/kotlin")
            res.srcDirs("../res")
        }
    }

    signingConfigs {
        create("release") {
            val ks = file("../release.keystore")
            if (ks.exists()) {
                storeFile = ks
                storePassword = System.getenv("A58_KS_PASS") ?: "vlcsync123"
                keyAlias = System.getenv("A58_KEY_ALIAS") ?: "vlcsync"
                keyPassword = System.getenv("A58_KEY_PASS") ?: "vlcsync123"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val relSign = signingConfigs.findByName("release")
            if (relSign?.storeFile?.exists() == true) {
                signingConfig = relSign
            }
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // LibVLC embedded audio engine
    implementation("org.videolan.android:libvlc-all:3.6.0")

    // MediaSessionCompat for notification / lockscreen / Bluetooth controls
    implementation("androidx.media:media:1.7.0")

    // Room database (Tracks, GenreTags, Playlists, TelemetryEvents)
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Tanggal rilis = tanggal build (WIB). Bisa dikunci: ./gradlew assembleRelease -PreleaseDate=2026-12-23
val releaseDate: LocalDate = (findProperty("releaseDate") as String?)
    ?.let { LocalDate.parse(it) }
    ?: LocalDate.now(ZoneId.of("Asia/Jakarta"))

// Rilis ke-2 dst. di hari yang sama: -PbuildNumber=1 (0..99)
val buildNumber: Int = (findProperty("buildNumber") as String?)?.toInt() ?: 0
require(buildNumber in 0..99) { "buildNumber harus 0..99" }

android {
    namespace = "id.fr3velora"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.fr3velora"
        minSdk = 26

        targetSdk = 35
        // 2026-12-24 build 0 -> versionCode 2026122400, versionName "2026.12.24"
        versionCode = releaseDate.format(DateTimeFormatter.BASIC_ISO_DATE).toInt() * 100 + buildNumber
        versionName = releaseDate.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")) +
            if (buildNumber > 0) ".$buildNumber" else ""

        ndk { abiFilters += listOf("arm64-v8a") }
    }

    buildTypes {
        // APK "Host" untuk preview: tanpa R8, bisa dipasang berdampingan dengan rilis.
        debug {
            applicationIdSuffix = ".host"
        }
        release {
            // R8 removes unreachable code and resources in release APKs.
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
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }

    androidResources {
        // ID resource harus sama antara APK host dan plugin.dex.
        val stable = file("stable-ids.txt")
        if (stable.exists()) additionalParameters += listOf("--stable-ids", stable.absolutePath)
        additionalParameters += listOf("--emit-ids", file("emitted-ids.txt").absolutePath)
    }

    lint {
        disable += listOf("ExpiredTargetSdkVersion", "OldTargetApi")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += "**/libproot.so"
            keepDebugSymbols += "**/libproot_loader.so"
            keepDebugSymbols += "**/libproot_loader32.so"
            keepDebugSymbols += "**/libbusybox.so"
            keepDebugSymbols += "**/libmusl.so"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment:1.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("com.termux.termux-app:terminal-view:0.118.0")

    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
}

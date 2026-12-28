import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}

fun ciProp(envKey: String, propKey: String, default: String = ""): String =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: default

fun buildConfigStr(v: String): String =
    "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val embeddedGhOwner = ciProp("FR3VELORA_GH_OWNER", "fr3velora.gh.owner")
val embeddedGhRepo = ciProp("FR3VELORA_GH_REPO", "fr3velora.gh.repo")
val embeddedGhBranch = ciProp("FR3VELORA_GH_BRANCH", "fr3velora.gh.branch", "main")
val embeddedGhToken = ciProp("FR3VELORA_GH_TOKEN", "fr3velora.gh.token")

val releaseDate: LocalDate = (findProperty("releaseDate") as String?)
    ?.let { LocalDate.parse(it) }
    ?: LocalDate.now(ZoneId.of("Asia/Jakarta"))

val buildNumber: Int = (findProperty("buildNumber") as String?)?.toInt() ?: 0
require(buildNumber in 0..99) { "buildNumber harus 0..99" }

// Signing untuk build release dari GitHub Actions (lihat .github/workflows/build-apk.yml).
// Dibaca dari environment variable supaya keystore asli tidak pernah masuk ke repo:
//   FR3VELORA_KEYSTORE_PATH, FR3VELORA_KEYSTORE_PASSWORD, FR3VELORA_KEY_ALIAS, FR3VELORA_KEY_PASSWORD
// Kalau env var ini kosong (mis. build lokal di Android Studio tanpa secrets), signing release
// dilewati dengan aman — tidak membuat build lokal gagal.
val ciKeystorePath = System.getenv("FR3VELORA_KEYSTORE_PATH")
val ciKeystorePassword = System.getenv("FR3VELORA_KEYSTORE_PASSWORD")
val ciKeyAlias = System.getenv("FR3VELORA_KEY_ALIAS")
val ciKeyPassword = System.getenv("FR3VELORA_KEY_PASSWORD")
val ciSigningReady = !ciKeystorePath.isNullOrBlank() &&
    !ciKeystorePassword.isNullOrBlank() &&
    !ciKeyAlias.isNullOrBlank() &&
    !ciKeyPassword.isNullOrBlank()

android {
    namespace = "id.fr3velora"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.fr3velora"
        minSdk = 26
        targetSdk = 35
        versionCode = releaseDate.format(DateTimeFormatter.BASIC_ISO_DATE).toInt() * 100 + buildNumber
        versionName = releaseDate.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")) +
            if (buildNumber > 0) ".$buildNumber" else ""
        ndk { abiFilters += listOf("arm64-v8a") }
        buildConfigField("String", "GH_OWNER", buildConfigStr(embeddedGhOwner))
        buildConfigField("String", "GH_REPO", buildConfigStr(embeddedGhRepo))
        buildConfigField("String", "GH_BRANCH", buildConfigStr(embeddedGhBranch))
        buildConfigField("String", "GH_TOKEN", buildConfigStr(embeddedGhToken))
    }

    signingConfigs {
        if (ciSigningReady) {
            create("ci") {
                storeFile = file(ciKeystorePath!!)
                storePassword = ciKeystorePassword
                keyAlias = ciKeyAlias
                keyPassword = ciKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (ciSigningReady) {
                signingConfig = signingConfigs.getByName("ci")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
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
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("com.termux.termux-app:terminal-view:0.118.0")

    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
}
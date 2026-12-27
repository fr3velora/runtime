import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "id.fr3velora.plugin"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

// Semua compileOnly: library sudah ada di APK host, jadi tidak ikut masuk dex.
dependencies {
    compileOnly(platform("androidx.compose:compose-bom:2024.10.01"))
    compileOnly("androidx.compose.ui:ui")
    compileOnly("androidx.compose.material3:material3")
    compileOnly("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    compileOnly("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}

// Kelas dan R milik :app, termasuk akses ke deklarasi `internal`.
val appBuild = project(":app").layout.buildDirectory
val appClasses = files(appBuild.dir("tmp/kotlin-classes/debug"))
val appR = fileTree(appBuild.dir("intermediates")) { include("**/debug/**/R.jar") }

tasks.withType<KotlinCompile>().configureEach {
    dependsOn(":app:compileDebugKotlin", ":app:processDebugResources")
    libraries.from(appClasses, appR)
    friendPaths.from(appClasses)
}

val pluginDex by tasks.registering(Exec::class) {
    dependsOn("compileDebugKotlin")
    val classes = fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) { include("**/*.class") }
    val outDir = layout.buildDirectory.dir("plugin")
    inputs.files(classes)
    outputs.file(outDir.map { it.file("plugin.dex") })
    doFirst {
        val out = outDir.get().asFile.apply { deleteRecursively(); mkdirs() }
        val d8 = android.sdkDirectory.resolve("build-tools/${android.buildToolsVersion}/d8")
        commandLine(
            listOf(d8.absolutePath, "--min-api", "26", "--output", out.absolutePath) +
                classes.files.map { it.absolutePath },
        )
    }
    doLast {
        val out = outDir.get().asFile
        check(out.resolve("classes.dex").renameTo(out.resolve("plugin.dex"))) { "classes.dex tidak ditemukan" }
    }
}

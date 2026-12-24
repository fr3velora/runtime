pluginManagement {
    repositories {
        google()
        // Mirror Maven Central untuk menghindari HTTP 429 pada runner GitHub Actions.
        maven { url = uri("https://maven.aliyun.com/repository/central") }
        maven { url = uri("https://repo.huaweicloud.com/repository/maven") }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Mirror Maven Central; repository utama tetap sebagai fallback.
        maven { url = uri("https://maven.aliyun.com/repository/central") }
        maven { url = uri("https://repo.huaweicloud.com/repository/maven") }
        mavenCentral()

        maven {
            url = uri("https://jitpack.io")
            content {
                includeGroup("com.termux.termux-app")
                includeGroup("com.github.termux.termux-app")
            }
        }
    }
}
rootProject.name = "fr3velora"
include(":app")
include(":plugin")

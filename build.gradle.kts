plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

// Keep Gradle build outputs outside OneDrive to prevent file-sync locks on Windows
val localBuildRoot = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "PartFinderBuild")
allprojects {
    layout.buildDirectory.set(File(localBuildRoot, name))
}

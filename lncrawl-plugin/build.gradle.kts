plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.tekno5005.ecreader.plugin.lncrawl"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        applicationId = "io.github.tekno5005.ecreader.plugin.lncrawl"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":plugin-api"))
}

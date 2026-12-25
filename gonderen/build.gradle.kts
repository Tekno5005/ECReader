plugins {
    alias(libs.plugins.android.application)
}
android {
    namespace = "test.gonderen"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { applicationId = "test.gonderen"; minSdk = 26; targetSdk = 36; versionCode = 1; versionName = "1" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets { getByName("main").assets.directories.add("../samples") }
}

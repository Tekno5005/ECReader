plugins {
    alias(libs.plugins.android.application)
}
android {
    namespace = "test.saldirgan"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { applicationId = "test.saldirgan"; minSdk = 26; targetSdk = 36; versionCode = 1; versionName = "1" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

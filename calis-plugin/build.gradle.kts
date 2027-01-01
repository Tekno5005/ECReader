plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.tekno5005.ecreader.plugin.calis"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        applicationId = "io.github.tekno5005.ecreader.plugin.calis"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "1.3"
    }
    signingConfigs {
        // Herkese açık deneme anahtarı: yalnızca debug APK'ları birbirinin üstüne kurulabilsin diye. Sürümler bununla imzalanmaz.
        getByName("debug") {
            storeFile = rootProject.file("deneme-anahtari.p12")
            storePassword = "android"
            keyAlias = "deneme"
            keyPassword = "android"
        }
    }
    buildTypes {
        release {
            // Kullanılmayan kodu ve kaynakları atar; kuralları src/release/keepRules, anlatımı docs/gelistirme.md, "Küçültme".
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":plugin-api"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
}

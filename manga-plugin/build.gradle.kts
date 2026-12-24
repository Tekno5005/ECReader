plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.tekno5005.ecreader.plugin.manga"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        applicationId = "io.github.tekno5005.ecreader.plugin.manga"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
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
            // Site eklentileri sınıflara adıyla bağlanır; küçültme bunları siler.
            isMinifyEnabled = false
        }
    }
    buildFeatures {
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources {
            // Birkaç kitaplıkta aynı yolda bulunan, kullanılmayan dosya.
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
            "kotlinx.serialization.ExperimentalSerializationApi",
        )
    }
}

dependencies {
    implementation(project(":plugin-api"))

    // Sürümler Mihon v0.21.3 ile aynı: site eklentileri bu kitaplıkları buradan kullanır.
    implementation(libs.okhttp.core)
    implementation(libs.okhttp.brotli)
    implementation(libs.okhttp.zstd)
    implementation(libs.okio)
    implementation(libs.jsoup)
    implementation(libs.rxjava)
    implementation(libs.injekt)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.serialization.json.okio)
    implementation(libs.kotlinx.serialization.protobuf)
    implementation(libs.xmlutil.core)
    implementation(libs.xmlutil.serialization)
    implementation(libs.androidx.preference)
    implementation(libs.quickjs)
}

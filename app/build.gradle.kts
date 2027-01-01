plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

room {
    // Şema geçmişi git'te tutulur; ileride migration testleri için gerekli.
    schemaDirectory("$projectDir/schemas")
}

// Arayüz dilleri klasörlerden çıkar: values İngilizcedir (bkz. res/resources.properties), her values-<dil>/strings.xml bir çeviridir.
val translations = file("src/main/res").listFiles().orEmpty()
    .filter { it.name.startsWith("values-") && it.resolve("strings.xml").isFile }
    .map { it.name.removePrefix("values-") }
    .sorted()

android {
    namespace = "io.github.tekno5005.ecreader"
    // Compose 1.13 (BOM 2026.12.00) en az 37.1 istiyor; 37.2 güncel stable platform.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.github.tekno5005.ecreader"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.1.10"
        // Ayarlardaki dil listesi (bkz. language/AppLanguage.kt); "pt-rBR" klasörünün dili "pt-BR"dir.
        buildConfigField("String", "LANGUAGES", "\"${(listOf("en") + translations.map { it.replace("-r", "-") }).joinToString(",")}\"")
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
        // Readium core library desugaring istiyor.
        isCoreLibraryDesugaringEnabled = true
    }

    androidResources {
        // Kitaplıkların uygulamada olmayan dillerdeki çevirileri yer kaplamasın.
        localeFilters += listOf("en") + translations
        // Android 13+ telefonun ayarlarında uygulamaya dil seçtirir; listeyi bu üretir.
        generateLocaleConfig = true
        // Readium'un çizgi roman oynatıcısı; ECReader kullanmaz.
        ignoreAssetsPatterns += "!<dir>divina"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.fragment.compose)

    implementation(libs.room.runtime)
    ksp(libs.room.compiler)

    implementation(libs.coil.compose)

    // Kaynak eklentisi sözleşmesi (ayrı APK eklentilerle ContentProvider üzerinden konuşulur).
    implementation(project(":plugin-api"))

    // EPUB: Readium Kotlin Toolkit (BSD-3). LCP ve OPDS modülleri bilerek alınmadı.
    implementation(libs.readium.shared)
    implementation(libs.readium.streamer)
    implementation(libs.readium.navigator)
    // Readium navigator AppCompat tabanlı view'lar kullanıyor; pencere teması da AppCompat.
    implementation(libs.androidx.appcompat)
    // Readium'un zaten getirdiği sürüm; kitapların internete çıkması bununla kapatılır (reader/epub/BookNetwork.kt).
    implementation(libs.androidx.webkit)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
}

// Readium'un getirdiği yansıma kitaplığı. Tek kullanıldığı yer (FileResource.close içindeki isLazyInitialized) ona hiç
// ulaşmadan döner; sınıf adları için Kotlin'in kendi kitaplığı yeter.
configurations.matching { it.name.endsWith("RuntimeClasspath") }.configureEach {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-reflect")
}

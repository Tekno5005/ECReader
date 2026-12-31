pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // manga-plugin'in JavaScript motoru yalnızca burada var; başka hiçbir kitaplık buradan alınmaz.
        maven("https://jitpack.io") {
            content { includeGroup("com.github.zhanghai.quickjs-java") }
        }
    }
}
rootProject.name = "ECReader"
include(":app")
// Eklenti yazarlarının kullanacağı sözleşme ve temel sınıf.
include(":plugin-api")
// Altyapıyı denemek için çevrimdışı örnek kaynak eklentisi (ayrı APK).
include(":sample-plugin")
// Kendi lncrawl (lightnovel-crawler) sunucusundan web roman okuma eklentisi (ayrı APK).
include(":lncrawl-plugin")
// Mihon site eklentileriyle telefondan manga okuma eklentisi (ayrı APK).
include(":manga-plugin")
// "Sözlüğüm"deki kelimeleri aralıklı tekrarla öğreten eklenti (ayrı APK).
include(":calis-plugin")

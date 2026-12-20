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
    }
}
rootProject.name = "ECReader"
include(":app")
// Eklenti yazarlarının kullanacağı sözleşme ve temel sınıf.
include(":plugin-api")
// Altyapıyı denemek için çevrimdışı örnek kaynak eklentisi (ayrı APK).
include(":sample-plugin")

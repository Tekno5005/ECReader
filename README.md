# ECReader

Hızlı, açık kaynaklı bir Android e-kitap okuyucu. PDF ve EPUB destekler.

- **PDF:** Android'in yerleşik `PdfRenderer`'ı
- **EPUB:** [Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit)
- **Arayüz:** Kotlin + Jetpack Compose (Material 3)

## v1 hedefleri
- Kütüphane: kullanıcının seçtiği klasörleri tarama (Storage Access Framework, ek izin gerekmez)
- Okuma ekranı (PDF ve EPUB)
- Kaldığın yeri hatırlama
- Açık / Gece / Sepya tema

## Derleme
Gereksinimler: JDK 17+, Android SDK (platform 36).

```
./gradlew assembleDebug
```

## Lisans
GPL-3.0-or-later. Ayrıntılar için [LICENSE](LICENSE).

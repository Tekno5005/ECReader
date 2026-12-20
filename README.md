# ECReader

Hızlı, açık kaynaklı bir Android e-kitap okuyucu. PDF ve EPUB destekler.

- **PDF:** Android'in yerleşik `PdfRenderer`'ı (ek kütüphane yok)
- **EPUB:** [Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit)
- **Arayüz:** Kotlin + Jetpack Compose (Material 3)

## Özellikler (v0.1)
- **Kütüphane:** kullanıcının seçtiği klasörleri tarar (Storage Access Framework, ek izin gerekmez).
  Artımlı tarama, PDF ve EPUB kapakları, EPUB'dan başlık/yazar, ızgara/liste, arama, sıralama,
  "Okumaya devam et" satırı, aşağı çekerek yenileme.
- **PDF okuyucu:** dikey kaydırma, iki parmakla ve çift dokunmayla yakınlaştırma,
  sayfa kaydırıcısı, tam ekran.
- **EPUB okuyucu:** sayfalı görünüm, kenara dokunarak sayfa çevirme, içindekiler, yazı boyutu.
- **Kaldığın yeri hatırlama:** konum dosyanın parmak iziyle saklanır; dosya taşınsa da korunur.
- **Sözlük ve çeviri:** okurken bir kelimeye uzun basınca çevrimdışı İngilizce → Türkçe
  karşılığı gösterilir; kelime geçtiği cümleyle birlikte "Sözlüğüm"e eklenir.
  (EPUB: seçim menüsünde "Çevir" / "Sözlüğe ekle". PDF: Android 15+ ve metin katmanı gerekir.)
- **Okuma yazı tipi:** EPUB için Literata (SIL OFL) veya kitabın kendi yazı tipi.
- **Eklentiler:** ayrı APK olarak kurulan kaynak eklentileri (arama, bölüm listesi, bölüm metni).
  Eklenti kendi sürecinde çalışır, kullanıcı onayıyla etkinleşir; ayrıntılar `plugin-api/README.md`.
- **Cihazlar arası eşitleme:** okuma konumları, Sözlüğüm ve son açılanlar, seçilen bir klasör
  üzerinden eşitlenir (Syncthing, Nextcloud vb. ile; sunucu veya hesap gerekmez).
- **Temalar:** Sistem / Açık / Gece / Sepya. Sayfa içeriği yalnızca Gece veya Sepya
  açıkça seçildiğinde değişir; Sistem temasında arayüz karanlık moda uyar ama
  kitaplar orijinal renkleriyle görünür.

## Mimari
Tek modül, paketlere bölünmüş:

| Paket | İçerik |
|---|---|
| `data` | Room veritabanı (`folders`, `books`, `reading_positions`, `vocabulary`), `LibraryRepository` |
| `scanner` | SAF klasör tarayıcı, PDF kapak üretici, EPUB meta veri çıkarıcı, parmak izi |
| `library` | Kütüphane ekranı ve ViewModel'i |
| `reader/pdf` | `PdfRenderer` sarmalayıcısı (tek iş parçacığı + LRU önbellek) ve okuyucu |
| `reader/epub` | Readium entegrasyonu (`EpubNavigatorFragment`, Compose içinde `AndroidFragment`) |
| `dictionary` | Çevrimdışı sözlük (assets/dict) ve cümle çıkarma |
| `vocabulary` | Kelime defteri ekranı ve servisi |
| `plugins` | Eklenti bulma, onay, ContentProvider çağrıları ve kaynak ekranları |
| `sync` | Klasör tabanlı eşitleme |
| `settings` | DataStore tercihleri |

## Modüller
- `app`: ECReader
- `plugin-api`: eklenti sözleşmesi ve temel sınıf (eklenti yazarları kullanır)
- `sample-plugin`: çevrimdışı örnek kaynak eklentisi (ayrı APK)

## Derleme
Gereksinimler: JDK 17+, Android SDK (compileSdk 37.2).

```
./gradlew assembleDebug
```

## Lisans
ECReader, GPL-3.0-or-later ile lisanslanmıştır. Ayrıntılar için [LICENSE](LICENSE).

### Üçüncü taraf bileşenler
- **Readium Kotlin Toolkit**: Copyright © Readium Foundation. BSD-3-Clause lisansı.
  <https://github.com/readium/kotlin-toolkit/blob/develop/LICENSE>
- **AndroidX, Jetpack Compose, Room, DataStore**: Apache-2.0.
- **Coil**: Apache-2.0.
- **FreeDict English-Turkish 0.3** (sözlük verisi): GNU GPL. Kaynak: <https://freedict.org/>;
  dönüştürme betiği `tools/freedict-to-tsv.pl`.
- **Literata** yazı tipi: Copyright 2017 The Literata Project Authors, SIL Open Font License 1.1
  (`app/src/main/assets/fonts/OFL.txt`).

## Deneme kitapları
`samples/` klasöründe kamu malı bir EPUB ve PDF var; telefona kopyalama adımları
`samples/README.md` içinde.

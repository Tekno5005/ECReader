<img src="docs/icon.svg" alt="ECReader simgesi" width="96">

# ECReader

Hızlı, açık kaynaklı bir Android e-kitap okuyucu. PDF, EPUB, TXT, FB2 ve CBZ destekler.

- **PDF:** Android'in yerleşik `PdfRenderer`'ı (ek kütüphane yok)
- **EPUB:** [Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit)
- **TXT ve FB2:** açılırken önbellekte EPUB'a çevrilir; okuma ayarları, notlar ve yer imleri EPUB ile aynıdır
- **CBZ (çizgi roman):** zip içindeki resimler, PDF okuyucusunun görünümüyle
- **Arayüz:** Kotlin + Jetpack Compose (Material 3)

## İndirme
APK'lar [Releases](https://github.com/Tekno5005/ECReader/releases) sayfasındadır; Android 8.0 ve üstü gerekir. Eklentiler
isteğe bağlı ayrı APK'lardır.

## Özellikler (v0.1)
- **Kütüphane:** kullanıcının seçtiği klasörleri tarar (Storage Access Framework, ek izin gerekmez).
  Artımlı tarama, PDF ve EPUB kapakları, EPUB'dan başlık/yazar, ızgara/liste, arama, sıralama,
  "Okumaya devam et" satırı, aşağı çekerek yenileme.
- **Kitap kartları:** tür, boyut, ilerleme çizgisi ve okunan sayfa ("Sayfa 120 / 450"); favori, okunacak, okundu, raflar, paylaşma, başlık/yazar düzenleme,
  kütüphaneden kaldırma ve (ayrıca onaylanırsa) dosyayı silme. Kapak ızgarasında karta uzun basarak ulaşılır.
  Favoriler, Okunacaklar, Okundu, raflar ve Kaldırılanlar kütüphanede filtredir.
- **PDF okuyucu:** dikey kaydırma veya yatay sayfa çevirme (yatay ekranda iki sayfa), iki parmakla ve çift dokunmayla yakınlaştırma,
  sayfa kaydırıcısı, tam ekran.
- **EPUB okuyucu:** sayfalı veya kaydırmalı görünüm, kenara dokunarak sayfa çevirme, içindekiler.
- **Kaldığın yeri hatırlama:** konum dosyanın parmak iziyle saklanır; dosya taşınsa da korunur.
- **Sözlük ve çeviri:** okurken bir kelimeye uzun basınca çevrimdışı İngilizce → Türkçe
  karşılığı gösterilir; kelime geçtiği cümleyle birlikte "Sözlüğüm"e eklenir.
  (EPUB: seçim menüsünde "Çevir" / "Sözlüğe ekle". PDF: Android 15+ ve metin katmanı gerekir.)
- **Sayfa çevirme:** yatay, dikey ve EPUB'da bölümleri arka arkaya akıtan dikey (devamlı).
- **Okuma ayarları:** 11 yazı tipi, boyut, kalınlık, satır aralığı, hizalama, tireleme, kenar boşluğu;
  hepsi aynı ‹ değer › kontrolüyle değişir, sayılar elle de yazılabilir.
- **Sesli okuma:** Android'in metin okuma motoruyla; yalnızca cihazda yüklü çevrimdışı sesler kullanılır. Okunan cümle
  vurgulanır, sayfa ve bölüm kendiliğinden ilerler, ekran kapalıyken sürer, bildirimden yönetilir. EPUB, TXT, FB2,
  eklenti bölümleri ve Android 15+ ile metin katmanı olan PDF'ler.
- **Yer imleri ve notlar:** PDF ve EPUB için; EPUB notları metinde vurgulanır.
- **Ses tuşlarıyla sayfa çevirme** ve isteğe bağlı olarak açılışta son kitabı açma.
- **Eklentiler:** ayrı APK olarak kurulan kaynak eklentileri (arama, bölüm listesi, bölüm metni).
  Eklenti kendi sürecinde çalışır, kullanıcı onayıyla etkinleşir; ayrıntılar `plugin-api/README.md`.
- **Resimli bölümler:** eklenti manga veya çizgi roman bölümü verirse, sayfalar arasında boşluk olmadan dikey kayar;
  bölüm okunurken sonraki de hazırlanır.
- **Bölüm listesi:** kitap sayfasındaki ve okurken üstteki (resimli bölümde alttaki) "Bölümler" düğmesi, okunan bölümden
  başlayan listeyi açar; numara veya adla aranır.
- **Web romanda kaldığın yer:** her bölüm, yazı boyutu veya ekran değişse de aynı paragraftan sürer.
- **Yeni bölüm bildirimi:** otomatik güncelleme yeni bölüm indirince kitap adı ve bölüm sayısıyla haber verir.
- **Çevrimdışı indirme:** eklentideki kitabın bütün bölümleri indirilir (uygulama içinde, istenirse ayrıca EPUB
  veya TXT dosyası). Durdurulup sürdürülebilir; kitap başına isteğe bağlı otomatik yeni bölüm denetimi vardır.
  Yalnızca Wi-Fi (varsayılan) veya mobil ağla da indirme seçilebilir.
- **lncrawl eklentisi:** kendi [lightnovel-crawler](https://github.com/lncrawl/lightnovel-crawler) (v4.14) sunucunuzdan
  web roman arama, bağlantıyla ekleme ve okuma. Etkinken kütüphanede "Web romanlar" düğmesi görünür; arama ve
  indirilenler aynı sayfadadır. Sunucu adresi, giriş bilgileri ve (sunucu istiyorsa) `X-Reader-Key` gizli anahtarı eklentinin ayar ekranından girilir,
  telefonda Android Keystore ile şifreli saklanır; yalnızca HTTPS kabul edilir. İçinde hazır site yoktur:
  aranacak siteler aynı ekrana yazılır, aramada filtre olarak seçilebilir; liste boşsa sunucudaki bütün siteler aranır.
  Arama sonuçlarının kapağı ve kısa özeti sunucunuzdan sırayla alınır; kapak resmi kitabın sitesinden doğrudan telefona
  iner (o site telefonun IP adresini görür).
- **Manga eklentisi:** telefondan seçtiğiniz [Mihon](https://github.com/mihonapp/mihon) site eklentileriyle (sürüm 1.4 ve 1.6)
  manga, manhwa ve webtoon arama ve okuma; sunucu gerekmez, siteler telefonun IP adresini görür. Etkinken kütüphanede
  "Manga" düğmesi görünür. İçinde hazır site yoktur; ayrıntılar [manga-plugin/README.md](manga-plugin/README.md).
- **Cihazlar arası eşitleme:** okuma konumları, Sözlüğüm, yer imleri, notlar ve son açılanlar, seçilen bir klasör
  üzerinden eşitlenir (Syncthing, Nextcloud vb. ile; sunucu veya hesap gerekmez).
- **Temalar:** Sistem / Açık / Gece / Sepya. Sayfa içeriği yalnızca Gece veya Sepya
  açıkça seçildiğinde değişir; Sistem temasında arayüz karanlık moda uyar ama
  kitaplar orijinal renkleriyle görünür.
  Menüler, paneller ve metin seçme çubuğu uygulamanın kendi köşeli, düz tasarımıdır; cihazın dinamik renkleri kullanılmaz.
  Vurgu rengi varsayılan olarak gridir, kütüphane menüsünden veya okuma ayarlarından değiştirilir.

## Mimari
Tek modül, paketlere bölünmüş:

| Paket | İçerik |
|---|---|
| `data` | Room veritabanı (`folders`, `books`, `reading_positions`, `vocabulary`, `annotations`, `book_marks`, `shelves`, `shelf_books`), `LibraryRepository` |
| `scanner` | SAF klasör tarayıcı, PDF kapak üretici, meta veri çıkarıcı, parmak izi |
| `convert` | TXT ve FB2 -> EPUB çevirici |
| `speech` | sesli okuma: denetleyici, medya bildirimi, cümle bölme |
| `library` | Kütüphane ekranı ve ViewModel'i |
| `reader/pdf` | `PdfRenderer` sarmalayıcısı (tek iş parçacığı + LRU önbellek) ve okuyucu |
| `reader/epub` | Readium entegrasyonu (`EpubNavigatorFragment`, Compose içinde `AndroidFragment`) |
| `dictionary` | Çevrimdışı sözlük (assets/dict) ve cümle çıkarma |
| `vocabulary` | Kelime defteri ekranı ve servisi |
| `offline` | Eklenti kitaplarını indirme, yeni bölüm denetimi, EPUB/TXT yazma |
| `plugins` | Eklenti bulma, onay, ContentProvider çağrıları ve kaynak ekranları |
| `sync` | Klasör tabanlı eşitleme |
| `settings` | DataStore tercihleri |

## Modüller
- `app`: ECReader
- `plugin-api`: eklenti sözleşmesi ve temel sınıf (eklenti yazarları kullanır)
- `sample-plugin`: çevrimdışı örnek kaynak eklentisi (ayrı APK)
- `lncrawl-plugin`: lncrawl sunucusu eklentisi (ayrı APK)
- `manga-plugin`: Mihon site eklentileriyle manga eklentisi (ayrı APK; bkz. [manga-plugin/README.md](manga-plugin/README.md))

İnternet izni yalnızca `lncrawl-plugin` ve `manga-plugin` modüllerindedir.

## Derleme
Gereksinimler: JDK 17+, Android SDK (compileSdk 37.2).

```
./gradlew assembleDebug
```

Eklenti yazma, imzalama ve sürüm çıkarma adımları: [docs/gelistirme.md](docs/gelistirme.md)

EPUB açılış adımlarının süreleri `ECReaderAcilis` etiketiyle loglanır: `adb logcat -s ECReaderAcilis`

## Lisans
ECReader, GPL-3.0-or-later ile lisanslanmıştır. Ayrıntılar için [LICENSE](LICENSE).
Eklenti arayüzü `plugin-api` ayrı olarak Apache-2.0 ile lisanslanmıştır
([plugin-api/LICENSE](plugin-api/LICENSE)); eklentiler farklı lisanslarla dağıtılabilir.

### Üçüncü taraf bileşenler
- **Readium Kotlin Toolkit**: Copyright © Readium Foundation. BSD-3-Clause lisansı.
  <https://github.com/readium/kotlin-toolkit/blob/develop/LICENSE>
- **AndroidX, Jetpack Compose, Room, DataStore**: Apache-2.0.
- **Coil**: Apache-2.0.
- **Mihon** (`manga-plugin` içindeki kaynak arayüzü): Copyright © 2015 Javier Tomás, © 2024 Mihon Open Source Project.
  Apache-2.0; metni [manga-plugin/MIHON-LICENSE](manga-plugin/MIHON-LICENSE). <https://github.com/mihonapp/mihon>
- **OkHttp, Okio, RxJava, kotlinx.serialization, xmlutil, QuickJS Android** (`manga-plugin`): Apache-2.0.
  **jsoup, Injekt** (`manga-plugin`): MIT.
- **FreeDict English-Turkish 0.3** (sözlük verisi): GNU GPL. Kaynak: <https://freedict.org/>;
  dönüştürme betiği `tools/freedict-to-tsv.pl`.
- **Literata, Lora, Atkinson Hyperlegible Next, Source Serif 4** yazı tipleri: SIL Open Font License 1.1.
  Telif bildirimleri `app/src/main/assets/fonts/OFL-*.txt` dosyalarında.

## Deneme kitapları
`samples/` klasöründe kamu malı bir EPUB ve PDF var; telefona kopyalama adımları
`samples/README.md` içinde.

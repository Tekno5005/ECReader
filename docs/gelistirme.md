# Geliştirme rehberi: eklenti yazma, APK derleme, sürüm çıkarma

| Yapmak istediğiniz | Bölüm |
|---|---|
| ECReader'a yeni bir kaynak (kendi APK'sı olan eklenti) | [1](#1-ecreader-kaynak-eklentisi) |
| "Sözlüğüm"deki kelimeleri çalıştıran eklenti | [plugin-api/README.md](../plugin-api/README.md#çalışma-eklentisi) |
| Manga eklentisine yeni bir site | [2](#2-manga-eklentisi-için-site-eklentisi) |
| Telefonda denemek için APK | [3](#3-deneme-apksı) |
| Herkesin indireceği sürüm | [4](#4-sürüm-çıkarma) |
| Arayüze yeni yazı ya da yeni dil | [5](#5-arayüz-dili) |

Yalnızca erişim hakkınız olan veya yayıncının izin verdiği kaynaklar için eklenti yazın.

## 1. ECReader kaynak eklentisi
Yöntemler, manifest ve sınırlar [plugin-api/README.md](../plugin-api/README.md) dosyasındadır. Bu depoda yeni modül açmak için:

1. `sample-plugin` klasörünü kopyalayın (ağ ve ayar ekranı gerekiyorsa `lncrawl-plugin` daha yakın bir örnektir).
2. `build.gradle.kts` içinde `namespace` ve `applicationId`, manifestte `android:authorities` değerini değiştirin.
   Üçü de başka eklentilerinkinden farklı olmalı.
3. `settings.gradle.kts` dosyasına `include(":yeni-plugin")`, `.gitignore` dosyasına `/yeni-plugin/build/` ekleyin.
4. Derleyip kurun: `.\gradlew.bat :yeni-plugin:assembleDebug`. ECReader'da **Ayarlar → Eklentiler** ekranından etkinleştirin.

Unutulmaması gerekenler:
- Kaynaklar için internete yalnızca eklenti çıkar. `app` modülünün ağ kodu beş pakettedir: `sync` yalnızca `LocalNetwork`
  içindeki adreslerle, `online` yalnızca kullanıcı arayınca openlibrary.org ile, `updates` yalnızca kullanıcı güncellemeyi
  denetleyince ya da indirince GitHub ile, `dictionary` yalnızca kullanıcı sözlük indirirken wikdict.com ile, `translate`
  yalnızca kullanıcı çevir düğmesine basınca kendi yazdığı adresle konuşur. `app`'e eklenen her WebView'da `blockNetworkLoads` açılır (bkz.
  `reader/epub/BookNetwork.kt`).
- Eklentinin manifestinde LAUNCHER girişi olmaz; Android 11'den beri ana ekranda görünmemesi için bu yeter. Android 10, izin
  isteyen her uygulamayı gösterir ve dokununca uygulama bilgisi ekranını açar. androidx.core kullanan eklenti (`calis-plugin`)
  başka izni olmasa da bu kitaplığın izniyle görünür.
- `PluginContract.API_VERSION` artırılırsa eski eklentiler çalışmaz; sözleşmeye yeni alanı isteğe bağlı ekleyin.
- Şifre, anahtar veya sunucu adresi koda yazılmaz (depo herkese açık); kullanıcı eklentinin ayar ekranına girer.
- Çalışma eklentisi kaynak değildir: ağ ya da sağlayıcı istemez, ECReader'ın sağlayıcısını (`vocabulary/StudyWordsProvider.kt`)
  çağırır. Örneği `calis-plugin`. İlerleme `study_progress` tablosunda durur, `sync/SyncData.kt` ile eşitlenir.
- Kütüphanede kendi düğmesi olsun isteniyorsa `PluginRepository` içindeki `LNCRAWL` ve `MANGA` örneğine bakın.

## 2. Manga eklentisi için site eklentisi
Bu, ECReader eklentisi değil **Mihon** biçiminde bir pakettir; telefona kurulmaz, manga eklentisinin ayar ekranından
dosya olarak seçilir. Kurulumu ve sınırları [manga-plugin/README.md](../manga-plugin/README.md) anlatır.
Ayrı bir Gradle projesinde tutun: bu deponun JitPack ayarı yalnızca QuickJS'e açıktır.

### Paketin taşıması gerekenler
| | 1.4 biçimi | 1.6 biçimi |
|---|---|---|
| Sürüm | `versionName = "1.4.N"` | `<meta-data android:name="tachiyomix.extensionLib" android:value="1.6" />` |
| Ad | `android:label="Tachiyomi: Site Adı"` | `<meta-data android:name="tachiyomix.name" android:value="Site Adı" />` |
| Özellik | `<uses-feature android:name="tachiyomi.extension" />` | aynı |
| Kaynak sınıfı | `<meta-data android:name="tachiyomi.extension.class" android:value=".SiteAdi" />` | aynı |

- Birden çok sınıf `;` ile ayrılır; `.` ile başlayan ad paket adıyla tamamlanır. Sınıfın parametresiz kurucusu olmalıdır.
- APK imzalı olmalı. Güncelleme aynı anahtarla imzalanır ve `versionCode` küçülmez.

### Kod
Sınıf `HttpSource`'tan (veya `ParsedHttpSource`, `SourceFactory`) türer. ECReader yalnızca şunları çağırır: arama
(`getSearchManga`, varsayılan filtrelerle), seri (`getMangaUpdate`), sayfalar (`getPageList`, gerekiyorsa `getImageUrl`)
ve resim (`getImage`); ayrıca bölüm adı için `prepareNewChapter`, kapak için kaynağın `client` ve `headers` değerleri.
1.4'ün `fetch…` ve `…Request`/`…Parse` yöntemleri bunlara kendiliğinden bağlanır.
Bölümleri Mihon'daki gibi **yeniden eskiye** verin; ECReader sırayı çevirir.

Arayüz sınıfları, OkHttp, jsoup, RxJava, Injekt, coroutines, kotlinx.serialization ve Kotlin kitaplığı manga
eklentisinde hazırdır. Hepsini `compileOnly` ekleyin: paket kendi kopyasını taşırsa kendi sınıfları önce yüklenir ve
"kaynak değil" hatası alınır. Sürümler `gradle/libs.versions.toml` dosyasındadır; arayüz sınıfları için 1.4'te
`com.github.keiyoushi:extensions-lib` (JitPack) kullanılabilir. R8 açıksa kaynak sınıfının adını koruyun.

### Manga eklentisinde olmayanlar
- Cloudflare geçişi ve şifresiz `http` bağlantı
- Site ayar ekranı (`ConfigurableSource`): ayarlar varsayılan değerleriyle kalır
- Popüler ve son güncellenenler listesi, site filtreleri
- `HttpSource` olmayan kaynaklar ve 1.7 arayüzü

"Yüklenemedi" ve "uyumlu değil" iletileri genelde bu listeden bir sınıfın ya da yöntemin arandığını gösterir.

## 3. Deneme APK'sı
Gerekenler: JDK 17 veya üstü, Android SDK 37.2.

```powershell
.\gradlew.bat :app:assembleDebug :lncrawl-plugin:assembleDebug :sample-plugin:assembleDebug :manga-plugin:assembleDebug :calis-plugin:assembleDebug
```

APK'lar her modülün `build\outputs\apk\debug` klasöründedir. `app`, `lncrawl-plugin`, `manga-plugin` ve `calis-plugin` deneme APK'ları depodaki
`deneme-anahtari.p12` ile imzalanır; hangi bilgisayarda derlenirse derlensin birbirinin üstüne kurulur. Bu anahtar herkese
açıktır, sürüm imzalamakta kullanılmaz: deneme APK'sı ile yayımlanan sürüm birbirinin üstüne kurulamaz.

### Bilgisayarsız: GitHub Actions
Her kod gönderiminde GitHub `app`, `lncrawl-plugin`, `manga-plugin` ve `calis-plugin` deneme APK'larını derler (`.github/workflows/derle.yml`).
Depodaki **Actions** sekmesinde çalıştırmayı açın; APK'lar sayfanın altında, **Artifacts** bölümündedir ve indirmek için
GitHub'a giriş gerekir. Otomatik test yoktur; yeşil işaret yalnızca derlemenin geçtiğini gösterir.

## 4. Sürüm çıkarma
1. `app/build.gradle.kts` içinde `versionCode` değerini bir artırın, `versionName` değerini yazın. Değişen eklentinin
   `versionCode` değerini de artırın; yoksa telefon güncelleme olduğunu anlamaz.
2. `docs/surum-notlari/<versionName>.md` dosyasını yazın.
3. Commit'leri tarayıp (şifre, sunucu adresi, kişisel bilgi) `main` dalına gönderin. Yalnızca GitHub'daki `main` derlenir.
4. Taslağı hazırlayın: **Actions → Sürüm taslağı → Run workflow** (`.github/workflows/surum.yml`). Derleme bitince iş onay
   bekler: çalıştırmanın sayfasında **Review deployments → surum → Approve and deploy**. APK'lar imzalanır, sertifikaları
   denetlenir ve **Releases** sayfasına taslak olarak yüklenir; taslağı yalnızca depoya yazma izni olanlar görür.
5. Taslaktaki APK'ları telefona kurup deneyin: kütüphane, PDF, EPUB, CBZ, sözlük, eklentiler.
6. Sorun yoksa taslağı açıp **Edit → Publish release** ile yayımlayın; etiket bu adımda oluşur.
   Telefonda denenmeden yayımlanacak sürümde **Set as a pre-release** işaretlenir: GitHub onu "Latest" göstermez. Deneme
   sorunsuz geçince işaret kaldırılır.

Uygulama, kendi güncellemesini ve eklentileri bu sayfadan indirir (`updates/Updates.kt`) ve şunlara dayanır:
- Yalnızca ön sürüm olmayan en son sürüme bakar; "Set as a pre-release" işareti kalkana dek kimseye sunulmaz.
- Dosyayı adından bulur (`ECReader-manga-eklentisi-<sürüm>.apk` gibi); adlar `surum.yml` ile `ReleasePart` içinde aynı kalmalı.
- Yenilenip yenilenmediğini etiketteki `<modül>/build.gradle.kts` dosyasının `versionCode = N` satırından anlar; satırın biçimi
  değişmemeli, değişen eklentide değer artmalı.
- İndirilen APK'nın imzası `surum.yml` içindeki `SERTIFIKA` değeriyle karşılaştırılır. Deneme APK'sı kurulu uygulama ve eklenti
  bu yüzden buradan güncellenemez.
- Yeni bir eklenti sürüme katılınca `ReleasePart` listesine de eklenir.

Aynı işi Windows'ta yapan betik: `tools\surum.ps1` (GitHub CLI ve `%USERPROFILE%\.ecreader\release.jks` ister).

### GitHub'daki imza kasası
Depo ayarlarındaki `surum` ortamında (Settings → Environments) iki gizli değer durur: `IMZA_ANAHTARI` (`release.jks`
dosyasının Base64 hâli) ve `IMZA_SIFRESI`. Ortam yalnızca `main` dalına açıktır ve her imza onay ister; gönderim ve pull
request derlemeleri bu değerleri göremez.

### İmza anahtarı
Asıl dosya `%USERPROFILE%\.ecreader\release.jks`; GitHub'daki kopya geri okunamadığı için yedek yerine geçmez.
**Dosyayı ve şifresini ayrı yerlerde yedekleyin.**
Biri kaybolursa kurulu uygulamalar bir daha güncellenemez; herkesin kaldırıp yeniden kurması gerekir. Anahtar ve şifre
depoya, sohbete veya ekran görüntüsüne girmez.

### Küçültme (R8)
`app` ve `calis-plugin` modüllerinin sürüm APK'sı küçültülür: kullanılmayan kod ve kaynaklar atılır, kod sadeleştirilir.
Deneme (debug) APK'sı küçültülmez; bu yüzden **yalnızca küçültmenin bozduğu bir şey deneme APK'sında görünmez, imzalı
taslakta görünür.** GitHub her kod gönderiminde bu ikisinin sürüm APK'sını da derler; yeşil işaret derlendiğini gösterir,
çalıştığını göstermez.

- Kurallar `app/src/release/keepRules/ecreader.keep` ve `calis-plugin/src/release/keepRules/calis.keep` dosyalarındadır.
  Room, DataStore, WebView gibi kitaplıklar kendi kurallarını getirir. Adıyla ya da yansımayla çağrılan yeni bir sınıf
  eklenirse buraya kural yazılır.
- Sınıf ve yöntem adları kısaltılmaz; çökme kaydı olduğu gibi okunur. Satır numarası gerekirse aynı etiketten derleyin ve
  modülün `build/outputs/mapping/release/mapping.txt` dosyasını `retrace` aracına verin.
- Kitaplıkların yalnızca uygulamada olan dillerdeki çevirileri `app` APK'sına girer (`localeFilters`).
- `manga-plugin` hiç küçültülmez; site eklentileri sınıflara adıyla bağlanır.

## 5. Arayüz dili
`app` modülünün yazıları kodda değil dil dosyalarındadır: `app/src/main/res/values/strings.xml` İngilizce (cihazın dilinde
çeviri yoksa görünen dil), `values-tr/strings.xml` Türkçe. Eklenti modüllerinin yazıları Türkçedir ve kendi kodlarındadır.

### Yeni dil
1. `values/strings.xml` dosyasını `app/src/main/res/values-<dil>/` klasörüne kopyalayın (Almanca `values-de`, Brezilya
   Portekizcesi `values-pt-rBR`) ve çevirin. `translatable="false"` olan satırları silin.
2. `%1$s` gibi yer tutucuların hepsi kalır, sırası değişebilir. Kesme ve çift tırnak işaretinin önüne `\` konur.
   `<plurals>` içinde dilin istediği bütün biçimler (`one`, `few`, `many`, `other`) yazılır.

Başka bir yere dokunulmaz: ayarlardaki **Dil** listesi, Android 13+ telefonun kendi dil ayarı ve kitaplık çevirileri klasörden
çıkar (`app/build.gradle.kts`). Tema tarifi isteğe bağlı olarak `raw-<dil>/theme_guide.txt` ile çevrilir; yoksa İngilizcesi verilir.

### Yeni yazı
- Yazıyı **iki dosyaya da** aynı adla ekleyin ve kodda `string(R.string.ad)` ile okuyun; sayıya göre değişen yazı için
  `plural(R.plurals.ad, sayı, …)`. İkisi de `language/AppLanguage.kt` içindedir, Compose'ta ve arka planda aynı biçimde kullanılır;
  `stringResource` kullanılmaz. Android 12 ve öncesinde `context.getString` seçilen dili bilmez.
- Yazı bir kez hesaplanıp `val` içinde ya da `remember` ile saklanmaz; dil değişince eski dilde kalır. Sabit yerine `get()` yazın.
- Cümle parçalarını birleştirmeyin; değişen yeri yer tutucuyla verin.
- Tarih ve sayılar `AppLanguage.locale` ile yazılır.
- **Saklanan, eşitlenen ya da karşılaştırılan değer çevrilmez:** veritabanı ve JSON alanları, ayar anahtarları, dosya adları,
  "Açılan dosyalar" klasörünün kaydı, yer imindeki "Sayfa 12". Bunlar kayıtta sabittir, ekranda çevrilir
  (`shownName`, `shownPlace`).

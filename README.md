<img src="docs/icon.svg" alt="ECReader simgesi" width="96">

# ECReader

Hızlı, açık kaynaklı bir Android e-kitap okuyucu. PDF, EPUB, TXT, FB2, CBZ, Word (docx), Excel (xlsx) ve PowerPoint
(pptx) açar.

- **PDF:** Android'in yerleşik `PdfRenderer`'ı (ek kütüphane yok)
- **EPUB:** [Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit)
- **TXT ve FB2:** açılırken önbellekte EPUB'a çevrilir; okuma ayarları, notlar ve yer imleri EPUB ile aynıdır
- **Word, Excel ve PowerPoint (.docx, .xlsx, .pptx):** aynı yolla EPUB'a çevrilir, ek kütüphane yok. Metin, başlıklar,
  listeler, tablolar, dipnotlar, formüller ve resimler okunur; sayfa/slayt düzeni, renkler ve grafikler taşınmaz. Excel'in
  geniş tabloları yana kayar. Parola korumalı belgeler ve eski biçimler (.doc, .xls, .ppt) açılmaz
- **CBZ (çizgi roman):** zip içindeki resimler, PDF okuyucusunun görünümüyle
- **Arayüz:** Kotlin + Jetpack Compose (Material 3)

## İndirme
APK'lar [Releases](https://github.com/Tekno5005/ECReader/releases) sayfasındadır; Android 8.0 ve üstü gerekir. Eklentiler
isteğe bağlı ayrı APK'lardır. Uygulama kurulduktan sonra güncellemesi **Ayarlar → Uygulama güncellemesi**, eklentileri
**Ayarlar → Eklentiler** ekranından da indirilip kurulabilir.

## Özellikler
- **Kütüphane:** kullanıcının seçtiği klasörleri tarar (Storage Access Framework, ek izin gerekmez).
  Artımlı tarama, PDF, EPUB, FB2 ve CBZ kapakları, EPUB ve FB2'den başlık/yazar, ızgara/liste, arama, sıralama,
  "Okumaya devam et" satırı (ayarlardan gizlenebilir), aşağı çekerek yenileme.
- **Ayarlar:** kütüphanenin sağ üstündeki dişli; klasörler, yeni raf, Sözlüğüm, istatistikler, görünüm, eşitleme ve eklentiler tek ekrandadır.
- **Raflar:** aynı serinin kitapları kütüphanede tek kart olur; kapakları bir kitaplığın tahtalarına
  dizili durur. Dokununca raf açılır. EPUB dosyalarında yazan seri kendiliğinden rafa toplanır (en az iki kitapsa); **Ayarlar → Yeni raf** ile
  birçok kitap birden elle seçilir. Elle yapılan seçim geçerlidir: raftan çıkarılan kitap kendiliğinden geri dönmez.
- **Seriler:** kitap kartındaki **Seri** düğmesiyle seçilen kitaplar (örneğin Dune'un ciltleri) tek kitap gibi paketlenir:
  kütüphanede tek kitap olarak durur (ilk kitabın kapağı önde, diğerleri arkasında), dokununca hangisinin okunacağı seçilir.
  Aynı pencerede ✓✓ düğmesi kitabı okundu yapar, sağdaki tutamak sürüklenince kitapların sırası değişir. Favori, okundu ve raf bütün seriye birlikte uygulanır;
  seri kartındaki paylaşma düğmesi bütün dosyaları tek seferde gönderir; seri dağıtılınca kitaplar kütüphanede kalır. Raftan farkı, serinin kendisinin de rafa girebilmesidir.
- **Birlikte aç ve Paylaş:** WhatsApp gibi uygulamalardan gelen, desteklenen her biçimdeki dosyayı açar (TXT yalnızca
  "Birlikte aç" ile). Dosyanın kopyası uygulamanın kendi klasöründe, kütüphanede kalır; aynı kitap ikinci kez kopyalanmaz.
  Her dosya kendi penceresinde açılır: önceki kitap kapanmaz, son uygulamalar ekranında ayrı durur ve iki pencere yan yana
  konabilir. En çok 16 pencere açık kalır, sonra en eskisi kapanır. Kütüphaneden açılan kitap kütüphanenin penceresindedir.
- **Kitap kartları:** tür, boyut, ilerleme çizgisi ve okunan sayfa ("Sayfa 120 / 450"); favori, seri, okundu, raflar, paylaşma, başlık/yazar/sıra düzenleme, okunacak, kapağı gizleme,
  kütüphaneden kaldırma ve (ayrıca onaylanırsa) dosyayı silme. Kapak ızgarasında karta uzun basarak ulaşılır.
  Favoriler, Okunacaklar, Okundu ve Kaldırılanlar kütüphanede filtredir.
- **Kapağı ve bilgiyi internetten alma:** kitap kartındaki kalem → **İnternetten bul**, kitabı başlık, yazar ya da ISBN ile
  [Open Library](https://openlibrary.org)'de arar; hesap gerekmez. Seçilen sonucun kapağı, başlığı ve yazarı önce gösterilir,
  **Kaydet**'e basılınca kütüphaneye yazılır; dosya değişmez, **Dosyadaki bilgiye dön** ile geri alınır. Arama yalnızca siz
  isteyince yapılır: siteye aradığınız yazı gider, telefonun IP adresini görür. Seçilen kapak bu cihazda kalır, eşitlenmez.
- **Okurken paylaşma:** açık kitabın dosyası, okuma ekranının alt çubuğundaki paylaşma düğmesiyle gönderilir.
- **PDF okuyucu:** dikey kaydırma veya yatay sayfa çevirme (yatay ekranda iki sayfa), iki parmakla ve çift dokunmayla yakınlaştırma,
  sayfa kaydırıcısı, tam ekran.
- **EPUB okuyucu:** sayfalı veya kaydırmalı görünüm, kenara dokunarak sayfa çevirme, içindekiler.
- **Kaldığın yeri hatırlama:** konum dosyanın parmak iziyle saklanır; dosya taşınsa da korunur.
  Kitap açıkken eşitleme diğer cihazdan daha yeni bir yer getirirse nereden devam edileceği sorulur.
- **Sözlük:** okurken bir kelimeye uzun basınca çevrimdışı İngilizce → Türkçe
  karşılığı gösterilir; kelime geçtiği cümleyle birlikte "Sözlüğüm"e eklenir.
  (EPUB: seçim menüsünde "Çevir" / "Sözlüğe ekle"; kelime zaten ekliyse "Sözlükten çıkar", bütün cümleleriyle çıkarır. PDF: Android 15+ ve metin katmanı gerekir.)
  Eklenen kelimenin altı, kitaplarda geçtiği yerlerde çizilir.
- **Başka dillerin sözlüğü:** **Ayarlar → Sözlük ve çeviri → Sözlük indir**, [WikDict](https://www.wikdict.com)'ten seçilen iki
  dilin sözlüğünü indirir (27 dil; Türkçeye Almanca, Fransızca, İspanyolca, Rusça ve başkaları). İndikten sonra internetsiz
  çalışır, çekimli kelimeyi de bulur (ging → gehen). Kelimeler seçili sözlükte aranır.
- **Seçilen metni çevirme:** metin seçip **Çevir**'e basınca açılan pencereden, telefondaki çeviri uygulamasında (Google
  Çeviri, DeepL…) ya da kendi API'nizle: DeepL, LibreTranslate ya da OpenAI biçimini kullanan bir servis. Metin yalnızca düğmeye
  basınca gönderilir; anahtar yalnızca cihazda durur, yedeğe ve eşitlemeye girmez.
- **Kelime çalışma (isteğe bağlı eklenti):** Sözlüğüm'deki kelimeler geçtikleri cümleyle, unutulmaya yakın günde sorulur (FSRS).
  "Bildim", "zorlandım" ya da "unuttum" cevabı sonraki günü belirler; günde kaç yeni kelime sorulacağı ayarlanır. Öğrenilen
  kelimenin kitaplardaki alt çizgisi kalkar. İlerleme ECReader'da durur ve onunla eşitlenir. Etkinken kütüphanede ve
  Sözlüğüm'de "Çalış" düğmesi görünür.
- **Renkli vurgu:** seçilen metin sarı, yeşil, pembe ya da mor vurgulanır; vurguya dokununca rengi değişir ya da silinir.
  Vurgulu yer seçilince çıkan menüdeki "Sil" de onu siler.
  Hepsi yer imleri ve notların yanındaki listede durur, eşitlenir. PDF'te Android 15+ gerekir; uzun basıp sürükleyerek seçilir.
- **Metin seçme ayarları:** menünün düğmeleri gizlenir ve sıralanır; istenirse menü yerine seçilen iş (çeviri, sözlüğe ekleme,
  not, dinleme ya da hızlı vurgu) hemen yapılır.
- **Sayfa çevirme:** yatay, dikey ve EPUB'da bölümleri arka arkaya akıtan dikey (devamlı).
- **Okuma ayarları:** 12 yazı tipi ve telefondan eklenen TTF/OTF dosyaları, boyut, kalınlık, satır aralığı, hizalama, tireleme, kenar boşluğu;
  hepsi aynı ‹ değer › kontrolüyle değişir, sayılar elle de yazılabilir.
- **Sesli okuma:** Android'in metin okuma motoruyla; siz internet sesi seçmedikçe yalnızca cihazdaki çevrimdışı sesler kullanılır. Okunan cümle
  vurgulanır, sayfa ve bölüm kendiliğinden ilerler, ekran kapalıyken sürer, bildirimden yönetilir. EPUB, TXT, FB2,
  Word, Excel, PowerPoint, eklentilerin metin bölümleri ve Android 15+ ile metin katmanı olan PDF'ler.
- **Ses seçme:** okurken sesli okuma tuşlarındaki ses simgesinden ya da **Ayarlar → Sesli okuma**dan. Telefondaki bütün metin
  okuma motorlarının yüklü sesleri listelenir, her biri kısa bir örnekle dinlenir; seçim her dil için ayrı hatırlanır. Seçilen
  ses kaldırılırsa okuma bunu söyler, kendiliğinden başka sese geçmez.
- **İnternet sesleri (varsayılan kapalı):** motorun kendi sunucusunda ürettiği, çoğu zaman daha doğal sesler. **Ayarlar → Sesli
  okuma**dan açılınca listede "İnternet gerekir" yazısıyla görünür. Böyle bir ses seçilirse okunan metin, cümle cümle ses
  motorunun (ör. Google) sunucusuna gider. Bağlantı koparsa okuma o cümlede durur.
- **Kendi ses API'niz:** OpenAI'ın `/audio/speech` biçimini kullanan bir servis (ör. OpenRouter); adres, anahtar, model ve ses
  adı **Ayarlar → Sesli okuma**da girilir. Ses listesinde "Kendi API'm" seçilince okunan metin cümle cümle o adrese gider,
  ücretini servis alır. Sorun olursa nedeni gösterilir ve okuma durur, cihaz sesine dönülmez. Anahtar yalnızca cihazda durur.
- **Konuşmalara ayrı ses:** anlatıcı ile konuşmalar iki farklı sesle okunur. Konuşma, tırnak içi (“…”, "…", «…», „…“) ve çizgiyle
  başlayan paragraftır; ek almış ya da noktalanmamış alıntılar ("Kaşağı"yı) anlatıcıda kalır. Kimin konuştuğu ayrılmaz, tek
  tırnakla (‘…’) yazılmış konuşma tanınmaz ve çizgili paragraftaki "dedi Ali" de konuşma sesiyle okunur.
- **Okuma ekranı:** ekran yönünü sabitleme, okurken ekranı açık tutma, durum ve gezinme çubuğunu açık bırakma, sayfada duran
  üst (bölüm adı, saat) ve alt (sayfa, yüzde) bilgi satırı, sayfa sayfa görünümde dokuz dokunma alanının işi, PDF'yi her zaman
  ya da belli bir boyuttan büyükse telefondaki başka uygulamada açma. Hepsi varsayılan olarak kapalıdır; okuma ayarlarından ve
  **Ayarlar → Okuma ekranı**ndan açılır.
- **Okuma istatistikleri** (ayarlarda): okunan kitap, toplam süre, günlük ortalama, okuma serisi, son 7 günün dakikaları ve
  son 90 günün tablosu. Kitap ekranda açıkken geçen süre sayılır; ekrana 5 dakika dokunulmazsa sayaç durur. Eşitlenen
  cihazların süreleri toplanır.
- **Yer imleri ve notlar:** kütüphanedeki her biçimde; metin seçilerek alınan not metinde renkli görünür.
- **Kalan notlar** (ayarlarda): kütüphanede olmayan kitaplardan kalan yer imi, not ve vurgular kitap kitap listelenir;
  seçilenler onaylanınca bu cihazdan kalıcı olarak silinir.
- **Ses tuşlarıyla sayfa çevirme** ve isteğe bağlı olarak açılışta son kitabı açma.
- **Eklentiler:** ayrı APK olarak kurulan kaynak eklentileri (arama, bölüm listesi, bölüm metni veya resimleri) ve çalışma eklentisi.
  Eklenti kendi sürecinde çalışır, kullanıcı onayıyla etkinleşir; ayrıntılar `plugin-api/README.md`.
- **Resimli bölümler:** eklenti manga veya çizgi roman bölümü verirse, sayfalar arasında boşluk olmadan dikey kayar;
  bölüm okunurken sonraki de hazırlanır.
- **Bölüm listesi:** kitap sayfasındaki ve okurken üstteki (resimli bölümde alttaki) "Bölümler" düğmesi, okunan bölümden
  başlayan listeyi açar; numara veya adla aranır. EPUB, TXT, FB2 ve Office belgelerindeki "İçindekiler" düğmesi de aynı listeyi açar.
- **Web romanda kaldığın yer:** her bölüm, yazı boyutu veya ekran değişse de aynı paragraftan sürer.
- **Yeni bölüm bildirimi:** otomatik güncelleme yeni bölüm indirince kitap adı ve bölüm sayısıyla haber verir.
- **Çevrimdışı indirme:** eklentideki kitabın bütün bölümleri indirilir (uygulama içinde, istenirse ayrıca EPUB
  veya TXT dosyası; EPUB'un ilk sayfası içindekilerdir). Durdurulup sürdürülebilir; kitap başına isteğe bağlı otomatik yeni bölüm denetimi vardır.
  Yalnızca Wi-Fi (varsayılan) veya mobil ağla da indirme seçilebilir. Resimli bölümler indirilemez.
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
- **Cihazlar arası eşitleme:** okuma konumları, Sözlüğüm ve kelime çalışma ilerlemesi, yer imleri, notlar, vurgular, seriler, raflar,
  favori, okunacak ve okundu işaretleri, okuma istatistikleri ve son açılanlar; sunucu veya hesap gerekmez.
  - *Aynı Wi-Fi'da, doğrudan:* cihazlar iki ekrandaki altı haneli kod karşılaştırılarak bir kez eşleştirilir. Sonra ECReader
    ikisinde de açıkken birbirini bulup şifreli eşitlenir; başka uygulama gerekmez. Bir cihazda eksik olan kitap dosyaları da
    kopyalanır (kapatılabilir). Aktarım yarıda kalırsa yarım kitap kütüphaneye girmez, kalanlar sonraki eşitlemede gelir. Bir
    cihazda silinen kitap diğerinden silinmez ve silindiği cihaza kendiliğinden geri gelmez.
    Bir eklentiden iki cihazda da EPUB olarak indirilen roman tek kitaptır: her cihaz kendi dosyasını tutar; konum, notlar ve
    raflar ortaktır. Birinde inmiş, diğerinde eksik olan bölümler eşitlemeyle geçer ve dosyaya yazılır; eklentiden yeniden
    indirilmez. Bölüm kopyalama, kitap dosyalarını kopyalama ayarına bağlıdır.
  - *Klasörle:* seçilen klasöre yazılan dosyayı Syncthing, Nextcloud vb. taşır; cihazların aynı anda açık olması gerekmez.
    Kitap dosyaları bu yolla taşınmaz.
  - *Yedek olarak:* klasördeki dosya cihazın ayarlarını da tutar. Uygulama silinip yeniden kurulunca aynı klasör seçilir:
    eşitlenen kayıtlar kendiliğinden döner, ayarlar **Ayarlar → Eşitleme** ekranında onaylanınca geri gelir. Ayarlar başka
    cihaza kendiliğinden geçmez. Yedekte olmayanlar: kitap dosyaları ("Açılan dosyalar" ve çevrimdışı indirilenler dahil),
    elle değiştirilen başlık, yazar ve kapak, kütüphaneden kaldırma işareti, seride olmayan kitabın sırası, eklentilerde kalınan
    yer, kurulan tema ve yazı tipi dosyaları, uygulama simgesi, klasör izinleri ve eklentilerin kendi ayarları.
- **Temalar:** Sistem / Açık / Gece / Sepya. Sayfa içeriği yalnızca Gece veya Sepya
  açıkça seçildiğinde değişir; Sistem temasında arayüz karanlık moda uyar ama
  kitaplar orijinal renkleriyle görünür. **Ayarlar → Sayfa rengi** her dosya türüne ayrı renk verir: ör. PDF kendi
  renginde, EPUB gece. Eklentilerin resimli bölümleri çizgi romanın rengine uyar.
  Menüler, paneller ve metin seçme çubuğu uygulamanın kendi köşeli, düz tasarımıdır; cihazın dinamik renkleri kullanılmaz.
  Arayüz rengi varsayılan olarak gridir, kütüphanenin veya okuyucunun ayarlarından değiştirilir.
- **Arayüz dili:** Türkçe ve İngilizce; **Ayarlar → Dil** ile seçilir, seçilmezse cihazın dili kullanılır (ikisi de değilse
  İngilizce). Eklentilerin yazıları Türkçedir, uygulamayla gelen sözlük İngilizce → Türkçedir. Yeni dil ekleme:
  [docs/gelistirme.md](docs/gelistirme.md#5-arayüz-dili).
- **Güncelleme ve eklenti kurma:** **Ayarlar → Uygulama güncellemesi** yeni sürümü ve notlarını gösterir, **Ayarlar → Eklentiler**
  son sürümle gelen eklentileri listeler; ikisi de dosyayı GitHub'dan indirip Android'in kurucusuna verir. GitHub'a yalnızca siz
  düğmeye basınca bakılır, hesap gerekmez; GitHub telefonun IP adresini görür. Ön sürümler sunulmaz. İnen dosyanın paket adı,
  sürümü ve imzası beklenenden farklıysa dosya silinir, kurulmaz. Kurulan eklentiyi yine siz etkinleştirirsiniz.
  Eklentiler ana ekranda görünmez; yalnızca Android 10 üçünü de gösterir.
- **Uygulama simgesi:** ana ekrandaki simge **Ayarlar → Uygulama simgesi** ekranından seçilir.
- **Tema kurma:** menülerin, kütüphanenin ve pencerelerin görünümü tek bir JSON dosyasıyla değişir: renkler, yazı tipi,
  köşeler, çerçeve ve isteğe bağlı hareketli arka plan. **Ayarlar → Tema kur** ekranı bir tarif dosyası verir; onu kendi yapay
  zekânıza verip istediğiniz görünümü anlatın, hazırladığı dosyayı aynı ekrandan seçin. Tema kod içermez; hatalı ya da
  yazıları okunmayan dosya kurulmaz, neyin yanlış olduğu söylenir. Kitap sayfaları değişmez. Biçim:
  [theme_guide.txt](app/src/main/res/raw-tr/theme_guide.txt).
- **Menü yazısı:** menülerin, kütüphanenin ve pencerelerin yazı boyutu (%80–150) ve tipi kitap sayfasınınkinden ayrı seçilir
  (**Ayarlar → Menü yazısı**). Telefondan eklenen yazı tipleri de kullanılır. Seçilen yazı tipi kurulu temanınkinin yerine geçer.

## Mimari
`app` modülünün paketleri:

| Paket | İçerik |
|---|---|
| `data` | Room veritabanı (`folders`, `books`, `reading_positions`, `vocabulary`, `annotations`, `book_marks`, `shelves`, `shelf_books`, `series_books`, `reading_days`, `study_progress`, `removed_books`, `replaced_books`), `LibraryRepository` |
| `incoming` | Başka uygulamadan "Birlikte aç" veya "Paylaş" ile gelen dosyalar |
| `scanner` | SAF klasör tarayıcı, kapak üretici, meta veri çıkarıcı, parmak izi |
| `convert` | TXT, FB2, Word, Excel ve PowerPoint -> EPUB çevirici |
| `speech` | sesli okuma: denetleyici, medya bildirimi, cümle bölme, sesler ve ses ayarları |
| `language` | Arayüz dili: seçim, yazıların okunması, tarih ve sayı biçimi |
| `library` | Kütüphane ve ayarlar ekranları, ViewModel'i |
| `reader` | Okuyucuların ortak çubukları, ayar panelleri, not ve seçim pencereleri |
| `reader/pdf` | `PdfRenderer` sarmalayıcısı (tek iş parçacığı + LRU önbellek) ve okuyucu; CBZ ve resimli bölümler de bununla gösterilir |
| `reader/epub` | Readium entegrasyonu (`EpubNavigatorFragment`, Compose içinde `AndroidFragment`) ve dikey (devamlı) görünümün kendi WebView okuyucusu |
| `dictionary` | Uygulamayla gelen (assets/dict) ve WikDict'ten indirilen sözlükler, sözlük ve çeviri ayarları, cümle çıkarma |
| `translate` | Seçilen metni telefondaki uygulamada açma ve kullanıcının kendi API'siyle çevirme |
| `vocabulary` | Kelime defteri ekranı ve servisi, çalışma eklentisine kelime veren sağlayıcı |
| `online` | İnternetten kapak ve kitap bilgisi (Open Library), kullanıcının kendi servislerine ortak istek |
| `updates` | Uygulamanın ve eklentilerinin yeni sürümünü GitHub'dan indirme |
| `offline` | Eklenti kitaplarını indirme, yeni bölüm denetimi, EPUB/TXT yazma |
| `stats` | Okuma süresi sayacı ve istatistik ekranı |
| `plugins` | Eklenti bulma, onay, ContentProvider çağrıları ve kaynak ekranları |
| `sync` | Klasörle ve aynı Wi-Fi'da doğrudan eşitleme, cihaz eşleştirme |
| `licenses` | Bileşenler ve lisans metinleri ekranı |
| `settings` | DataStore tercihleri, eklenen yazı tipleri |
| `appicon` | Ana ekran simgesini seçme; simge eklemek için `AppIcon.kt`, `AndroidManifest.xml` ve `res/mipmap-anydpi-v26` |
| `themes` | Kurulan temalar: dosya biçimi, denetimi, saklanması ve "Tema kur" ekranı (çizimi `ui/theme`) |
| `ui` | Ortak arayüz parçaları, renkler ve tema çizimi |
| `navigation` | Ekranlar arası geçiş |

## Modüller
- `app`: ECReader
- `plugin-api`: eklenti sözleşmesi ve temel sınıf (eklenti yazarları kullanır)
- `sample-plugin`: çevrimdışı örnek kaynak eklentisi (ayrı APK)
- `lncrawl-plugin`: lncrawl sunucusu eklentisi (ayrı APK)
- `manga-plugin`: Mihon site eklentileriyle manga eklentisi (ayrı APK; bkz. [manga-plugin/README.md](manga-plugin/README.md))
- `calis-plugin`: "Sözlüğüm"deki kelimeleri aralıklı tekrarla öğreten eklenti (ayrı APK, internet izni yok)

İnternete kendiliğinden yalnızca `lncrawl-plugin` ve `manga-plugin` çıkar. `app` modülündeki internet izni aynı Wi-Fi'daki
cihazlarla eşitleme (Android yerel ağı da bu izne bağlar), siz "İnternetten bul" ekranında arayınca openlibrary.org, siz
güncellemeyi ya da eklentileri isteyince GitHub (github.com ve githubusercontent.com), siz sözlük indirirken wikdict.com ve siz
çevir düğmesine basınca kendi yazdığınız çeviri adresi, siz kendi ses API'nizi seçip okumayı başlatınca (ya da örneğini
dinleyince) kendi yazdığınız ses adresi içindir; uygulama yerel ağın dışında
başka bir yere bağlanmaz. Kitapların içindeki uzak adresler açılmaz ve betikler çalıştırılmaz.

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
- **Readium Kotlin Toolkit, Readium CSS**: Copyright © Readium Foundation. BSD-3-Clause lisansı.
  <https://github.com/readium/kotlin-toolkit/blob/develop/LICENSE>
- **AndroidX, Jetpack Compose, Room, DataStore, Media3, Kotlin, kotlinx**: Apache-2.0.
- **Coil, Okio, PhotoView, Timber, Koi**: Apache-2.0.
- **jsoup** ve Readium içindeki JavaScript kitaplıkları: MIT.
- **Protocol Buffers** (DataStore içinde): BSD-3-Clause.
- **desugar_jdk_libs**: GPL-2.0, Classpath Exception ile.
- **Mihon** (`manga-plugin` içindeki kaynak arayüzü): Copyright © 2015 Javier Tomás, © 2024 Mihon Open Source Project.
  Apache-2.0; metni [manga-plugin/MIHON-LICENSE](manga-plugin/MIHON-LICENSE). <https://github.com/mihonapp/mihon>
- **FSRS-6** (`calis-plugin` içindeki tekrar günü hesabı): Copyright © 2022 Open Spaced Repetition. MIT.
  <https://github.com/open-spaced-repetition/py-fsrs>
- **OkHttp, Okio, zstd-kmp, RxJava, kotlinx.serialization, xmlutil, QuickJS Android** (`manga-plugin`): Apache-2.0.
  **jsoup, Injekt, QuickJS, Brotli** (`manga-plugin`): MIT. **Zstandard** (`manga-plugin`): BSD-3-Clause.
  **Public Suffix List** (OkHttp içinde, `manga-plugin`): MPL-2.0; kaynağı <https://publicsuffix.org/list/>.
- **FreeDict English-Turkish 0.3** (sözlük verisi): GPL-2.0-or-later. Kaynak: <https://freedict.org/>;
  dönüştürme betiği `tools/freedict-to-tsv.pl`.
- **WikDict** sözlükleri uygulamanın içinde değildir, kullanıcı isteyince iner. Vikisözlük verisinden, DBnary aracılığıyla;
  CC BY-SA 4.0. <https://www.wikdict.com/page/about>
- **Literata, Lora, Atkinson Hyperlegible Next, Comfortaa, Pixelify Sans, Source Serif 4** yazı tipleri: SIL Open Font License 1.1.
  Telif bildirimleri `app/src/main/assets/fonts/OFL-*.txt` dosyalarında.
- **AccessibleDfA** (© Orange), **iA Writer Duospace** (IBM Plex üzerine) yazı tipleri: SIL Open Font License 1.1.
- **OpenDyslexic** yazı tipi (Abelardo Gonzalez): CC BY 3.0; özgün Bitstream Vera yazı tipleri kendi lisansıyla.

Lisans metinleri uygulamada **Ayarlar → Lisanslar** ekranında, eklentilerde ayar ekranındaki "Lisanslar" düğmesindedir
(`app/src/main/assets/licenses/` ve eklentilerin `src/main/assets/licenses.txt` dosyaları).

## Deneme kitapları
`samples/` klasöründe kamu malı bir EPUB ve PDF var; telefona kopyalama adımları
`samples/README.md` içinde.

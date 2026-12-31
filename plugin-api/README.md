# ECReader eklenti API'si (v1)

İki tür eklenti vardır: **kaynak eklentisi** kitap getirir (aşağıdaki bölümler), **çalışma eklentisi** "Sözlüğüm"deki
kelimeleri öğretir ([ayrı bölüm](#çalışma-eklentisi)).

ECReader kaynak eklentileri **ayrı uygulamalardır (APK)**. Bir eklenti, bir siteden (veya
başka bir kaynaktan) kitap arar, bölüm listesini ve bölüm metnini verir. ECReader eklenti
kodunu kendi sürecine yüklemez; eklentinin `ContentProvider`'ını çağırır ve yalnızca JSON
(düz metin) ve resim alır. Eklenti çökerse ECReader etkilenmez; eklenti ECReader'ın dosyalarına erişemez.

## Eklenti yazmak
1. Yeni bir Android uygulama modülü açın, `implementation(project(":plugin-api"))` ekleyin.
2. `SourcePluginProvider`'dan türetin ve dört yöntemi uygulayın:
   `info()`, `search(query, page)`, `novel(url)`, `chapter(url)`.
3. Manifeste sağlayıcıyı `PluginContract` belgesindeki gibi ekleyin (intent-filter
   `io.github.tekno5005.ecreader.SOURCE_PLUGIN`, meta-data `PLUGIN_API = 1`).
   Ağ kullanacaksanız eklentinin kendi manifestine `INTERNET` izni ekleyin.
   Ayar ekranı gerekiyorsa `io.github.tekno5005.ecreader.PLUGIN_SETTINGS` eylemini karşılayan,
   dışa açık bir Activity ekleyin; ECReader kaynak ekranında ayar düğmesi gösterir.
4. APK'yı kurun. ECReader'da **Ayarlar → Eklentiler** ekranında görünür; kullanıcı etkinleştirince
   kullanılabilir. Eklentinin imzası değişirse (farklı anahtarla güncelleme) eklenti devre dışı kalır.

Uzun süren aramalar: beklemeden `SearchPage(pending = true, message = …)` ile eldeki sonuçları
döndürün; ECReader aynı sorguyu tekrar tekrar sorar, kullanıcı bu sırada aramayı durdurabilir.
`PluginInfo.supportsLinks = true` ise arama kutusuna yapıştırılan bağlantı `novel(url)` ile açılır.
`novel(url, refresh)` ezilirse yenile düğmesi ayırt edilebilir.

Kapak ve özet: arama yanıtında hazırsa `NovelItem.coverUrl` ve `description` doldurun. Sonradan alınacaksa
`PluginInfo.supportsDetails = true` yapıp `details(urls)` yöntemini uygulayın; ECReader ekrandaki sonuçlar için
hepsi dönene dek sorar, boş listeyle işi durdurur. ECReader ağa çıkmadığından resmi `cover(url)` verir;
küçültme temel sınıfta yapılır.

Çevrimdışı indirme her eklentide çalışır: ECReader eksik bölümleri `download(urls, fresh)` ile ister, varsayılan
uygulama `chapter(url)` çağırır. Kaynak toplu indirmeyi destekliyorsa bu yöntemi ezin.

Resimli bölüm (manga, çizgi roman): `PluginInfo.imageChapters = true` yapıp `images(url)` yöntemini uygulayın.
Yöntem beklemeden `ChapterImages(ready, done, total, file)` döndürür; ECReader hazır olana dek yeniden sorar, boş
adresle işi durdurur, bölüm okunurken sonraki bölümü de aynı yolla önceden ister. Hazır bölüm `imagesDir` içinde tek bir
zip dosyasıdır; içindeki her dosya ad sırasıyla (`0001`, `0002`…) bir sayfadır. Dosyayı ECReader
`content://<authority>/images/<ad>` adresinden okur: adres denetimi ve salt okunur açma temel sınıftadır. Metin olan
bölümde `null` döndürün. Bu eklentilerde çevrimdışı indirme henüz yoktur.

Filtre: `PluginInfo.filters` doluysa arama ekranında filtre düğmesi çıkar; seçilenler
`search(query, page, filters)` yöntemine gelir, seçimi ECReader hatırlar. Bu alanların hepsi isteğe bağlıdır.

Örnek: `lncrawl-plugin/` (ağ, ayar ekranı, uzun arama), `manga-plugin/` (resimli bölüm indirme) ve `sample-plugin/` (çevrimdışı, APK içindeki kamu malı metni ve
telefonda çizilen bir resimli bölüm sunar).

## Çalışma eklentisi
Burada yön terstir: eklentinin kendi ekranı vardır ve o ekran ECReader'ı çağırır.

1. Manifeste ekranı `StudyContract` belgesindeki gibi ekleyin: dışa açık Activity, intent-filter
   `io.github.tekno5005.ecreader.STUDY_PLUGIN`, meta-data `PLUGIN_API = 1` ve ECReader'ın sağlayıcısı için `<queries>`.
2. Kullanıcı eklentiyi **Ayarlar → Eklentiler** ekranında etkinleştirince kütüphanede ve **Sözlüğüm**'ün üst çubuğunda **Çalış**
   düğmesi çıkar. Düğme ekranı açar; `StudyColors.from(intent)` ECReader'ın o anki renklerini verir.
3. `StudyClient(context).words()` kelimeleri verir. Aynı sözlük maddesine bağlanan yazılışlar (running, runs → run) tek
   `StudyWord`'dür; geçtiği cümlelerin hepsi içindedir.
4. Her cevaptan sonra `save(key, state, learned)` çağırın. `state` eklentinin kendi biçimidir (en çok
   `StudyContract.MAX_STATE_CHARS` karakter); ECReader içine bakmaz, saklar ve cihazlar arasında eşitler. `learned = true`
   kelimenin kitaplardaki alt çizgisini kaldırır.

Bilinmesi gerekenler:
- İki yöntem de bekletir; ana iş parçacığında çağırmayın. Hata `StudyException` ile gelir, mesajı kullanıcıya gösterilebilir.
- ECReader yalnızca etkin çalışma eklentisine yanıt verir ve kelimelerin kendisini değiştirtmez. İzin kaynak eklentisininkinden
  ayrıdır: aynı APK iki türü de taşırsa kullanıcı ikisini ayrı etkinleştirir.
- Aynı anda tek çalışma eklentisi kullanılır, çünkü `state` başka eklentinin okuyamayacağı bir biçimdir.
- Eşitlemede kelime başına son cevap kazanır: aynı kelime iki cihazda eşitlenmeden çalışılırsa önceki cevap düşer.
- `StudyWord.addedAt`, `progress.updatedAt`'ten yeniyse kullanıcı kelimeyi son çalışmadan sonra yeniden sözlüğe eklemiştir;
  yani unutmuştur. Öğrenilmiş kelimenin altı bu durumda ECReader'da kendiliğinden yeniden çizilir.

Örnek: `calis-plugin/` (aralıklı tekrar, FSRS-6).

## Sınırlar
- Yöntemler binder iş parçacığında çağrılır; uzun süren ağ istekleri serbesttir.
- Bölüm metni en fazla `PluginContract.MAX_CHAPTER_CHARS` karakter (binder ~1 MB sınırı).
- Büyük yanıtlar (binlerce bölümlük listeler) temel sınıfta kendiliğinden sıkıştırılır.
- Sağlayıcı dışa açıktır: hesap veya sunucu kullanan eklentiler `callingPackage` denetlemelidir.
- İçerik düz metin paragraflardır; HTML gösterilmez.

## Lisans
Bu modül (`plugin-api`) **Apache-2.0** ile lisanslanmıştır ([LICENSE](LICENSE)); eklentinizi
istediğiniz lisansla, kapalı kaynak olarak da dağıtabilirsiniz. ECReader uygulaması ve
`sample-plugin` GPL-3.0-or-later'dır.

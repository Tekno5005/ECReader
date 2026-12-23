# ECReader eklenti API'si (v1)

ECReader kaynak eklentileri **ayrı uygulamalardır (APK)**. Bir eklenti, bir siteden (veya
başka bir kaynaktan) kitap arar, bölüm listesini ve bölüm metnini verir. ECReader eklenti
kodunu kendi sürecine yüklemez; eklentinin `ContentProvider`'ını çağırır ve yalnızca JSON
(düz metin) alır. Eklenti çökerse ECReader etkilenmez; eklenti ECReader'ın dosyalarına erişemez.

## Eklenti yazmak
1. Yeni bir Android uygulama modülü açın, `implementation(project(":plugin-api"))` ekleyin.
2. `SourcePluginProvider`'dan türetin ve dört yöntemi uygulayın:
   `info()`, `search(query, page)`, `novel(url)`, `chapter(url)`.
3. Manifeste sağlayıcıyı `PluginContract` belgesindeki gibi ekleyin (intent-filter
   `io.github.tekno5005.ecreader.SOURCE_PLUGIN`, meta-data `PLUGIN_API = 1`).
   Ağ kullanacaksanız eklentinin kendi manifestine `INTERNET` izni ekleyin.
4. APK'yı kurun. ECReader'da **⋮ → Eklentiler** ekranında görünür; kullanıcı etkinleştirince
   kullanılabilir. Eklentinin imzası değişirse (farklı anahtarla güncelleme) eklenti devre dışı kalır.

Örnek: `sample-plugin/` (çevrimdışı, APK içindeki kamu malı metni sunar).

## Sınırlar
- Yöntemler binder iş parçacığında çağrılır; uzun süren ağ istekleri serbesttir.
- Bölüm metni en fazla `PluginContract.MAX_CHAPTER_CHARS` karakter (binder ~1 MB sınırı).
- İçerik düz metin paragraflardır; HTML gösterilmez.

## Lisans
Bu modül (`plugin-api`) **Apache-2.0** ile lisanslanmıştır ([LICENSE](LICENSE)); eklentinizi
istediğiniz lisansla, kapalı kaynak olarak da dağıtabilirsiniz. ECReader uygulaması ve
`sample-plugin` GPL-3.0-or-later'dır.

# Manga kaynağı eklentisi

ECReader'da manga, manhwa ve webtoon okumak için ayrı bir APK. Siteleri [Mihon](https://github.com/mihonapp/mihon)
site eklentileriyle, sunucu olmadan doğrudan telefondan açar. İçinde hazır site veya mağaza adresi yoktur; site
eklentisi dosyasını kullanıcı seçer.

## Kullanım
1. APK'yı kurun, ECReader'da **⋮ → Eklentiler** ekranında "Manga kaynağı"nı etkinleştirin.
2. Kaynak ekranındaki ayar düğmesine dokunun, **Eklenti dosyası seç** ile telefondaki bir site eklentisi APK'sını gösterin.
3. Paket adını, sürümü ve imzanın SHA-256 özetini denetleyip onaylayın.

Kurulu siteler arama ekranındaki filtrede görünür; hiçbiri seçilmezse hepsi sırayla aranır. Bölümün sayfaları önce
telefona iner (aynı anda en çok 3), sonra açılır; bölüm okunurken sonraki de iner ve bunun için mobil veri de
kullanılır. Son 3 bölüm önbellekte kalır.

Eklenti sisteme kurulmaz; bu uygulamanın özel klasörüne salt okunur kopyalanır. Güncelleme aynı yolla yapılır ve
yalnızca aynı imzayla kabul edilir. Site eklentisinin kodu bu uygulamanın içinde çalışır: ECReader'ın dosyalarına
erişemez, ama internete çıkar.

## Sınırlar
- Yalnızca `tachiyomix.extensionLib` değeri 1.6 olan eklentiler çalışır.
- Cloudflare doğrulaması isteyen siteler ve şifresiz (http) bağlantılar açılmaz.
- Site eklentilerinin kendi ayar ekranları gösterilmez.
- Mihon'un 1.7 ile gelen `util.ImageDecoder` sınıfı ve `AppInfo.getMaxContentRating` yöntemi yoktur.

## Mihon'dan alınan dosyalar
`eu/kanade/tachiyomi`, `mihon` ve `tachiyomi` paketlerindeki dosyalar Mihon'un `f0c8cca` sürümündendir:

> Copyright © 2015 Javier Tomás
> Copyright © 2024 Mihon Open Source Project

Apache-2.0 ile lisanslıdır; lisans metni [MIHON-LICENSE](MIHON-LICENSE) dosyasındadır. Site eklentileri bu sınıflara
adıyla bağlandığı için paket ve sınıf adları değiştirilmedi. Değiştirilen dosyaların başında ne değiştiği yazar;
`Extensions.kt` ve `InjektBindings.kt` de Mihon'daki karşılıklarından uyarlandı. Eklentinin geri kalanı
GPL-3.0-or-later'dır.

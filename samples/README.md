# Deneme kitapları

| Dosya | İçerik | Kaynak / lisans |
|---|---|---|
| `alice.epub` | Lewis Carroll, *Alice's Adventures in Wonderland* (kapaklı EPUB 3) | Project Gutenberg eKitap #11, kamu malı. İçindeki Project Gutenberg lisans metni korunmuştur. |
| `alice-ch1-2.pdf` | Aynı kitabın I-II. bölümleri, A5, seçilebilir metinli PDF | Gutenberg metninden ECReader için üretildi; kamu malı. |

Telefona kopyalamak için (USB hata ayıklama açık olmalı):

```
adb shell mkdir -p /sdcard/Download/ECReader-ornek
adb push samples/alice.epub samples/alice-ch1-2.pdf /sdcard/Download/ECReader-ornek/
```

Sonra uygulamada **Ayarlar → Klasörler → Klasör ekle** ile `Download/ECReader-ornek` klasörünü seçin.

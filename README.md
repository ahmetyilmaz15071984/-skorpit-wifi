# İskorpit WiFi 🦂

WiFi güvenlik test araçları referans uygulaması (Android APK).
14 araç, her biri ayrı butonla, terminal komutlarıyla, 6 dilde (TR / EN / DE / FR / IT / PL).

> ⚠️ **Yasal uyarı:** Bu araçları yalnızca **kendi ağında** veya **yazılı izin aldığın** ağlarda kullan. İzinsiz erişim TCK 243–244 kapsamında suçtur. Uygulama yalnızca eğitim ve yetkili güvenlik testleri içindir; hiçbir saldırı çalıştırmaz, sadece komutları gösterir.

---

## APK nasıl oluşur (bilgisayara kurulum GEREKMEZ)

APK'yı senin yerine **GitHub Actions** derler. Yapman gereken:

1. GitHub'da yeni bir repo aç (ör. `iskorpit-wifi`).
2. Bu klasördeki **tüm dosyaları** repoya yükle (klasör yapısını koru).
3. `main` dalına push yap — ya da repo'da **Actions** sekmesi → **Build APK** → **Run workflow**.
4. Build bitince (~3–5 dk):
   - **Releases** bölümünde `iskorpit-wifi.apk` hazır olur → telefondan tıkla, indir, kur.
   - Alternatif: **Actions** → ilgili çalışma → **Artifacts** → `iskorpit-wifi-apk`.

> Telefona kurarken "Bilinmeyen kaynaklardan uygulama" iznini açman gerekebilir (debug imzalı APK).

---

## Uygulamayı değiştirmek

- Arayüz / araçlar / diller: `app/src/main/assets/index.html` (tek dosya, fotoğraf içine gömülü).
- Uygulama adı: `app/src/main/res/values/strings.xml`
- İkon: `app/src/main/res/mipmap-*/ic_launcher.png`
- Paket adı: `com.iskorpit.wifi` (`app/build.gradle` → `namespace` / `applicationId`)

Her değişiklikten sonra push yap, Actions yeni APK üretir.

## Teknik

- WebView sarmalayıcı (çevrimdışı çalışır, internet izni istemez)
- Gradle 8.7 · Android Gradle Plugin 8.5.2 · JDK 17
- minSdk 24 · targetSdk 34

## Gerçekten çalışan özellikler

- **Canlı WiFi Tarayıcı** — Android'in kendi `WifiManager` API'siyle; köke/harici karta gerek yok. Yakın ağları, kanalı, bandı, sinyal gücünü (dBm) ve şifreleme türünü gösterir. İlk taramada konum izni ister (Android bunu zorunlu tutar).
- **Termux entegrasyonu** — "Termux'u aç" butonu Termux'u başlatır; iperf3 kartındaki "Termux'ta çalıştır" butonu `iperf3 -s` throughput sunucusunu Termux'ta başlatır.
  - Bunun çalışması için Termux'ta bir kez: `~/.termux/termux.properties` içine `allow-external-apps=true` ekleyip `termux-reload-settings` çalıştır.
  - Saldırı araçları (aircrack, wifite, bettercap, reaver, hcxdumptool, hashcat) kopyalanabilir **komut referansı** olarak kalır; bunları kendi yetkili donanımında PC/Kali'de elle çalıştırırsın.

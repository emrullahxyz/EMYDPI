<p align="center">
  <img src="assets/banner.svg" alt="EMYDPI · Discord ve Roblox için yerel proxy" width="100%">
</p>

<p align="center">
  <a href="https://github.com/yigitislamoglu/EMYDPI/releases/latest"><img src="https://img.shields.io/github/v/release/yigitislamoglu/EMYDPI?style=for-the-badge&color=111111&label=S%C3%BCr%C3%BCm" alt="Son Sürüm"></a>
  <a href="https://github.com/yigitislamoglu/EMYDPI/releases"><img src="https://img.shields.io/github/downloads/yigitislamoglu/EMYDPI/total?style=for-the-badge&color=111111&label=%C4%B0ndirme" alt="Toplam İndirme"></a>
  <a href="https://github.com/yigitislamoglu/EMYDPI/stargazers"><img src="https://img.shields.io/github/stars/yigitislamoglu/EMYDPI?style=for-the-badge&color=111111&label=Y%C4%B1ld%C4%B1z" alt="Yıldız"></a>
  <img src="https://img.shields.io/badge/Platform-Windows%20%7C%20Linux%20%7C%20macOS-111111?style=for-the-badge" alt="Platformlar">
</p>

**EMYDPI**, Discord ve Roblox için yerel bir bağlantı aracıdır. Seçtiğin servislerin alan adlarını bilgisayarında çalışan bir proxy’ye yönlendirir. Kullanılabilir bağlantı yöntemleri internet sağlayıcısına ve ağ koşullarına göre değişir.

## Android 0.2.0 Beta

[**APK indir**](https://raw.githubusercontent.com/emrullahxyz/EMYDPI/refs/tags/android-v0.2.0/apk/EMYDPI-0.2.0.apk) · [Sürüm notları](https://github.com/emrullahxyz/EMYDPI/releases/tag/android-v0.2.0) · [SHA-256](https://raw.githubusercontent.com/emrullahxyz/EMYDPI/refs/tags/android-v0.2.0/apk/SHA256SUMS.txt) · [Android rehberi](https://github.com/emrullahxyz/EMYDPI/blob/android/android/README.md)

EMYDPI Android, Android 8.0 ve üzeri için root gerektirmeyen bir yerel VPN’dir. Yalnızca seçtiğin uygulamaların trafiğini işler. 0.1.0’ı bu fork’tan kurduysan APK’yı üstüne yükleyebilirsin. Discord ve Roblox seçimlerin korunur.

1. VPN kapalıyken **Uygulama seç**’e dokun, uygulama veya paket adıyla ara ve seçimini kaydet.
2. **Başlat**’a dokun ve Android’in VPN iznini onayla.
3. Uygulamadan veya bildirimden **Durdur**’a dokun. 0.2.0’da bağlantıyı başlatma sırasında da iptal edebilirsin.
4. VPN kapalıyken **Çıkar** düğmesiyle bir uygulamayı listeden kaldırabilirsin.

Android 11 emülatöründe güncelleme kurulumu, uygulama seçimi ve yerel soketle durdurma testleri geçti. Gerçek VPN bağlantısında durdurma henüz telefonda doğrulanmadı.

## Orijinal masaüstü sürümleri

| Platform | Resmî paket | Kurulum |
| --- | --- | --- |
| Windows 10 / 11 | [**EMYDPI.zip**](https://github.com/yigitislamoglu/EMYDPI/releases/latest/download/EMYDPI.zip) · 2.4.0 | [Windows](#windows) |
| Linux · systemd | [**EMYDPI-Linux.tar.gz**](https://github.com/yigitislamoglu/EMYDPI/releases/latest/download/EMYDPI-Linux.tar.gz) · 2.4.0 | [Linux](linux/README.md) |
| macOS 13+ · M serisi | [**Apple Silicon DMG**](https://github.com/yigitislamoglu/EMYDPI/releases/download/macos-2.4.0-beta.1/EMYDPI-macOS-arm64.dmg) · Beta 1 | [macOS](macos/README.md) |
| macOS 13+ · Intel | [**Intel DMG**](https://github.com/yigitislamoglu/EMYDPI/releases/download/macos-2.4.0-beta.1/EMYDPI-macOS-x86_64.dmg) · Beta 1 | [macOS](macos/README.md) |

[Son sürüm ve SHA-256 dosyası](https://github.com/yigitislamoglu/EMYDPI/releases/latest) · [Değişiklik günlüğü](CHANGELOG.md) · [Nasıl çalışır?](NASIL-CALISIR.md) · [Sorun bildir](https://github.com/yigitislamoglu/EMYDPI/issues/new/choose)

> [!WARNING]
> Masaüstü paketlerini orijinal projenin **Releases** sayfasından indir. Yorumlarda veya özel mesajlarda gönderilen PowerShell komutlarını çalıştırma. Mac betasının Apple Developer ID imzası ve noter onayı yoktur. Gatekeeper açılışı engelleyebilir.

## Windows

1. ZIP’i kalıcı bir klasöre çıkar. Uygulamayı arşivin içinden çalıştırma.
2. **EMYDPI.bat** dosyasını aç. Kurulum, seçilen servislerin `hosts` kayıtları, DNS kuralları ve zamanlanmış görev için yönetici izni ister.
3. **Discord**, **Roblox** veya ikisini seç. Yöntemi **Otomatik** bırakıp **Kur**’a bas.
4. **Çalışıyor** göründüğünde Discord veya Roblox’u tamamen kapatıp yeniden aç.

**Güncelleme** için eski sürümü durdurup kapat. Yeni paketi ayrı klasöre çıkar, oradan **Kur** veya **Onar** seçeneğini kullan. Önceki sürümde sistem DNS’ini EMYDPI ile değiştirdiysen geri almak için önce eski klasördeki **Ayarlar** bölümünü kullan. 2.4.0 kurulumda mevcut sistem DNS ayarını korur.

**Kaldırma** için **Ayarlar → EMYDPI’yi kaldır** seçeneğini kullan. Kaldırma tamamlanınca klasörü silebilirsin.

<details>
<summary>Windows arayüzünü göster</summary>

![Windows durum ekranı](assets/gui.png)

</details>

## Bağlantı sorunları

| Belirti | Kontrol |
| --- | --- |
| Discord tarayıcıda açılıyor, masaüstünde güncellemede kalıyor | **Bağlantı testi → Discord tanısı** ile son beş dakikanın özetini al. Ardından **Testi başlat** ve **Discord masaüstü güncellemesi** bölümüne bak. |
| Yerel proxy başlamıyor | Günlükte 443 portu veya çakışan uygulama uyarısı olup olmadığını kontrol et. |
| Ağ değişince diğer siteler de açılmıyor | EMYDPI’yi durdurup genel bağlantıyı kontrol et. Daha önce manuel ayarladığın DNS adreslerini değiştirmeden önce kaydet. |

HTTPS testinin geçmesi Discord’un açıldığını garanti etmez. Vodafone ve Linyit üzerinde son sürümün gerçek istemci sonuçlarını bekliyoruz. [Sorun bildirirken](https://github.com/yigitislamoglu/EMYDPI/issues/new/choose) sürüm, işletim sistemi, sağlayıcı ve takıldığın adımı belirt. Raporu paylaşmadan önce incele. Ham günlük, hesap bilgisi veya modem etiketi paylaşma.

## Bağlantı ve gizlilik

- Windows motoru yerel olarak `127.0.0.1:443` üzerinde çalışır. Otomatik mod 19 genel yöntem arasından seçim yapar ve Discord güncelleme adresleri için ek bağlantı seçenekleri kullanır.
- Windows ve Linux DNS sorgularında HTTPS üzerinden DNS’i (DoH) önceliklendirir. Yedek Quad9 sorguları şifresiz UDP kullanabilir. Windows’ta genel Cloudflare DNS ayarı isteğe bağlıdır.
- Windows sürüm kontrolü GitHub’a bağlanır. Günlükler yerel olarak tutulur. Ayrıntılar için [teknik rehbere](NASIL-CALISIR.md) bakabilirsin.
- Windows paketini doğrulamak için PowerShell’de `Get-FileHash .\EMYDPI.zip -Algorithm SHA256` çalıştır ve sonucu sürümdeki `SHA256SUMS.txt` ile karşılaştır.

## Geliştirme

Windows kaynakları depo kökünde, [Linux motoru](linux/) ve [macOS uygulaması](macos/) kendi klasörlerindedir. [Testler](tests/) yerel TLS kontrollerini ve isteğe bağlı gerçek Discord güncelleme testini içerir.

Proje Discord veya Roblox ile bağlantılı değildir. [MIT lisansı](LICENSE) © Yiğit Can İslamoğlu

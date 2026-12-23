# EMYDPI Android 0.2.0 Beta

[EMYDPI](https://github.com/yigitislamoglu/EMYDPI) 2.4.0 tabanlı deneysel Android portu. Android 8.0 veya üzerini destekler. Root, özel sertifika ve uzak VPN sunucusu gerektirmez. Her ağda erişim garantisi yoktur.

## İndir ve güncelle

[**APK indir**](https://raw.githubusercontent.com/emrullahxyz/EMYDPI/refs/tags/android-v0.2.0/apk/EMYDPI-0.2.0.apk) · [Sürüm notları](https://github.com/emrullahxyz/EMYDPI/releases/tag/android-v0.2.0) · [SHA-256](https://raw.githubusercontent.com/emrullahxyz/EMYDPI/refs/tags/android-v0.2.0/apk/SHA256SUMS.txt)

APK, ARM64, ARMv7 ve x86_64 cihazlarını destekler. Bu fork’taki 0.1.0 ile aynı test anahtarıyla imzalandı. Eski sürümü kaldırmadan güncelleyebilirsin. Discord ve Roblox seçimlerin korunur. Farklı bir anahtarla imzalanmış bir derleme yüklüyse Android üzerine kuruluma izin vermez.

## Kullanım

1. `EMYDPI-0.2.0.apk` dosyasını indir ve kur.
2. **Uygulama seç** ekranında uygulama veya paket adına göre ara, istediğin uygulamaları işaretle ve **Kaydet** düğmesine dokun. Android’in uygulama menüsünde görünen uygulamalar ile yüklü Discord ve Roblox listelenir. **Otomatik** ile başla.
3. **Başlat** düğmesine dokun. Android 13 ve üzerinde bildirim izni isteğe bağlıdır. Sonraki VPN izni zorunludur. Bu işlem mevcut başka bir VPN bağlantısını kesebilir.
4. **Yerel VPN açık** yazdığında seçtiğin uygulamaları tamamen kapatıp yeniden aç. Bu gösterge yerel tünelin durumunu bildirir. Sunucuya erişimi ayrıca dene.
5. Uygulamadan veya bildirimden **Durdur** düğmesine dokun. Bağlantı başlatılırken de iptal edebilirsin. **Yerel VPN kapalı** yazısı göründüğünde uygulama listesini düzenleyebilirsin.
6. Bir uygulamayı VPN kapsamından kaldırmak için **Çıkar** düğmesine dokun veya **Uygulama seç** ekranında işaretini kaldırıp kaydet. Bu seçim uygulamayı telefondan silmez. Liste boşsa VPN başlatılmaz.

## Trafik ve gizlilik

- Android `VpnService` yalnızca seçili uygulamaları yerel TUN arayüzüne alır. EMYDPI kendisini seçime kapatır. Seçim cihazda saklanır. Uygulama listesi başka bir yere gönderilmez.
- Seçilen uygulamaların IPv4 ve IPv6 TCP/UDP trafiğini gVisor netstack ile işler. Sunucular normal internet IP adresini görür. Trafik kaydı, uzak günlük veya analiz hizmeti yoktur.
- VPN'in sanal DNS adresine gönderilen sorgular, diğer alan adları dahil, önce Cloudflare’a (1.1.1.1), başarısız olursa Google’a (8.8.8.8) HTTPS üzerinden iletilir. Bu sağlayıcılar sorguları görür. Şifresiz yedek yoktur. Android’in katı Özel DNS modu ve uygulamaların kendi çözümleyicileri bu yolu kullanmayabilir.
- Yalnızca Discord ve/veya Roblox seçiliyken TCP 443 üzerinde bu hizmetlerin alan adları işlenir. **Başka bir uygulama seçildiğinde** bağlantı yöntemi, Discord ve Roblox dahil tüm seçili uygulamalarda görünür sunucu adı (SNI) içeren ilk TLS ClientHello kaydına uygulanır. Uygulamaların sertifika doğrulaması korunur. Sunucu adı okunamayan bağlantılar ve DNS dışındaki UDP verileri değiştirilmeden iletilir.
- Otomatik mod ilk TLS yanıtını alamazsa yeni bağlantıda sıradaki yöntemi dener. Yalnızca ilk ClientHello tekrar gönderilir. Yanıt veren yöntem alan adına göre bellekte tutulur ve VPN kapanınca unutulur.

## Sınırlar

Bu sürümde `tlsrecmid`, `splitsni`, `tlsrec`, `split2`, `tlsrec2` ve `multi` bulunur. Masaüstündeki diğer yöntemler ve bağlantı tanı ekranı taşınmadı. QUIC, gizli sunucu adı (ECH), birden çok TLS kaydına bölünmüş ClientHello ve doğrudan IP engelleri için ek işlem yapılmaz. Sesli sohbet ve oyun trafiği dahil gerçek ağ sonuçları operatöre göre değişebilir. Wi-Fi ile mobil veri arasında geçişten sonra gerekirse durdurup yeniden başlat.

## Linux x86_64 üzerinde derleme

JDK 21, Go 1.25.7 veya uyumlu yeni sürüm, Android SDK Platform 35, Build Tools 35.0.0, NDK r27d (27.3.13750724), Bash ve zip gerekir. SDK komut satırı araçları ve Go PATH üzerinde olmalıdır.

```bash
cd android
export ANDROID_HOME="$HOME/Android/Sdk"
sdkmanager "platforms;android-35" "build-tools;35.0.0" "ndk;27.3.13750724"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.3.13750724"
(cd engine && go mod download && go test -race ./... && go vet ./...)
./build.sh
```

Betik yerel bir test anahtarı oluşturur, APK’yı imzalar ve doğrular. Çıktı `build/EMYDPI-Android-debug.apk` olur. Anahtarı dağıtma. Mağaza dağıtımı için ayrı ve güvenli bir imzalama süreci kullan. Varsayılan pakette arm64-v8a, armeabi-v7a ve x86_64 bulunur. Yalnızca ARM64 için `ABIS=arm64-v8a ./build.sh` çalıştırabilirsin.

## Test

0.2.0, Android 11 emülatöründe 0.1.0 üzerine kuruldu. Arama, listeye ekleme, kaydetme ve çıkarma testleri geçti. **Durdur** düğmesi, hizmet bağlıyken hem başlatma hem çalışma durumunda yerel test soketini kapattı. Gerçek VPN bağlantısında durdurma henüz telefonda doğrulanmadı.

Go testleri alan adı sınırlarını, eksik TLS kayıtlarını, altı yöntemle gerçek yerel TLS oturumlarını, DoH yedeklemesini ve sanal TUN üzerinde çift yönlü TCP/UDP aktarımını denetler. Bunlar Discord veya Roblox’a bağlanmaz.

Derlemeden sonra yalnızca test amaçlı bir Android emülatöründe `tests/smoke.sh emulator-5554` çalıştırabilirsin. ADB ve emülatörün seri numarası gerekir. Test, internet erişimi olmayan bir örnek uygulama kurar ve uygulama seçimini değiştirir, aramayı ve çıkarmayı denetler. Sistem hizmete bağlı kalırken **Durdur** düğmesini hem başlatma aşamasında hem çalışma sırasında sınar. Gerçek VPN izni istemeden yerel soket çifti kullanır.

Cihazda kurulum için USB hata ayıklama açıksa `adb install -r build/EMYDPI-Android-debug.apk` kullanabilirsin. Önce hiçbir uygulama seçili değilken başlatma düğmesinin devre dışı olduğunu kontrol et. Ardından tek uygulama ve iki uygulamayla VPN iznini, durdurmayı ve izin iptalini dene. Discord’da mesaj, medya ve sesli görüşme ile Roblox’ta oturum açma ve oyuna giriş akışlarını ayrı ayrı denetle.

Orijinal proje [MIT lisanslıdır](../LICENSE). Go, gVisor, btree, x/sys ve x/time lisansları APK içinde `assets/licenses/` dizinindedir.

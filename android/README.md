# EMYDPI Android 0.1.0

[EMYDPI](https://github.com/yigitislamoglu/EMYDPI) 2.4.0 tabanlı deneysel Android portu. Android 8.0 veya üzerini destekler. Root, özel sertifika ve uzak VPN sunucusu gerektirmez. Her ağda erişim garantisi yoktur.

## Kullanım

1. Bu dalın kaynaklarından derlenmiş `EMYDPI-Android-debug.apk` dosyasını kur. Bu bir geliştirme paketidir. Başka bir imza ile derlenmiş eski bir kopya varsa doğrudan güncellenemez.
2. Telefonda yüklü Discord veya Roblox’u seç. İkisini de seçebilirsin. **Otomatik** ile başla.
3. **Başlat** düğmesine dokun. Android 13 ve üzerinde bildirim izni isteğe bağlıdır. Sonraki VPN izni zorunludur. Bu işlem mevcut başka bir VPN bağlantısını kesebilir.
4. **Yerel VPN açık** yazdığında seçtiğin uygulamaları tamamen kapatıp yeniden aç. Bu gösterge yerel tünelin durumunu bildirir. Sunucuya erişimi ayrıca dene.
5. Durdurmak için uygulamadaki veya bildirimdeki **Durdur** düğmesini kullan. Seçimi değiştirmeden önce durdur. Uygulama kaldırılınca kalıcı bir DNS veya hosts ayarı kalmaz.

## Trafik ve gizlilik

- Android `VpnService` ile yalnızca seçili `com.discord` ve `com.roblox.client` paketlerini yerel TUN arayüzüne alır. Tarayıcılar ve diğer uygulamalar kapsam dışındadır. EMYDPI kendi izin listesinde olmadığı için çıkış bağlantıları tekrar tünele girmez.
- Seçilen uygulamaların IPv4 ve IPv6 TCP/UDP trafiğini gVisor netstack ile işler. Sunucular normal internet IP adresini görür. Trafik kaydı, uzak günlük veya analiz hizmeti yoktur.
- VPN'in sanal DNS adresine gönderilen sorgular, diğer alan adları dahil, önce Cloudflare’a (1.1.1.1), başarısız olursa Google’a (8.8.8.8) HTTPS üzerinden iletilir. Bu sağlayıcılar sorguları görür. Şifresiz yedek yoktur. Android’in katı Özel DNS modu ve uygulamaların kendi çözümleyicileri bu yolu kullanmayabilir.
- TCP 443 üzerinde yalnızca Linux sürümündeki seçili hizmet alan adlarını taşıyan ilk TLS ClientHello kaydı işlenir. Uygulamanın uçtan uca sertifika doğrulaması korunur. Başka alan adları ve UDP verileri değiştirilmeden iletilir.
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

Go testleri alan adı sınırlarını, eksik TLS kayıtlarını, altı yöntemle gerçek yerel TLS oturumlarını, DoH yedeklemesini ve sanal TUN üzerinde çift yönlü TCP/UDP aktarımını denetler. Bunlar Discord veya Roblox’a bağlanmaz.

Cihazda kurulum için USB hata ayıklama açıksa `adb install -r build/EMYDPI-Android-debug.apk` kullanabilirsin. Önce hiçbir uygulama seçili değilken başlatma düğmesinin devre dışı olduğunu kontrol et. Ardından tek uygulama ve iki uygulamayla VPN iznini, durdurmayı ve izin iptalini dene. Discord’da mesaj, medya ve sesli görüşme ile Roblox’ta oturum açma ve oyuna giriş akışlarını ayrı ayrı denetle.

Orijinal proje [MIT lisanslıdır](../LICENSE). Go, gVisor, btree, x/sys ve x/time lisansları APK içinde `assets/licenses/` dizinindedir.

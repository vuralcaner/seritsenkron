# Şerit Senkron

🇬🇧 [English](README.md) · 🇹🇷 **Türkçe**

Ucuz Bluetooth LED şeritleri **Android / Google TV için ekran senkronlu arka ışığa** çeviren uygulama. Ek donanım gerekmiyor.

TV ekranının kenar renklerini yakalar ve şeride doğrudan Bluetooth LE ile gönderir. Telefon, hub ya da bulut kullanmaz.

> TCL C738 (Google TV) ve duoCo Strip uygulamasıyla çalışan bir RGBIC USB şerit (OC21 kontrolcü) ile geliştirildi ve test edildi.

## Özellikler
- 📺 Ekranın kenar renklerini 20 FPS'te şeride yansıtır. Yumuşak geçiş yapar, renkleri canlandırır, karanlık sahnede söner.
- 🔆 Kumandayla ayarlanan parlaklık (%50–%300)
- ⚡ TV açılınca otomatik başlar. TV kapanınca şerit söner, açılınca yanar.
- 🟩 Korumalı video katmanından gelen "boş yeşil" kareleri ayıklar, şerit yeşile boyanmaz.
- 🎮 Tamamen kumandayla kullanılabilen TV arayüzü
- 🐍 Mac/PC için Python test ve senkron scriptleri (`tools/`)

## Uyumlu donanım
**ELK-BLEDOM** çipini kullanan Bluetooth şeritlerle çalışır. Ucuz Bluetooth şeritlerin büyük kısmı bu gruba giriyor. Ayrıntılar için [PROTOCOL.tr.md](PROTOCOL.tr.md) dosyasına bakabilirsin.

### ✅ Çalışanlar
- **duoCo Strip** veya **Lotus Lantern** uygulamasıyla kontrol edilen şeritler (duoCo protokolü ELK-BLEDOM ile aynı)
- Bluetooth adı genelde `ELK-BLEDOM`, `ELK~`, `LED LIGHT STRIP` veya `XSL-` ile başlar. Farklı isimle görünenler de olabilir (örneğin `OC21`).
- USB veya 12 V adaptörle beslenmesi, düz RGB ya da RGBIC olması fark etmez.

> ⚠️ RGBIC şeritlerde bile bu kontrolcüler LED başına renk komutu kabul etmiyor. Bu yüzden bütün şerit tek renk yanar (ekranın baskın rengi).

### ❓ Belki çalışmaz
- Bazı `ELK-*` modeller bazı komutları şifreliyor (XOR). Şerit Senkron şu an bunu desteklemiyor.
- **Happy Lighting**: Bu uygulama birden fazla çip türünü kapsıyor, sonuç değişebiliyor.

### ❌ Çalışmayanlar
- Farklı protokol aileleri: **Triones / Happy Lighting, Magic Home, BanlanX**
- **Govee, Philips Hue, Tuya / Smart Life** ve Wi-Fi şeritler
- Sadece IR kumandalı şeritler (Bluetooth'u yok)
- Taramada görünüp komutlara tepki vermeyen şerit büyük ihtimalle farklı bir protokol kullanıyordur.

### Nasıl kontrol edilir
1. Ürün açıklamasına bak: **duoCo Strip** veya **Lotus Lantern** yazıyorsa büyük ihtimalle uyumludur.
2. Telefonda **nRF Connect** ile tara: Şeritte `FFF0` servisi ve altında `FFF3` görünüyorsa uyumludur.
3. En kesini: `tools/oc21_test.py` ile dene. Kırmızı, yeşil ve mavi yanıyorsa TV uygulaması da çalışır.

## Kurulum

### 1. APK'yı indir
[Releases](../../releases) sayfasından son `serit-senkron.apk` dosyasını indir.
(Ya da kendin derle: Android Studio > Build > Build APK(s).)

### 2. TV'ye kur
TV'de geliştirici seçeneklerini açman gerekiyor: Ayarlar > Sistem > Hakkında > *Android TV OS derlemesi* satırına 7 kez tıkla. Ardından **USB hata ayıklama**'yı aç.

```bash
adb connect TV_IP:5555
adb install -r serit-senkron.apk
```

### 3. Ekran yakalama izni (tek seferlik)
Android bu izni uygulamaların kendi kendine açmasına izin vermiyor. Bir kere adb ile aç:
```bash
adb shell appops set com.canervural.seritsenkron PROJECT_MEDIA allow
```
Bu izin olmadan da çalışır, ama her başlatmada onay penceresi çıkar.

Diğer iki izni uygulamadaki **İzinler** butonundan açabilirsin: *arka plandan açılma* ve *bekleme modunda açık kalma*. TV'nde bu ayar ekranları yoksa adb ile de açılabilir:
```bash
adb shell appops set com.canervural.seritsenkron SYSTEM_ALERT_WINDOW allow
adb shell dumpsys deviceidle whitelist +com.canervural.seritsenkron
```

### 4. Kullan
1. Telefondaki şerit uygulamasını kapat. Şerit aynı anda tek cihaza bağlanabiliyor.
2. **1. Şeridi bul** butonuna bas ve listeden şeridi seç.
3. **2. Senkronu başlat** butonuna bas. Sonra uygulamadan çıkıp istediğin içeriği izleyebilirsin.

## Bilinen sınırlar
- **DRM'li içerik** (Netflix, Disney+ vb.) yakalanamaz.
- **YouTube:** Bazı video formatları (genelde 4K / VP9 / AV1) TV'nin donanım video katmanında oynatılıyor ve yakalanamıyor. SmartTube gibi bir istemcide **AVC (H.264), 1080p** seçmek çoğu zaman sorunu çözüyor.
- TV üreticisinin bellek yöneticisi uzun beklemelerde uygulamayı kapatabilir. Öyle olursa TV açılınca otomatik başlatma devreye girer.

## Mac / PC araçları
```bash
pip3 install bleak mss pillow
python3 tools/oc21_test.py   # şeridi bul, protokolü dene
python3 tools/oc21_sync.py   # bilgisayar ekranını şeride yansıt
```

## Yol haritası
- [ ] ESP32 + WLED ile LED başına renk (gerçek bölgesel arka ışık)
- [ ] Uygulama içinden renk/doygunluk/yumuşaklık ayarı

## Lisans
MIT © 2026 Caner Vural

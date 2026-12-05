# OC21 / ELK-BLEDOM BLE protokolü

🇬🇧 [English](PROTOCOL.md) · 🇹🇷 **Türkçe**

Bu protokol bir OC21 kontrolcülü RGBIC şerit üzerinde test edildi. Şerit **duoCo Strip** uygulamasıyla (`wl.smartled.duoco.rgb`) kontrol ediliyordu.

## GATT
| | UUID |
|---|---|
| Servis | `0000fff0-0000-1000-8000-00805f9b34fb` |
| Yazma karakteristiği | `0000fff3-0000-1000-8000-00805f9b34fb` |

Komutlar *write without response* ile gönderilebilir. Kontrolcü aynı anda yalnızca **tek** bağlantı kabul eder.

## Çerçeve
Her komut 9 bayttır: `7E .. .. .. .. .. .. .. EF`

## Doğrulanmış komutlar
| Komut | Bayt dizisi |
|---|---|
| Aç | `7E 04 04 F0 00 01 FF 00 EF` |
| Kapat | `7E 04 04 00 00 00 FF 00 EF` |
| Renk (RGB) | `7E 00 05 03 RR GG BB 00 EF` |
| Renk (alternatif) | `7E 07 05 03 RR GG BB 10 EF` |
| Parlaklık (0–100) | `7E 04 01 LL 01 FF FF 00 EF` |

## Uygulamada görülen diğer komutlar (test edilmedi)
| Komut | Bayt dizisi |
|---|---|
| Sahne / dahili efekt | `7E 05 31 NN 07 FF FF 01 EF` |
| LED sayısı ("symphony point") | `7E 07 21 LO HI 00 FF 00 EF` |

## LED başına renk
Uygulamanın gönderdiği komutların hiçbiri tek tek LED'e ya da segmente renk aktarmıyor. RGBIC efektleri kontrolcünün içinde hazır duruyor ve uygulama sadece hangisinin oynatılacağını seçiyor. Bu yüzden ekran senkronu **tek renk** ile sınırlı.

Gerçek bölgesel arka ışık için kontrolcü yerine bir ESP32 (WLED) kullanılabilir.

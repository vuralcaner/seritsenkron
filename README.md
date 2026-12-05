# Şerit Senkron

🇬🇧 **English** · 🇹🇷 [Türkçe](README.tr.md)

Turns a cheap Bluetooth LED strip into **screen-synced bias lighting for Android / Google TV**. No extra hardware needed.

The app captures the colours at the edges of the TV screen and sends them straight to the strip over Bluetooth LE. No phone, hub or cloud is involved.

> Built and tested on a TCL C738 (Google TV) with a USB RGBIC strip (OC21 controller) that pairs with the duoCo Strip app.

## Features
- 📺 Mirrors the screen's edge colour to the strip at 20 FPS, with smooth transitions and a saturation boost. Goes dark in dark scenes.
- 🔆 Brightness adjustable with the remote (50–300 %)
- ⚡ Starts automatically when the TV turns on. The strip switches off with the TV and back on when it wakes.
- 🟩 Filters out the "empty green" frames that come from protected video layers, so the strip doesn't turn green.
- 🎮 TV interface that works fully with the remote (D-pad)
- 🐍 Python test and sync scripts for Mac/PC (`tools/`)

## Compatible hardware
Works with Bluetooth strips that use the **ELK-BLEDOM** chip, which covers a large share of cheap Bluetooth strips. Details in [PROTOCOL.md](PROTOCOL.md).

### ✅ Works
- Strips controlled with the **duoCo Strip** or **Lotus Lantern** apps (the duoCo protocol is identical to ELK-BLEDOM)
- Bluetooth names usually starting with `ELK-BLEDOM`, `ELK~`, `LED LIGHT STRIP` or `XSL-`. Other names are possible too (for example `OC21`).
- Powered by USB or a 12 V adapter; plain RGB or RGBIC

> ⚠️ Even on RGBIC strips, these controllers don't accept per-LED colour commands. The whole strip shows one colour: the dominant colour of the screen.

### ❓ May not work
- Some `ELK-*` models encrypt certain commands (XOR). Şerit Senkron doesn't support this yet.
- **Happy Lighting**: the app covers several chip families, so results vary.

### ❌ Doesn't work
- Other protocol families: **Triones / Happy Lighting, Magic Home, BanlanX**
- **Govee, Philips Hue, Tuya / Smart Life** and Wi-Fi strips
- IR-remote-only strips (no Bluetooth)
- Strips that show up in the scan but don't react to commands are most likely using a different protocol.

### How to check
1. Look at the product listing: if it says **duoCo Strip** or **Lotus Lantern**, it's most likely compatible.
2. Scan with **nRF Connect** on a phone: if the strip has service `FFF0` with characteristic `FFF3`, it's compatible.
3. Most reliable: run `tools/oc21_test.py`. If red, green and blue light up, the TV app will work.

## Installation

### 1. Download the APK
Get the latest `serit-senkron.apk` from the [Releases](../../releases) page.
(Or build it yourself: Android Studio > Build > Build APK(s).)

### 2. Install on the TV
Enable developer options on the TV: Settings > System > About > click *Android TV OS build* 7 times. Then turn on **USB debugging**.

```bash
adb connect TV_IP:5555
adb install -r serit-senkron.apk
```

### 3. Screen capture permission (one time)
Android doesn't let apps grant this permission to themselves. Allow it once with adb:
```bash
adb shell appops set com.canervural.seritsenkron PROJECT_MEDIA allow
```
The app also works without it, but a consent dialog appears every time capture starts.

The other two permissions, *start from background* and *stay alive in standby*, can be opened from the **İzinler** (Permissions) button in the app. If your TV lacks those settings screens, use adb:
```bash
adb shell appops set com.canervural.seritsenkron SYSTEM_ALERT_WINDOW allow
adb shell dumpsys deviceidle whitelist +com.canervural.seritsenkron
```

### 4. Use
1. Close the strip's phone app. The controller accepts only one connection at a time.
2. Press **1. Şeridi bul** (Find strip) and pick your strip from the list.
3. Press **2. Senkronu başlat** (Start sync). You can then leave the app and watch anything.

> The app's interface is in Turkish.

## Known limitations
- **DRM-protected content** (Netflix, Disney+ etc.) can't be captured.
- **YouTube:** some video formats (usually 4K / VP9 / AV1) play on the TV's hardware video layer and can't be captured. In a client such as SmartTube, choosing **AVC (H.264), 1080p** usually fixes this.
- The TV maker's memory manager may kill the app during long standby. If that happens, auto-start brings it back when the TV turns on.

## Mac / PC tools
```bash
pip3 install bleak mss pillow
python3 tools/oc21_test.py   # find the strip, try the protocol
python3 tools/oc21_sync.py   # mirror your computer screen to the strip
```

## Roadmap
- [ ] Per-LED colour with ESP32 + WLED (true zoned bias lighting)
- [ ] In-app colour / saturation / smoothing settings
- [ ] English interface

## License
MIT © 2026 Caner Vural

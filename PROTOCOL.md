# OC21 / ELK-BLEDOM BLE protocol

🇬🇧 **English** · 🇹🇷 [Türkçe](PROTOCOL.tr.md)

Tested on an RGBIC strip with an OC21 controller, normally controlled by the **duoCo Strip** app (`wl.smartled.duoco.rgb`).

## GATT
| | UUID |
|---|---|
| Service | `0000fff0-0000-1000-8000-00805f9b34fb` |
| Write characteristic | `0000fff3-0000-1000-8000-00805f9b34fb` |

Commands can be sent as *write without response*. The controller accepts only **one** connection at a time.

## Frame
Every command is 9 bytes: `7E .. .. .. .. .. .. .. EF`

## Verified commands
| Command | Bytes |
|---|---|
| On | `7E 04 04 F0 00 01 FF 00 EF` |
| Off | `7E 04 04 00 00 00 FF 00 EF` |
| Colour (RGB) | `7E 00 05 03 RR GG BB 00 EF` |
| Colour (alternative) | `7E 07 05 03 RR GG BB 10 EF` |
| Brightness (0–100) | `7E 04 01 LL 01 FF FF 00 EF` |

## Other commands seen in the app (untested)
| Command | Bytes |
|---|---|
| Scene / built-in effect | `7E 05 31 NN 07 FF FF 01 EF` |
| LED count ("symphony point") | `7E 07 21 LO HI 00 FF 00 EF` |

## Per-LED colour
None of the commands the app sends carries colour for individual LEDs or segments. The RGBIC effects live inside the controller, and the app only picks which one to play. That's why screen sync is limited to **one colour**.

For true zoned bias lighting, the controller can be replaced with an ESP32 running WLED.

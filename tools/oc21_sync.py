#!/usr/bin/env python3
"""
OC21 ekran senkronu (prototip) - ekranin kenar renklerini seride yansitir.

Kurulum:   pip3 install bleak mss pillow
Calistir:  python3 oc21_sync.py              (ilk seferde cihaz secersin)
           python3 oc21_sync.py <ADRES>      (sonraki seferler)

macOS: Terminal'e Sistem Ayarlari > Gizlilik ve Guvenlik > Ekran Kaydi izni ver.
Telefondaki duoCo uygulamasini kapat (serit tek cihaza baglanir).
Durdurmak icin Ctrl+C.
"""
import asyncio
import colorsys
import sys
import time

import mss
from PIL import Image
from bleak import BleakClient, BleakScanner

CHAR = "0000fff3-0000-1000-8000-00805f9b34fb"

FPS = 20            # saniyede gonderim
SMOOTH = 0.35       # 0-1, kucuk = daha yumusak gecis
SAT_BOOST = 1.4     # renk doygunlugu carpani
MIN_DELTA = 4       # bu kadar degismediyse gonderme
BLACK_LEVEL = 12    # bunun alti siyah sayilir (sahne karariminda serit soner)


def cmd_color(r, g, b):
    return bytes([0x7E, 0x00, 0x05, 0x03, r, g, b, 0x00, 0xEF])


POWER_ON = bytes([0x7E, 0x04, 0x04, 0xF0, 0x00, 0x01, 0xFF, 0x00, 0xEF])


def edge_color(img: Image.Image):
    """Ekrani kucult, sadece kenar seridindeki piksellerin ortalamasini al."""
    small = img.resize((32, 18), Image.BILINEAR)
    px = small.load()
    w, h = small.size
    border = 3
    tot = [0, 0, 0]
    n = 0
    for y in range(h):
        for x in range(w):
            if x < border or x >= w - border or y < border or y >= h - border:
                p = px[x, y]
                tot[0] += p[0]; tot[1] += p[1]; tot[2] += p[2]
                n += 1
    r, g, b = (c / n for c in tot)
    hh, ss, vv = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
    ss = min(1.0, ss * SAT_BOOST)
    r, g, b = colorsys.hsv_to_rgb(hh, ss, vv)
    return r * 255, g * 255, b * 255


async def pick_device():
    print("Taraniyor (8 sn)...")
    found = await BleakScanner.discover(timeout=8.0, return_adv=True)
    rows = sorted(((adv.rssi, a, d.name or adv.local_name or "") for a, (d, adv) in found.items()), reverse=True)
    for i, (rssi, a, name) in enumerate(rows):
        print(f"[{i:2}] {rssi:4} dBm  {a}  {name!r}")
    return rows[int(input("Serit hangisi? ").strip())][1]


async def main():
    addr = sys.argv[1] if len(sys.argv) > 1 else await pick_device()
    print(f"Adres: {addr}  (sonra: python3 oc21_sync.py {addr})")
    async with BleakClient(addr) as client:
        await client.write_gatt_char(CHAR, POWER_ON, response=False)
        cur = [0.0, 0.0, 0.0]
        last_sent = (-99, -99, -99)
        period = 1 / FPS
        with mss.mss() as sct:
            mon = sct.monitors[1]
            print("Senkron basladi. Ctrl+C ile dur.")
            while True:
                t0 = time.perf_counter()
                shot = sct.grab(mon)
                img = Image.frombytes("RGB", shot.size, shot.bgra, "raw", "BGRX")
                target = edge_color(img)
                cur = [c + (t - c) * SMOOTH for c, t in zip(cur, target)]
                out = tuple(int(max(0, min(255, c))) for c in cur)
                if max(out) < BLACK_LEVEL:
                    out = (0, 0, 0)
                if max(abs(a - b) for a, b in zip(out, last_sent)) >= MIN_DELTA:
                    await client.write_gatt_char(CHAR, cmd_color(*out), response=False)
                    last_sent = out
                await asyncio.sleep(max(0, period - (time.perf_counter() - t0)))


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        print("\nDurduruldu.")

#!/usr/bin/env python3
"""
OC21 / duoCo Strip LED kontrolcu protokol testi.

Kurulum (Mac):  pip3 install bleak
Calistirma:     python3 oc21_test.py

1) Yakindaki BLE cihazlari tarar, OC21'i bulmaya calisir.
2) Baglanir, servis/karakteristikleri listeler.
3) BLEDOM ailesinin bilinen komutlariyla kirmizi / yesil / mavi / parlaklik dener.
Hangi adimda seridin tepki verdigini not al ve ciktiyi bana gonder.

Not: Telefondaki duoCo uygulamasini kapat; serit ayni anda tek cihaza baglanir.
"""
import asyncio
import sys
from bleak import BleakScanner, BleakClient

KNOWN_WRITE_CHARS = [
    "0000fff3-0000-1000-8000-00805f9b34fb",  # ELK-BLEDOM / Lotus Lantern
    "0000ffe1-0000-1000-8000-00805f9b34fb",
    "0000ffd9-0000-1000-8000-00805f9b34fb",
]


def color_v1(r, g, b):
    return bytes([0x7E, 0x00, 0x05, 0x03, r, g, b, 0x00, 0xEF])


def color_v2(r, g, b):
    return bytes([0x7E, 0x07, 0x05, 0x03, r, g, b, 0x10, 0xEF])


def brightness(pct):
    return bytes([0x7E, 0x04, 0x01, pct, 0x01, 0xFF, 0xFF, 0x00, 0xEF])


POWER_ON = bytes([0x7E, 0x04, 0x04, 0xF0, 0x00, 0x01, 0xFF, 0x00, 0xEF])


async def pick_device():
    print("Taraniyor (8 sn)...")
    found = await BleakScanner.discover(timeout=8.0, return_adv=True)
    rows = []
    for addr, (dev, adv) in found.items():
        name = dev.name or adv.local_name or ""
        rows.append((adv.rssi, addr, name, adv.service_uuids))
    rows.sort(reverse=True)
    for i, (rssi, addr, name, uuids) in enumerate(rows):
        flag = "  <-- ?" if any(k in name.upper() for k in ("OC", "ELK", "BLEDOM", "LED", "DUO")) else ""
        print(f"[{i:2}] {rssi:4} dBm  {addr}  {name!r}  {uuids}{flag}")
    sel = input("\nSerit hangisi? Numara gir: ").strip()
    return rows[int(sel)][1], rows[int(sel)][2]


async def main():
    addr, name = await pick_device()
    print(f"\nBaglaniliyor: {name} {addr}")
    async with BleakClient(addr) as client:
        writable = []
        print("\n--- GATT ---")
        for svc in client.services:
            print(f"Servis {svc.uuid}")
            for ch in svc.characteristics:
                print(f"   char {ch.uuid}  {ch.properties}")
                if "write" in ch.properties or "write-without-response" in ch.properties:
                    writable.append(ch)

        target = next((c for c in writable if c.uuid.lower() in KNOWN_WRITE_CHARS), None)
        if target is None and writable:
            target = writable[0]
        if target is None:
            print("Yazilabilir karakteristik yok, ciktiyi bana gonder.")
            return
        print(f"\nKomutlar {target.uuid} karakteristigine yaziliyor.")
        resp = "write" in target.properties

        async def send(label, data):
            print(f"{label:<28} {data.hex(' ')}")
            await client.write_gatt_char(target, data, response=resp)
            await asyncio.sleep(2.5)

        await send("Ac", POWER_ON)
        for ver, fn in (("v1", color_v1), ("v2", color_v2)):
            await send(f"[{ver}] KIRMIZI", fn(255, 0, 0))
            await send(f"[{ver}] YESIL", fn(0, 255, 0))
            await send(f"[{ver}] MAVI", fn(0, 0, 255))
        await send("Parlaklik %10", brightness(10))
        await send("Parlaklik %100", brightness(100))
        print("\nBitti. Hangi satirlarda serit tepki verdi?")


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        sys.exit(0)

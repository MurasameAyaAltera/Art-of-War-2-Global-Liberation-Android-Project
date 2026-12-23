#!/usr/bin/env python3
"""Aktifkan Mode Siege AI komputer untuk Missile Launcher (tipe 13).

Akar bug (2026-12-23, jar s6m): jalur siege komputer asli di h.k()Z menolak unit
bila ambang t[u[4]+tipe] <= 1. Blok short ke-4 resource `a` (19 entri, satu per
tipe unit) hanya berisi nilai positif untuk Sniper tipe 4 (=10) dan Rhino
tipe 10 (=200); Missile Launcher tipe 13 = -1 (nonaktif, warisan masa unit ini
khusus pemain), jadi Missile Launcher musuh tidak pernah siege apa pun
target/jaraknya. Sniper/Rhino hijau normal karena ambangnya positif.

Perbaikan: entri 13 -1 -> 10 (meniru Sniper: siege bila target terlihat dalam
Q[1][13]=8 petak dan total HP musuh dalam 5 petak dari tujuan >= 10, atau
target bangunan/dinding). AutoSiege pemain (zs, saklar OPTIONS) tidak disentuh;
musuh tidak bergantung saklar pemain. Keluar siege mengikuti cabang asli
(mask tipe 14/15/16, target hilang/jarak > Q[3][16]=13).

Format resource `a`: 139 blok byte (u16 panjang byte + data), lalu 9 blok short
(u16 jumlah short + data little-endian). Script mem-parse struktur itu dan
gagal keras bila blok ke-4 tidak persis seperti yang diharapkan (termasuk bila
sudah dijalankan: entri 13 sudah 10).

Jalankan SEKALI: python3 EnemySiegeRes.py app/src/main/resources/a
"""
import struct
import sys

p = sys.argv[1]
d = open(p, 'rb').read()
pos = 0
for _ in range(139):                      # blok byte
    n = d[pos] | (d[pos + 1] << 8)
    pos += 2 + n
blocks = []
while pos < len(d):                       # blok short
    n = struct.unpack('<H', d[pos:pos + 2])[0]
    blocks.append((pos, list(struct.unpack('<%dh' % n, d[pos + 2:pos + 2 + 2 * n]))))
    pos += 2 + 2 * n
assert pos == len(d) and len(blocks) == 9, "struktur resource a tidak cocok"
off, blk4 = blocks[4]
expected = [-1, -1, -1, -1, 10, -1, -1, -1, -1, -1, 200,
            -1, -1, -1, -1, -1, -1, -1, -1]
assert blk4 == expected, "blok short ke-4 tidak cocok / patch sudah dijalankan: %r" % (blk4,)
at = off + 2 + 13 * 2                     # entri tipe 13 (Missile Launcher)
assert d[at:at + 2] == b'\xff\xff'
out = bytearray(d)
out[at:at + 2] = struct.pack('<h', 10)
open(p, 'wb').write(out)
print("ok: ambang siege AI Missile Launcher (blok short 4 entri 13, offset %d) -1 -> 10" % at)

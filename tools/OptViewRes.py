#!/usr/bin/env python3
"""Tambah 2 item menu ke layar OPTIONS (di=11) di resource /a: id 100 (VIEW SMOOTH/SHARP) dan id 101 (BRIGHT n),
tepat di bawah id 126 (ADVANCED SFX), di atas id 22 (GRAPHICS). Jalankan SEKALI: python3 OptViewRes.py app/src/main/resources/a"""
import sys
p = sys.argv[1]
d = open(p, 'rb').read()
pos = 0; blocks = []
for k in range(139):
    n = d[pos] | (d[pos + 1] << 8); pos += 2
    blocks.append(bytearray(d[pos:pos + n])); pos += n
tail = d[pos:]
items, offs, act = blocks[80], blocks[81], blocks[83]
s, e = offs[11], offs[12]
lst = list(items[s:e])
assert lst == [121, 20, 117, 126, 22] and 100 not in items and 101 not in items, "struktur tidak cocok / patch sudah dijalankan"
i = s + lst.index(126)
items.insert(i + 1, 100); items.insert(i + 2, 101)
for di in range(12, len(offs)):
    offs[di] += 2
act[100] = 0xF8; act[101] = 0xF8          # rantai item mod di e.a(B)V
out = bytearray()
for b in blocks:
    out += bytes([len(b) & 255, len(b) >> 8]) + b
out += tail
assert sum(len(b) for b in blocks) + 278 <= 5500 + 278
open(p, 'wb').write(out)
print("ok: OPTIONS di=11 sekarang", list(items[offs[11]:offs[12]]))

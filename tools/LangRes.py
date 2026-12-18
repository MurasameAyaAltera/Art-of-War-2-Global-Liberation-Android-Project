#!/usr/bin/env python3
"""Tambah item id 103 (LANGUAGE/BAHASA) ke layar OPTIONS (di=11) di resource /a, tepat sesudah id 22 (GRAPHICS).
Jalankan SEKALI: python3 tools/LangRes.py app/src/main/resources/a"""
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
assert lst == [121, 20, 117, 126, 100, 101, 102, 22] and 103 not in items, "struktur tidak cocok / patch sudah dijalankan"
items.insert(e, 103)
for di in range(12, len(offs)):
    offs[di] += 1
act[103] = 0xF8
out = bytearray()
for b in blocks:
    out += bytes([len(b) & 255, len(b) >> 8]) + b
out += tail
open(p, 'wb').write(out)
print("ok: OPTIONS di=11 sekarang", list(items[offs[11]:offs[12]]))

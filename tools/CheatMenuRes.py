#!/usr/bin/env python3
"""Tambah item menu id 81 (CHEAT) tepat di bawah id 80 (STATUS MODIFIER) pada daftar Pause (di=1) di resource /a.
Format /a: 139 blok [len LE16][data]. Blok 80 = id item semua layar; blok 81 = offset awal daftar tiap layar (di) di blok 80.
Blok 83[81] disalin dari 83[80] (aksi -8) supaya e.a(B)V meneruskan id 81 ke rantai mod.
Jalankan SEKALI: python3 CheatMenuRes.py app/src/main/resources/a   (gagal keras bila sudah dijalankan / struktur beda)."""
import sys
p = sys.argv[1]
d = open(p, 'rb').read()
pos = 0; blocks = []
for k in range(139):
    n = d[pos] | (d[pos + 1] << 8); pos += 2
    blocks.append(bytearray(d[pos:pos + n])); pos += n
tail = d[pos:]
items, offs = blocks[80], blocks[81]
s, e = offs[1], offs[2]                      # daftar Pause (di=1)
lst = list(items[s:e])
assert lst.count(80) == 1 and 81 not in items, "struktur tidak cocok / patch sudah dijalankan"
i80 = s + lst.index(80)
items.insert(i80 + 1, 81)
act = blocks[83]                              # blok 83: id item -> kode aksi untuk e.a(B)V (-8 = rantai item mod: 20/117/80/126; 255 = tidak ada aksi)
assert act[80] == 0xF8 and act[81] == 0xFF, "blok 83 tidak cocok"
act[81] = act[80]
for di in range(2, len(offs)):               # daftar sesudah Pause bergeser +1
    offs[di] += 1
out = bytearray()
for b in blocks:
    out += bytes([len(b) & 255, len(b) >> 8]) + b
out += tail
assert sum(len(b) for b in blocks) + 278 <= 5500 + 278, "melebihi bZ (5500)"
open(p, 'wb').write(out)
print("ok: Pause di=1 sekarang", list(items[s:e + 1]))

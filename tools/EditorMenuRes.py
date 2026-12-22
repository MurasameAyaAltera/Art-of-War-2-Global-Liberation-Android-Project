#!/usr/bin/env python3
"""Tambah item id 131 (MAP EDITOR) ke layar CUSTOM GAME (di=6) di resource /a, tepat di atas
RECORD (130), dan perpanjang blok 83 satu byte 255 (id 131 tanpa aksi native: barisnya selalu
ditelan rmn.newGame, lihat tools/EditorMenuPatch.java). Pasangan teks: s0[131] "Map Editor"
(0/s0) / "Editor Peta" (1/s0, tabel tools/MakeLangId.py).
Jalankan SEKALI di atas resource s6i: python3 tools/EditorMenuRes.py app/src/main/resources/a"""
import sys
p = sys.argv[1]
d = open(p, 'rb').read()
pos = 0; blocks = []
for k in range(139):
    n = d[pos] | (d[pos + 1] << 8); pos += 2
    blocks.append(bytearray(d[pos:pos + n])); pos += n
tail = d[pos:]
items, offs, act = blocks[80], blocks[81], blocks[83]
s, e = offs[6], offs[7]
assert list(items[s:e]) == [14, 128, 129, 130], ("CUSTOM GAME tidak cocok / patch sudah dijalankan", list(items[s:e]))
assert 131 not in items, "id 131 sudah dipakai"
assert len(act) == 131 and act[128] == act[129] == act[130] == 255, ("blok 83 tidak cocok", len(act), list(act[128:]))
assert max(offs) < 127, "offset blok 81 akan melewati byte bertanda"
items.insert(e - 1, 131)            # sebelum RECORD (130)
for di in range(7, len(offs)):
    offs[di] += 1
act.append(255)                     # id 131: tanpa aksi native
out = bytearray()
for b in blocks:
    out += bytes([len(b) & 255, len(b) >> 8]) + b
out += tail
open(p, 'wb').write(out)
print("ok: CUSTOM GAME di=6 sekarang", list(items[offs[6]:offs[7]]), "len(83)=", len(act))

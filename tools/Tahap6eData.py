#!/usr/bin/env python3
"""Tahap 6e: tambal resource `a` (data game). Jalankan SEKALI: python3 Tahap6eData.py app/src/main/resources/a
 1. Blok 131 (batas jumlah bangunan per rank, dibaca e.A): [10,25,51] -> [10,25,101] (General of Army).
 2. Grup tabel pendek ke-3 (ambang kelas warna Peta Besar, dibaca e.X lewat aj[ak[3]+i]):
    [-101,-51,-1,0,50,100,123,124,125,126,127,1000,1000,1100,1200]
 -> [-201,-101,-1,0,100,200,223,224,225,226,227,1000,1000,1100,1200]
    (id bangunan -200..-1, unit 1..200, kode terrain digeser +100 oleh Tahap 4a, penanda kabut -201)."""
import sys, struct
p = sys.argv[1]
d = bytearray(open(p, 'rb').read())
pos = 0; off131 = None
for k in range(139):
    n = d[pos] | (d[pos + 1] << 8); pos += 2
    if k == 131: off131 = pos; n131 = n
    pos += n
assert n131 == 3 and list(d[off131:off131 + 3]) == [10, 25, 51], "blok 131 tidak cocok / sudah dipatch"
d[off131 + 2] = 101
q = pos
for g in range(9):
    n = d[q] | (d[q + 1] << 8); q += 2
    if g == 3:
        old = list(struct.unpack('<%dh' % n, bytes(d[q:q + 2 * n])))
        assert old == [-101, -51, -1, 0, 50, 100, 123, 124, 125, 126, 127, 1000, 1000, 1100, 1200], "grup 3 tidak cocok / sudah dipatch"
        new = [-201, -101, -1, 0, 100, 200, 223, 224, 225, 226, 227, 1000, 1000, 1100, 1200]
        d[q:q + 2 * n] = struct.pack('<%dh' % n, *new)
        break
    q += 2 * n
open(p, 'wb').write(d)
print("ok: blok131 ->", list(d[off131:off131 + 3]), "| grup3 ->", new)

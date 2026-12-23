#!/usr/bin/env python3
"""Rename menu SELECT MAP -> CUSTOM MAP (0.1.9).

Satu string s0[14] dipakai dua tempat: baris pertama menu CUSTOM GAME
(di=6, blok 80 resource `a` = [14,128,129,131,130]) dan judul layar daftar
petanya (aksi blok 83[14]=7 membuka di=7; judul digambar e.h/e.g dari
blok 82[di], dan blok 82[7]=14). Jadi cukup ganti s0[14] di kedua bahasa:
EN "Select Map" -> "Custom Map", ID "Pilih Peta" -> "Peta Kustom"
(konsisten "Kampanye Kustom"/"Game Kustom"). Teks bantuan t0[10] yang
menyebut bagian 'Select Map' ikut disesuaikan jadi 'Custom Map' di kedua
bahasa (tabel ID-nya di tools/MakeLangId.py T0[10], S0[14]='Peta Kustom').

Format s0/t0: item pipe-separated latin1 (s0 133 item, t0 190 item).
Script mem-parse, assert nilai lama persis, dan gagal keras bila sudah
diganti / struktur tidak cocok; item lain tidak disentuh.

Jalankan SEKALI: python3 tools/RenameCustomMapRes.py app/src/main/resources
"""
import sys

R = sys.argv[1] if len(sys.argv) > 1 else 'app/src/main/resources'

# (file, jumlah item, indeks, nilai lama persis / None, nilai baru / None)
# s0: ganti item utuh. t0: ganti satu-satunya kemunculan 'Select Map' di item 10.
EDITS = [
    ('0/s0', 133, 14, 'Select Map', 'Custom Map'),
    ('1/s0', 133, 14, 'Pilih Peta', 'Peta Kustom'),
    ('0/t0', 190, 10, None, None),
    ('1/t0', 190, 10, None, None),
]

planned = []
for name, count, idx, old, new in EDITS:
    items = open(f'{R}/{name}', 'rb').read().decode('latin1').split('|')
    assert len(items) == count, (name, 'jumlah item', len(items), 'harap', count)
    if old is not None:
        assert items[idx] == old, (name, idx, 'tidak cocok / sudah diganti', items[idx])
        items[idx] = new
    else:
        assert items[idx].count('Select Map') == 1, \
            (name, idx, 'kemunculan Select Map', items[idx].count('Select Map'))
        assert 'Custom Map' not in items[idx], (name, idx, 'sudah diganti')
        items[idx] = items[idx].replace('Select Map', 'Custom Map')
    assert '|' not in items[idx]
    planned.append((name, '|'.join(items).encode('latin1')))

for name, data in planned:            # tulis hanya sesudah semua assert lolos
    open(f'{R}/{name}', 'wb').write(data)
    print(f'ok: {name} item {dict((n, i) for n, c, i, o, w in EDITS)[name]} diganti, {len(data)} byte')
print("ok: SELECT MAP -> CUSTOM MAP / Pilih Peta -> Peta Kustom (+ t0[10] 'Custom Map')")

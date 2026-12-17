#!/usr/bin/env python3
"""Buat ikon menu perintah unit (HUD kotak kanan) dari lembar ikon ASLI game.

Sumber: app/src/main/resources/i0, indeks 56 (warna) + 57 (topeng/alfa), 275x31.
Warna ikon tunggal e8d6ff, alfa = topeng 57 (sudah antialias dari game).
Keluaran (nama sama dengan yang dimuat Touch.ICON_FILES): app/src/main/assets/hud/
  cmd_1_select, cmd_3_move, cmd_7_siege, cmd_7_cancel, cmd_9_fire
Ukuran tampil mengikuti PNG 3x (HudOverlay menggambar ke rect berukuran PNG 3x; @1x hanya mengganti piksel sumber).
PNG 3x = crop diperbesar Lanczos (SCALE) -> mode SHARP.
TIDAK ada berkas @1x untuk cmd_* dan sk_*: HudOverlay.tryOneX memakai PNG 3x ini sendiri sebagai sumber SMOOTH
(nearest 2x + bilinear). Dicoba dan ditolak: @1x resample non-integer (bergerigi), @1x piksel asli (halo kotak, X berbintik).

Pakai (dari root repo):  python3 tools/MakeCmdIcons.py [skala=1.25]
Butuh: Pillow, numpy.
"""
import io, math, os, sys
import numpy as np
from PIL import Image

SCALE = float(sys.argv[1]) if len(sys.argv) > 1 else 1.25
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
I0 = os.path.join(ROOT, "app/src/main/resources/i0")
OUT = os.path.join(ROOT, "app/src/main/assets/hud")

# kotak di lembar 57 (x, y, w, h); margin (kiri, atas, kanan, bawah) = piksel antialias di luar kotak.
# Semua margin 1: dicek tidak menyentuh ikon tetangga (kolom x=152 milik ikon lain; move berakhir x=150, halo di 151).
ICONS = {
    "cmd_1_select": ((143, 1, 13, 13), (1, 1, 1, 1)),    # kotak dengan 4 sudut
    "cmd_3_move":   ((135, 15, 16, 16), (1, 1, 1, 1)),   # bendera + busur
    "cmd_7_siege":  ((158, 17, 15, 13), (1, 1, 1, 1)),   # panah keluar (belum siege -> masuk siege)
    "cmd_7_cancel": ((116, 15, 17, 15), (1, 1, 1, 1)),   # panah masuk (sudah siege -> batal)
    "cmd_9_fire":   ((158, 1, 15, 15), (1, 1, 1, 1)),    # bidik
}
COLOR = (0xE8, 0xD6, 0xFF)


def read_record(idx):
    d = open(I0, "rb").read()
    p = 0; i = 0
    while p + 3 <= len(d):
        n = int.from_bytes(d[p:p + 3], "big"); p += 3
        if i == idx:
            return Image.open(io.BytesIO(d[p:p + n]))
        p += n; i += 1
    raise SystemExit("i0 indeks %d tidak ada" % idx)


def curve(a):
    # kurva alfa ringan: tepi lebih tegas tanpa menghilangkan antialias
    return np.clip(1.15 * a - 0.05, 0.0, 1.0)


def render(mask_crop, w, h):
    im = Image.fromarray(np.uint8(mask_crop), "L").resize((w, h), Image.LANCZOS)
    a = curve(np.asarray(im, dtype=np.float32) / 255.0)
    rgba = np.zeros((h, w, 4), np.uint8)
    rgba[..., 0], rgba[..., 1], rgba[..., 2] = COLOR
    rgba[..., 3] = np.uint8(np.round(a * 255))
    return Image.fromarray(rgba, "RGBA")


def main():
    PAD = 4   # lembar hanya 31 baris; padding nol supaya margin atas/bawah simetris
    mask = np.pad(np.asarray(read_record(57).convert("L")), PAD)
    os.makedirs(OUT, exist_ok=True)
    for name, ((x, y, w, h), (ml, mt, mr, mb)) in ICONS.items():
        x0, y0, x1, y1 = x - ml + PAD, y - mt + PAD, x + w + mr + PAD, y + h + mb + PAD
        crop = mask[y0:y1, x0:x1]
        cw, ch = crop.shape[1], crop.shape[0]
        w1, h1 = math.ceil(cw * SCALE), math.ceil(ch * SCALE)
        big = render(crop, 3 * w1, 3 * h1)
        big.save(os.path.join(OUT, name + ".png"))
        print(name, "sumber", (cw, ch), "-> 3x", (3 * w1, 3 * h1))


if __name__ == "__main__":
    main()

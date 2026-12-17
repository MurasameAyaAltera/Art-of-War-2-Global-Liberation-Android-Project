#!/usr/bin/env python3
"""Buat 3 ikon menu bangunan (HUD kotak kanan) dari glyph ASLI game.

Sumber: tools/orig/i0_original (i0 ASLI, masih memuat glyph mata "-1" dan "i-0" di dasar panel menu bangunan;
app/src/main/resources/i0 sudah menghapusnya, bagian 78). Lembar indeks 57 = topeng/alfa 275x31 (antialias bawaan game).
Warna ikon tunggal e8d6ff (sama dengan cmd_* / sk_*).
Keluaran (nama sama dengan Touch.BLD_ICON_FILES): app/src/main/assets/hud/
  bld_0_info (huruf i), bld_1_rally (mata), bld_3_destroy (silang)
PNG 3x saja (tanpa @1x; HudOverlay.tryOneX memakai PNG ini sebagai sumber SMOOTH, bagian 82.3/83).

Pakai (dari root repo):  python3 tools/MakeBldIcons.py
Butuh: Pillow, numpy.
"""
import io, math, os
import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
I0 = os.path.join(ROOT, "tools/orig/i0_original")
OUT = os.path.join(ROOT, "app/src/main/assets/hud")
COLOR = (0xE8, 0xD6, 0xFF)

# (x0, y0, x1, y1) inklusif pada lembar 57, SUDAH termasuk 1 px antialias; skala per ikon (tinggi tampil ~14 px game)
ICONS = {
    "bld_0_info":    ((84, 23, 88, 29), 2.0),    # huruf i (dot + batang + kaki), tanpa "-0"
    "bld_1_rally":   ((85, 16, 93, 22), 2.0),    # mata, tanpa "-1"
    "bld_3_destroy": ((106, 13, 114, 21), 1.55), # silang
}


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
    # glyph asli sangat kecil (3x5..9x9): kurva lebih tegas + BICUBIC (Lanczos menimbulkan halo/ringing persegi)
    return np.clip(1.8 * a - 0.35, 0.0, 1.0)


def render(crop, w, h):
    im = Image.fromarray(np.uint8(crop), "L").resize((w, h), Image.BICUBIC)
    a = curve(np.asarray(im, dtype=np.float32) / 255.0)
    rgba = np.zeros((h, w, 4), np.uint8)
    rgba[..., 0], rgba[..., 1], rgba[..., 2] = COLOR
    rgba[..., 3] = np.uint8(np.round(a * 255))
    return Image.fromarray(rgba, "RGBA")


def main():
    mask = np.asarray(read_record(57).convert("L"))
    os.makedirs(OUT, exist_ok=True)
    for name, ((x0, y0, x1, y1), scale) in ICONS.items():
        crop = mask[y0:y1 + 1, x0:x1 + 1]
        ch, cw = crop.shape
        w1, h1 = math.ceil(cw * scale), math.ceil(ch * scale)
        big = render(crop, 3 * w1, 3 * h1)
        big.save(os.path.join(OUT, name + ".png"))
        print(name, "sumber", (cw, ch), "-> 3x", (3 * w1, 3 * h1))


if __name__ == "__main__":
    main()

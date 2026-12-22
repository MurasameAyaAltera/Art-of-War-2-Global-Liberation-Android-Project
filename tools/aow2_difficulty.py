#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
aow2_difficulty.py - Export / Import pengaturan Difficulty untuk
Art of War 2 - Global Liberation (JAR mod dengan kelas `zd`).

Perintah:
  export   JAR [-o FILE.json]          baca pengaturan dari JAR -> JSON
  
  import   JAR JSON|preset [-o OUT]    tulis pengaturan JSON ke salinan JAR
  
  template {current|rebalance} [-o F]  buat JSON contoh tanpa JAR

Example:
python aow2_difficulty.py export  game.jar -o difficulty.json

python aow2_difficulty.py import  game.jar difficulty.json -o game_baru.jar

python aow2_difficulty.py import  game.jar rebalance

python aow2_difficulty.py template current -o contoh.json

Command:
python aow2_difficulty.py export "Art of War 2 - Global Liberation EN.jar" -o difficulty.json

python aow2_difficulty.py import "Art of War 2 - Global Liberation EN.jar" difficulty.json -o aow2_gl_rebalance.jar

Hanya butuh Python 3.6+ (tanpa library tambahan, tanpa JDK).
JAR asli tidak pernah ditimpa; hasil import selalu ke file baru.
"""
import argparse
import copy
import hashlib
import json
import os
import struct
import sys
import zipfile

FORMAT = "aow2-difficulty/1"
MARK = "AOW2DIFF1:"          # penanda + salinan parameter di dalam zd.class
LEVELS = ["Easy", "Normal", "Hard", "Ultimate", "Impossible"]

# --------------------------------------------------------------------------
# Daftar parameter: (kunci, tipe, batas_aman_min, batas_aman_maks, penjelasan)
# tipe: int | pct1 (persen, 1 desimal) | bool
# --------------------------------------------------------------------------
PARAMS = [
    ("enemy_hp_percent", "int", 10, 1000,
     "HP musuh dalam persen. 400 = musuh butuh 4x lebih banyak damage."),
    ("player_damage_percent", "int", 10, 1000,
     "Damage yang diterima unit pemain, persen. Diabaikan bila player_one_hit_mode = true."),
    ("player_one_hit_mode", "bool", None, None,
     "true = setiap tembakan ke unit pemain mengurangi setengah HP unit (tipe 0-5 dan 14 langsung mati), berapa pun damage-nya."),
    ("enemy_production_time_percent", "pct1", 5, 500,
     "Waktu produksi musuh, persen (lebih kecil = lebih cepat). Hasil akhir dibatasi 1..127."),
    ("player_production_time_percent", "pct1", 5, 1000,
     "Waktu produksi pemain, persen (lebih besar = lebih lambat). Hasil akhir dibatasi 1..127."),
    ("player_income_percent", "int", 1, 500,
     "Pemasukan uang berkala pemain, persen. Setiap pemasukan minimal 1."),
    ("ai_wave_pause_ticks", "int", 30, 5000,
     "Jeda antar gelombang serangan AI (tick). Lebih kecil = lebih sering."),
    ("ai_special_pause_ticks", "int", 40, 2000,
     "Jeda kemampuan khusus AI (tick). Easy tetap 800 di dalam game (nilai Easy diabaikan). Di bawah 40 sebagian kemampuan tidak aktif."),
    ("ai_special_level", "int", 0, 9,
     "Peluang AI memakai kemampuan khusus: ambang = 2*(level+1) dari 10. Level 4 ke atas = hampir selalu."),
    ("mission_bonus_percent", "int", 0, 300,
     "Seberapa besar bonus bawaan misi (gv/gw) ikut diperhitungkan. 100 = penuh."),
    ("enemy_army_limit_percent", "int", 10, 1000,
     "Pengali batas jumlah pasukan musuh dan ukuran gelombang, persen. Hasil dibatasi 127 agar tidak overflow."),
    ("player_army_limit_percent", "int", 10, 300,
     "Pengali batas pasukan sisi pemain, persen."),
    ("player_army_limit_min", "int", 1, 20,
     "Batas bawah pengali pasukan sisi pemain (skala 10 = 1x)."),
    ("score_percent", "int", 10, 1000,
     "Pengali skor akhir, persen."),
]
PKEYS = [p[0] for p in PARAMS]
PSPEC = {p[0]: p for p in PARAMS}

# --------------------------------------------------------------------------
# Preset
# --------------------------------------------------------------------------
def _levels(**cols):
    out = {}
    for i, name in enumerate(LEVELS):
        out[name] = {k: v[i] for k, v in cols.items()}
    return out

PRESETS = {
    # Bawaan jar Android port kita (zd s6l/s6m): lebih ringan dari "current".
    "bawaan": _levels(
        enemy_hp_percent=[100, 110, 125, 135, 150],
        player_damage_percent=[100, 110, 125, 135, 150],
        player_one_hit_mode=[False, False, False, False, False],
        enemy_production_time_percent=[100, 87.5, 75, 70, 70],
        player_production_time_percent=[100, 100, 100, 100, 100],
        player_income_percent=[100, 100, 100, 100, 100],
        ai_wave_pause_ticks=[1500, 1312, 1125, 1100, 1000],
        ai_special_pause_ticks=[800, 500, 300, 250, 250],
        ai_special_level=[1, 2, 3, 4, 5],
        mission_bonus_percent=[0, 50, 100, 150, 200],
        enemy_army_limit_percent=[100, 100, 100, 100, 100],
        player_army_limit_percent=[100, 100, 100, 100, 100],
        player_army_limit_min=[1, 1, 1, 1, 1],
        score_percent=[50, 75, 100, 125, 150]),
    # Persis perilaku JAR "Art_of_War_2_-_Global_Liberation_EN.jar" yang diuji.
    "current": _levels(
        enemy_hp_percent=[100, 110, 125, 150, 400],
        player_damage_percent=[100, 110, 125, 150, 400],
        player_one_hit_mode=[False, False, False, False, True],
        enemy_production_time_percent=[100, 87.5, 75, 50, 12.5],
        player_production_time_percent=[100, 100, 100, 100, 250],
        player_income_percent=[100, 100, 100, 100, 25],
        ai_wave_pause_ticks=[1500, 1312, 1125, 750, 187],
        ai_special_pause_ticks=[800, 500, 300, 200, 50],
        ai_special_level=[1, 2, 3, 4, 5],
        mission_bonus_percent=[0, 50, 100, 150, 100],
        enemy_army_limit_percent=[100, 100, 100, 100, 400],
        player_army_limit_percent=[100, 100, 100, 100, 50],
        player_army_limit_min=[1, 1, 1, 1, 3],
        score_percent=[50, 75, 100, 125, 150]),
    # Usulan Rebalance (Impossible berat tapi bisa dimenangkan).
    "rebalance": _levels(
        enemy_hp_percent=[100, 110, 125, 150, 200],
        player_damage_percent=[100, 110, 125, 150, 200],
        player_one_hit_mode=[False, False, False, False, False],
        enemy_production_time_percent=[100, 90, 75, 55, 35],
        player_production_time_percent=[100, 100, 100, 100, 125],
        player_income_percent=[100, 100, 100, 100, 75],
        ai_wave_pause_ticks=[1500, 1250, 1000, 750, 500],
        ai_special_pause_ticks=[800, 500, 350, 250, 150],
        ai_special_level=[1, 2, 3, 4, 5],
        mission_bonus_percent=[0, 50, 100, 150, 100],
        enemy_army_limit_percent=[100, 100, 100, 125, 200],
        player_army_limit_percent=[100, 100, 100, 100, 100],
        player_army_limit_min=[1, 1, 1, 1, 1],
        score_percent=[50, 75, 100, 125, 150]),
}

# Sidik jari zd.class lama yang dikenali (sha256 -> preset yang setara).
KNOWN_ZD = {
    "08a426368700040b3871409fb53eacd84f9f4aeb0078f99f2972adf3e7c57136": "current",
    # zd jar Android port s6l (sebelum DifficultyPatch s6m; hit limit-100).
    "a2d9e8e27f21299951e26110e6eac1fc78eb97a447b5885d05a78e9826a22a93": "bawaan",
}


class Err(Exception):
    pass


# --------------------------------------------------------------------------
# Utilitas biner
# --------------------------------------------------------------------------
def u16(v):
    return struct.pack(">H", v)


def u16at(d, p):
    return struct.unpack(">H", d[p:p + 2])[0]


def u32at(d, p):
    return struct.unpack(">I", d[p:p + 4])[0]


def mutf8(text):
    """Modified UTF-8 (format string di file .class). Per code unit 16-bit."""
    out = bytearray()
    for ch in text:
        o = ord(ch)
        if o == 0:
            out += b"\xc0\x80"
        elif o < 0x80:
            out.append(o)
        elif o < 0x800:
            out += bytes([0xC0 | (o >> 6), 0x80 | (o & 0x3F)])
        else:
            out += bytes([0xE0 | (o >> 12), 0x80 | ((o >> 6) & 0x3F), 0x80 | (o & 0x3F)])
    return bytes(out)


def demutf8(raw):
    out = []
    i = 0
    while i < len(raw):
        b = raw[i]
        if b < 0x80:
            out.append(chr(b)); i += 1
        elif (b & 0xE0) == 0xC0:
            out.append(chr(((b & 0x1F) << 6) | (raw[i + 1] & 0x3F))); i += 2
        else:
            out.append(chr(((b & 0x0F) << 12) | ((raw[i + 1] & 0x3F) << 6) | (raw[i + 2] & 0x3F))); i += 3
    return "".join(out)


# --------------------------------------------------------------------------
# Parser class file minimal
# --------------------------------------------------------------------------
class ClassInfo:
    def __init__(self, d):
        self.d = d
        p = 8
        n = u16at(d, p); p += 2
        self.cp = [None] * n
        i = 1
        while i < n:
            t = d[p]
            if t == 1:
                l = u16at(d, p + 1)
                self.cp[i] = (1, bytes(d[p + 3:p + 3 + l])); p += 3 + l
            elif t in (3, 4):
                self.cp[i] = (t,); p += 5
            elif t in (5, 6):
                self.cp[i] = (t,); p += 9; i += 1
            elif t in (7, 8):
                self.cp[i] = (t, u16at(d, p + 1)); p += 3
            elif t in (9, 10, 11, 12):
                self.cp[i] = (t, u16at(d, p + 1), u16at(d, p + 3)); p += 5
            else:
                raise Err("constant pool tag tidak dikenal: %d" % t)
            i += 1
        self.cp_end = p
        self.access, self.this_idx, self.super_idx = struct.unpack(">HHH", d[p:p + 6]); p += 6
        p += 2 + 2 * u16at(d, p)                      # interfaces
        self.fields = []
        cnt = u16at(d, p); p += 2
        for _ in range(cnt):
            acc, ni, di, ac = struct.unpack(">HHHH", d[p:p + 8]); p += 8
            self.fields.append((acc, self.utf(ni), self.utf(di)))
            for _ in range(ac):
                p += 6 + u32at(d, p + 2)
        self.methods = []
        cnt = u16at(d, p); p += 2
        for _ in range(cnt):
            acc, ni, di, ac = struct.unpack(">HHHH", d[p:p + 8]); p += 8
            m = {"acc": acc, "name": self.utf(ni), "desc": self.utf(di), "code_off": None, "code_len": 0}
            for _ in range(ac):
                an = self.utf(u16at(d, p))
                al = u32at(d, p + 2)
                if an == "Code":
                    m["code_off"] = p + 14
                    m["code_len"] = u32at(d, p + 10)
                p += 6 + al
            self.methods.append(m)

    def utf(self, i):
        return demutf8(self.cp[i][1])

    def class_name(self, i):
        return self.utf(self.cp[i][1])

    def ref(self, i):
        e = self.cp[i]
        if e is None or e[0] not in (9, 10, 11):
            return None
        nt = self.cp[e[2]]
        return "%s.%s:%s" % (self.class_name(e[1]), self.utf(nt[1]), self.utf(nt[2]))

    def utf8_entries(self):
        for e in self.cp:
            if e and e[0] == 1:
                yield e[1]


# --------------------------------------------------------------------------
# Validasi dan normalisasi parameter
# --------------------------------------------------------------------------
def _num(v, key, lvl, errs):
    if isinstance(v, bool) or not isinstance(v, (int, float)):
        errs.append("%s / %s: harus angka" % (lvl, key))
        return None
    return v


def normalize(params, unsafe, errs, warns):
    """params: {level: {key: value}} lengkap. Mengembalikan salinan bersih."""
    out = {}
    for lvl in LEVELS:
        row = {}
        for key, kind, lo, hi, _h in PARAMS:
            v = params[lvl][key]
            if kind == "bool":
                if isinstance(v, bool):
                    row[key] = v
                elif v in (0, 1):
                    row[key] = bool(v)
                else:
                    errs.append("%s / %s: harus true atau false" % (lvl, key))
                continue
            v = _num(v, key, lvl, errs)
            if v is None:
                continue
            if kind == "int":
                if float(v) != int(v):
                    errs.append("%s / %s: harus bilangan bulat (nilai %r)" % (lvl, key, v))
                    continue
                v = int(v)
                hard_lo, hard_hi = (0, 65535)
                if key in ("enemy_hp_percent", "player_damage_percent", "ai_wave_pause_ticks",
                           "ai_special_pause_ticks", "score_percent", "player_income_percent",
                           "player_army_limit_percent", "enemy_army_limit_percent",
                           "player_army_limit_min"):
                    hard_lo = 1
            else:  # pct1
                pm = round(v * 10)
                if abs(v * 10 - pm) > 1e-6:
                    errs.append("%s / %s: maksimal 1 angka desimal (nilai %r)" % (lvl, key, v))
                    continue
                hard_lo, hard_hi = (1, 65535)
                v = pm / 10.0
                if v == int(v):
                    v = int(v)
            if not unsafe and (v < lo or v > hi):
                errs.append("%s / %s: %r di luar batas aman %s..%s (pakai --unsafe untuk memaksa)"
                            % (lvl, key, v, lo, hi))
                continue
            raw = round(v * 10) if kind == "pct1" else v
            if raw < hard_lo or raw > hard_hi:
                errs.append("%s / %s: %r di luar batas teknis" % (lvl, key, v))
                continue
            row[key] = v
        out[lvl] = row
    if len(out["Easy"]) == len(PARAMS) and out["Easy"]["ai_special_pause_ticks"] != 800:
        warns.append("Easy / ai_special_pause_ticks: game selalu memakai 800 untuk Easy, nilai ini diabaikan")
    return out


def table_strings(params):
    """Bangun string tabel (satu karakter per level) untuk setiap parameter."""
    def col(key, conv=lambda x: x):
        return "".join(chr(conv(params[l][key])) for l in LEVELS)
    return {
        "hp": col("enemy_hp_percent"),
        "pdmg": col("player_damage_percent"),
        "onehit": col("player_one_hit_mode", lambda b: 1 if b else 0),
        "prod_e": col("enemy_production_time_percent", lambda v: int(round(v * 10))),
        "prod_p": col("player_production_time_percent", lambda v: int(round(v * 10))),
        "income": col("player_income_percent"),
        "wave": col("ai_wave_pause_ticks"),
        "skill": col("ai_special_pause_ticks"),
        "fire": col("ai_special_level"),
        "bonus": col("mission_bonus_percent"),
        "cap_e": col("enemy_army_limit_percent"),
        "cap_p": col("player_army_limit_percent"),
        "floor": col("player_army_limit_min"),
        "score": col("score_percent"),
    }


# --------------------------------------------------------------------------
# Pembuat class file (assembler mini)
# --------------------------------------------------------------------------
class CP:
    def __init__(self):
        self.items = [None]
        self.idx = {}

    def _add(self, key, raw):
        if key in self.idx:
            return self.idx[key]
        self.items.append(raw)
        self.idx[key] = len(self.items) - 1
        return self.idx[key]

    def utf8(self, t):
        e = mutf8(t)
        if len(e) > 65535:
            raise Err("string konstanta terlalu panjang")
        return self._add(("u", t), b"\x01" + u16(len(e)) + e)

    def cls(self, n):
        u = self.utf8(n)
        return self._add(("c", n), b"\x07" + u16(u))

    def string(self, t):
        u = self.utf8(t)
        return self._add(("s", t), b"\x08" + u16(u))

    def nat(self, n, d):
        a, b = self.utf8(n), self.utf8(d)
        return self._add(("n", n, d), b"\x0c" + u16(a) + u16(b))

    def ref(self, tag, c, n, d):
        a, b = self.cls(c), self.nat(n, d)
        return self._add((tag, c, n, d), bytes([tag]) + u16(a) + u16(b))

    def bytes(self):
        return u16(len(self.items)) + b"".join(self.items[1:])


class Asm:
    ICONST = {-1: 2, 0: 3, 1: 4, 2: 5, 3: 6, 4: 7, 5: 8}

    def __init__(self, cp):
        self.cp = cp
        self.b = bytearray()

    def raw(self, *codes):
        self.b += bytes(codes); return self

    def const(self, v):
        if v in self.ICONST:
            return self.raw(self.ICONST[v])
        if -128 <= v <= 127:
            return self.raw(0x10, v & 0xFF)
        self.b += b"\x11" + struct.pack(">h", v); return self

    def iload(self, n):
        return self.raw(0x1A + n) if n < 4 else self.raw(0x15, n)

    def istore(self, n):
        return self.raw(0x3B + n) if n < 4 else self.raw(0x36, n)

    def aload(self, n):
        return self.raw(0x2A + n)

    def ldc(self, text):
        self.b += b"\x13" + u16(self.cp.string(text)); return self      # ldc_w

    def getfield(self, c, n, d):
        self.b += b"\xb4" + u16(self.cp.ref(9, c, n, d)); return self

    def getstatic(self, c, n, d):
        self.b += b"\xb2" + u16(self.cp.ref(9, c, n, d)); return self

    def putstatic(self, c, n, d):
        self.b += b"\xb3" + u16(self.cp.ref(9, c, n, d)); return self

    def invokestatic(self, c, n, d):
        self.b += b"\xb8" + u16(self.cp.ref(10, c, n, d)); return self

    def invokevirtual(self, c, n, d):
        self.b += b"\xb6" + u16(self.cp.ref(10, c, n, d)); return self

    def invokespecial(self, c, n, d):
        self.b += b"\xb7" + u16(self.cp.ref(10, c, n, d)); return self

    # ---- potongan umum
    def imin(self): return self.invokestatic("java/lang/Math", "min", "(II)I")
    def imax(self): return self.invokestatic("java/lang/Math", "max", "(II)I")
    def charat(self): return self.invokevirtual("java/lang/String", "charAt", "(I)C")
    def kh(self, n):      # level dari parameter Lh; di slot n
        return self.aload(n).getfield("h", "b", "Le;").getfield("e", "K", "I")
    def ke(self, n):      # level dari parameter Le; di slot n
        return self.aload(n).getfield("e", "K", "I")
    def table(self, text, kpush):   # ldc tabel; <push K>; charAt
        self.ldc(text); kpush(); return self.charat()


IADD, ISUB, IMUL, IDIV, IREM = 0x60, 0x64, 0x68, 0x6C, 0x70
ISHR, IAND, IXOR, I2B = 0x7A, 0x7E, 0x82, 0x91
IRETURN, RETURN = 0xAC, 0xB1
BALOAD, SALOAD, AALOAD, BASTORE = 0x33, 0x35, 0x32, 0x54


def build_zd(old, params):
    """Susun zd.class baru dari parameter. `old` = ClassInfo zd lama (untuk versi/flag)."""
    T = table_strings(params)
    cp = CP()
    methods = []   # (name, desc, acc, code, max_stack, max_locals)

    def add(name, desc, acc, a, ms, ml):
        methods.append((name, desc, acc, bytes(a.b), ms, ml))

    flags = {m["name"] + m["desc"]: m["acc"] for m in old.methods}
    def acc_of(name, desc, default=8):
        return flags.get(name + desc, default)

    # <init>
    a = Asm(cp); a.aload(0).invokespecial("java/lang/Object", "<init>", "()V").raw(RETURN)
    add("<init>", "()V", acc_of("<init>", "()V", 0), a, 1, 1)

    # score(II)I
    a = Asm(cp); a.const(32767).iload(0).table(T["score"], lambda: a.iload(1)).raw(IMUL).const(100).raw(IDIV).imin().raw(IRETURN)
    add("score", "(II)I", acc_of("score", "(II)I"), a, 4, 2)

    # prod(ILh;)I
    a = Asm(cp)
    def E():
        a.aload(1).getfield("h", "gE", "I").aload(1).getfield("h", "a", "La;").getfield("a", "fg", "B").raw(IXOR)
    a.iload(0)
    a.table(T["prod_p"], lambda: a.kh(1))
    E()
    a.table(T["prod_e"], lambda: a.kh(1))
    a.table(T["prod_p"], lambda: a.kh(1))
    a.raw(ISUB, IMUL, IADD, IMUL).const(1000).raw(IDIV).const(1).imax().const(127).imin().raw(IRETURN)
    add("prod", "(ILh;)I", acc_of("prod", "(ILh;)I"), a, 8, 2)

    # gv(Lh;)I
    a = Asm(cp)
    a.table(T["floor"], lambda: a.kh(0))
    a.const(10).aload(0).getfield("h", "gv", "B").const(10).raw(ISUB)
    a.table(T["bonus"], lambda: a.kh(0)).raw(IMUL).const(100).raw(IDIV).raw(IADD)
    a.table(T["cap_p"], lambda: a.kh(0)).raw(IMUL).const(100).raw(IDIV)
    a.imax().raw(IRETURN)
    add("gv", "(Lh;)I", acc_of("gv", "(Lh;)I"), a, 8, 1)

    # gw(Lh;)I
    a = Asm(cp)
    a.const(1)
    a.const(10).aload(0).getfield("h", "gw", "B").const(10).raw(ISUB)
    a.table(T["bonus"], lambda: a.kh(0)).raw(IMUL).const(100).raw(IDIV).raw(IADD)
    a.table(T["cap_e"], lambda: a.kh(0)).raw(IMUL).const(100).raw(IDIV)
    a.imax().const(127).imin().raw(IRETURN)
    add("gw", "(Lh;)I", acc_of("gw", "(Lh;)I"), a, 8, 1)

    # mark(Le;)I
    a = Asm(cp); a.ke(0).putstatic("zd", "k", "I").getstatic("zd", "k", "I").raw(IRETURN)
    add("mark", "(Le;)I", acc_of("mark", "(Le;)I"), a, 2, 1)

    # skill()I
    a = Asm(cp); a.table(T["skill"], lambda: a.getstatic("zd", "k", "I")).raw(IRETURN)
    add("skill", "()I", acc_of("skill", "()I"), a, 3, 0)

    # fire(Le;)I
    a = Asm(cp); a.table(T["fire"], lambda: a.ke(0)).raw(IRETURN)
    add("fire", "(Le;)I", acc_of("fire", "(Le;)I"), a, 3, 1)

    # timer(Le;)I  -> sekarang langsung jeda dalam tick
    a = Asm(cp); a.table(T["wave"], lambda: a.ke(0)).raw(IRETURN)
    add("timer", "(Le;)I", acc_of("timer", "(Le;)I"), a, 3, 1)

    # money(Lh;I)I
    a = Asm(cp)
    a.const(0).const(30000)
    a.aload(0).getfield("h", "I", "[[S").aload(0).getfield("h", "gE", "I").raw(AALOAD).const(4).raw(SALOAD)
    a.iload(1).const(1).imin()
    a.iload(1).table(T["income"], lambda: a.kh(0)).raw(IMUL).const(100).raw(IDIV)
    a.imax().raw(IADD).imin().imax().raw(IRETURN)
    add("money", "(Lh;I)I", acc_of("money", "(Lh;I)I"), a, 8, 2)

    # hit(Lh;II)V
    a = Asm(cp)
    a.iload(1).const(1).raw(ISUB).const(50).raw(IDIV).istore(3)
    a.table(T["hp"], lambda: a.kh(0)).istore(4)
    a.table(T["onehit"], lambda: a.kh(0)).istore(13)
    a.table(T["pdmg"], lambda: a.kh(0)).istore(14)
    a.aload(0).getfield("h", "F", "[B").const(2323).iload(1).raw(IADD, BALOAD).istore(9)
    a.aload(0).getfield("h", "r", "[B").aload(0).getfield("h", "s", "[S").const(42).raw(SALOAD)
    a.iload(9).raw(IADD, BALOAD).istore(10)
    a.const(16447).iload(9).raw(ISHR).const(1).raw(IAND).istore(11)
    a.iload(11).const(127).raw(IMUL).const(1).iload(11).raw(ISUB).iload(10).const(1).raw(IADD)
    a.const(2).raw(IDIV, IMUL, IADD).istore(12)
    a.iload(13).const(100).raw(IMUL).iload(12).raw(IMUL).const(1).iload(13).raw(ISUB).iload(14).raw(IMUL, IADD)
    a.const(100).raw(ISUB).const(1).iload(3).raw(ISUB, IMUL).const(100).raw(IADD).istore(5)
    a.const(100).iload(4).const(100).raw(ISUB).iload(3).raw(IMUL, IADD).istore(6)
    a.iload(2).const(0).imax()
    a.const(1).const(1000).const(1).iload(13).const(1).iload(3).raw(ISUB, IMUL, ISUB, IMUL, IADD)
    a.imin().iload(5).raw(IMUL)
    a.getstatic("zd", "r0", "I").const(1).iload(3).raw(ISUB, IMUL, IADD)
    a.getstatic("zd", "r1", "I").iload(3).raw(IMUL, IADD).istore(7)
    a.getstatic("zd", "r0", "I").iload(3).raw(IMUL).iload(7).iload(6).raw(IREM)
    a.const(1).iload(3).raw(ISUB, IMUL, IADD).putstatic("zd", "r0", "I")
    a.getstatic("zd", "r1", "I").const(1).iload(3).raw(ISUB, IMUL).iload(7).iload(6).raw(IREM)
    a.iload(3).raw(IMUL, IADD).putstatic("zd", "r1", "I")
    a.const(1616).iload(1).raw(IADD).istore(8)
    a.aload(0).getfield("h", "F", "[B").iload(8).const(127).const(-1)
    a.aload(0).getfield("h", "F", "[B").iload(8).raw(BALOAD).iload(7).iload(6).raw(IDIV, ISUB)
    a.iload(2).const(0).imin().raw(ISUB).imax().imin().raw(I2B, BASTORE, RETURN)
    add("hit", "(Lh;II)V", acc_of("hit", "(Lh;II)V"), a, 9, 15)

    # bar(ILe;)I
    a = Asm(cp)
    a.iload(0).table(T["prod_p"], lambda: a.ke(1)).raw(IMUL).const(1000).raw(IDIV).const(1).imax().const(127).imin().raw(IRETURN)
    add("bar", "(ILe;)I", acc_of("bar", "(ILe;)I"), a, 5, 2)

    # ---- susun file
    this_i = cp.cls("zd")
    super_i = cp.cls("java/lang/Object")
    code_name = cp.utf8("Code")
    field_parts = []
    for acc, name, desc in old.fields:
        field_parts.append(struct.pack(">HHHH", acc, cp.utf8(name), cp.utf8(desc), 0))
    meta = MARK + json.dumps({l: params[l] for l in LEVELS}, separators=(",", ":"), sort_keys=True)
    cp.utf8(meta)                                   # konstanta tak terpakai: salinan parameter
    method_parts = []
    for name, desc, acc, code, ms, ml in methods:
        body = struct.pack(">HHI", ms, ml, len(code)) + code + u16(0) + u16(0)
        attr = u16(code_name) + struct.pack(">I", len(body)) + body
        method_parts.append(struct.pack(">HHHH", acc, cp.utf8(name), cp.utf8(desc), 1) + attr)
    head = b"\xca\xfe\xba\xbe" + old.d[4:8]
    out = head + cp.bytes() + struct.pack(">HHH", old.access, this_i, super_i) + u16(0)
    out += u16(len(field_parts)) + b"".join(field_parts)
    out += u16(len(method_parts)) + b"".join(method_parts)
    out += u16(0)
    return out



# --------------------------------------------------------------------------
# zd runtime Android port (s6m): tabel int[70] T diisi host dari difficulty.json.
# Import ke jar ini TIDAK boleh memakai build_zd (hit-nya adaptasi limit-100);
# metode lain disalin apa adanya, hanya <clinit> (nilai awal T) + penanda diganti.
# --------------------------------------------------------------------------
ZD_KEYS = ["enemy_hp_percent", "player_damage_percent", "player_one_hit_mode",
           "enemy_production_time_percent", "player_production_time_percent",
           "player_income_percent", "ai_wave_pause_ticks", "ai_special_pause_ticks",
           "ai_special_level", "mission_bonus_percent", "enemy_army_limit_percent",
           "player_army_limit_percent", "player_army_limit_min", "score_percent"]


def flatten_raw(params):
    out = []
    for key in ZD_KEYS:
        kind = PSPEC[key][1]
        for lvl in LEVELS:
            v = params[lvl][key]
            out.append(int(round(v * 10)) if kind == "pct1" else int(v))
    return out


def has_runtime_table(ci):
    return any(name == "T" and desc == "[I" for _acc, name, desc in ci.fields)


def read_clinit_table(ci):
    """Nilai awal T dari <clinit>: pola dup, const indeks, const nilai, iastore."""
    m = [x for x in ci.methods if x["name"] == "<clinit>" and x["code_off"]]
    if not m:
        return None
    code = ci.d[m[0]["code_off"]:m[0]["code_off"] + m[0]["code_len"]]
    vals = {}
    i = 0
    consts = []
    while i < len(code):
        op = code[i]
        if 0x03 <= op <= 0x08:            # iconst_0..5
            consts.append(op - 0x03); i += 1
        elif op == 0x02:                  # iconst_m1
            consts.append(-1); i += 1
        elif op == 0x10:                  # bipush
            consts.append(struct.unpack(">b", code[i + 1:i + 2])[0]); i += 2
        elif op == 0x11:                  # sipush
            consts.append(struct.unpack(">h", code[i + 1:i + 3])[0]); i += 3
        elif op == 0x4F:                  # iastore
            if len(consts) >= 2:
                vals[consts[-2]] = consts[-1]
            consts = []; i += 1
        elif op in (0x12,):               # ldc
            consts = []; i += 2
        elif op in (0x13, 0x14, 0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xB8, 0xBB, 0xBD, 0xC0, 0xC1):
            consts = []; i += 3
        elif op == 0xBC:                  # newarray
            consts = []; i += 2
        else:
            i += 1
    if len(vals) != 70:
        return None
    return [vals[i] for i in range(70)]


def build_zd_runtime(old, params):
    """zd s6m baru: metode lama disalin, <clinit> + penanda dari parameter."""
    cp = CP()
    # Salin constant pool lama apa adanya supaya kode metode lama tetap valid:
    # bangun ulang entri per entri lewat API CP tidak bisa (urutan indeks berubah),
    # jadi CP baru diisi dengan menyalin byte entri lama persis, lalu entri baru
    # (penanda, putstatic T) ditambahkan di belakang.
    raw_entries = []
    p = 10
    for idx in range(1, len(old.cp)):
        e = old.cp[idx]
        if e is None:
            raw_entries.append(None); continue
        # panjang entri dari tag
        tag = old.d[p]
        if tag == 1:
            ln = 3 + u16at(old.d, p + 1)
        elif tag in (3, 4):
            ln = 5
        elif tag in (5, 6):
            ln = 9
        elif tag in (7, 8, 16, 19, 20):
            ln = 3
        elif tag in (9, 10, 11, 12, 17, 18):
            ln = 5
        elif tag == 15:
            ln = 4
        else:
            raise Err("constant pool tag tidak dikenal: %d" % tag)
        entry = bytes(old.d[p:p + ln])
        if tag == 1 and old.d[p + 3:p + ln].startswith(MARK.encode()):
            entry = b"\x01" + u16(4) + b"DIFF"   # penanda lama dibuang, yang baru ditambah di belakang
        raw_entries.append(entry)
        p += ln
        if tag in (5, 6):
            raw_entries.append(None)
    cp.items = [None] + raw_entries
    cp.idx = {}
    meta = MARK + json.dumps({l: params[l] for l in LEVELS}, separators=(",", ":"), sort_keys=True)
    cp.utf8(meta)
    # <clinit> baru
    a = Asm(cp)
    a.const(70).raw(0xBC, 0x0A)                       # new int[70]
    for idx, val in enumerate(flatten_raw(params)):
        a.raw(0x59).const(idx).const(val).raw(0x4F)   # dup, indeks, nilai, iastore
    a.putstatic("zd", "T", "[I").raw(RETURN)
    this_i = cp.cls("zd")
    super_i = cp.cls("java/lang/Object")
    code_name = cp.utf8("Code")
    field_parts = []
    for acc, name, desc in old.fields:
        field_parts.append(struct.pack(">HHHH", acc, cp.utf8(name), cp.utf8(desc), 0))
    method_parts = []
    for m in old.methods:
        if m["name"] == "<clinit>":
            code, ms, ml = bytes(a.b), 4, 0
        else:
            if not m["code_off"]:
                raise Err("metode zd tanpa Code: %s%s" % (m["name"], m["desc"]))
            code = bytes(old.d[m["code_off"]:m["code_off"] + m["code_len"]])
            ms = u16at(old.d, m["code_off"] - 6)
            ml = u16at(old.d, m["code_off"] - 4)
        body = struct.pack(">HHI", ms, ml, len(code)) + code + u16(0) + u16(0)
        attr = u16(code_name) + struct.pack(">I", len(body)) + body
        method_parts.append(struct.pack(">HHHH", m["acc"], cp.utf8(m["name"]),
                                        cp.utf8(m["desc"]), 1) + attr)
    if not any(m["name"] == "<clinit>" for m in old.methods):
        code = bytes(a.b)
        body = struct.pack(">HHI", 4, 0, len(code)) + code + u16(0) + u16(0)
        attr = u16(code_name) + struct.pack(">I", len(body)) + body
        method_parts.append(struct.pack(">HHHH", 8, cp.utf8("<clinit>"),
                                        cp.utf8("()V"), 1) + attr)
    head = b"\xca\xfe\xba\xbe" + old.d[4:8]
    out = head + cp.bytes() + struct.pack(">HHH", old.access, this_i, super_i) + u16(0)
    out += u16(len(field_parts)) + b"".join(field_parts)
    out += u16(len(method_parts)) + b"".join(method_parts)
    out += u16(0)
    return out

# --------------------------------------------------------------------------
# Membaca parameter dari JAR
# --------------------------------------------------------------------------
def read_params(zd_bytes):
    """Kembalikan (params, asal). Menolak versi zd yang tidak dikenali."""
    ci = ClassInfo(zd_bytes)
    for raw in ci.utf8_entries():
        if raw.startswith(MARK.encode()):
            data = json.loads(raw[len(MARK):].decode("utf-8"))
            params = {l: data[l] for l in LEVELS}
            if has_runtime_table(ci):
                # zd runtime s6m: penanda = nilai BAWAAN jar; pengaturan hidup
                # game ada di difficulty.json dan bisa berbeda dari ini.
                have = read_clinit_table(ci)
                if have is None or have != flatten_raw(params):
                    raise Err("zd.class runtime pernah diedit manual: tabel T tidak cocok dengan penanda")
                return params, "bawaan JAR runtime (pengaturan hidup: difficulty.json)"
            # cek konsistensi tabel di class dengan salinan parameter
            exp = table_strings(params)
            have = set(demutf8(e) for e in ci.utf8_entries())
            missing = [k for k, s in exp.items() if s not in have]
            if missing:
                raise Err("zd.class pernah diedit manual: tabel %s tidak cocok dengan salinan parameter" % ", ".join(missing))
            return params, "tabel di JAR"
    sha = hashlib.sha256(zd_bytes).hexdigest()
    if sha in KNOWN_ZD:
        return copy.deepcopy(PRESETS[KNOWN_ZD[sha]]), "JAR bawaan mod (dikenali lewat sidik jari)"
    raise Err("zd.class tidak dikenali (bukan hasil script ini dan bukan versi mod yang terdaftar). "
              "Gunakan 'import' dengan JSON lengkap atau preset untuk menimpa, bukan 'export'.")


# --------------------------------------------------------------------------
# Patch h.class: jeda gelombang AI langsung dari zd.timer (tanpa ubah panjang kode)
# --------------------------------------------------------------------------
def patch_h(hbytes):
    """Kembalikan (bytes_baru, status) status: 'patched' | 'already'."""
    ci = ClassInfo(hbytes)
    d = bytearray(hbytes)
    target = [m for m in ci.methods if m["name"] == "J" and m["desc"] == "()V" and m["code_off"]]
    if not target:
        raise Err("h.class: method J()V tidak ditemukan; JAR ini bukan versi yang didukung")
    m = target[0]
    code = bytes(d[m["code_off"]:m["code_off"] + m["code_len"]])
    orig = [0x11, 0x02, 0xEE, 0x07, 0x2A, 0xB4, None, None, 0xB8, None, None, 0x64, 0x68, 0x07, 0x6C]
    done = [0, 0, 0, 0, 0x2A, 0xB4, None, None, 0xB8, None, None, 0, 0, 0, 0]

    def find(pat):
        hits = []
        for i in range(len(code) - len(pat) + 1):
            if all(p is None or code[i + j] == p for j, p in enumerate(pat)):
                if ci.ref(u16at(code, i + 9)) == "zd.timer:(Le;)I":
                    hits.append(i)
        return hits
    h1, h2 = find(orig), find(done)
    if len(h1) == 1 and not h2:
        i = m["code_off"] + h1[0]
        d[i:i + 4] = b"\x00\x00\x00\x00"
        d[i + 11:i + 15] = b"\x00\x00\x00\x00"
        return bytes(d), "patched"
    if len(h2) == 1 and not h1:
        return bytes(d), "already"
    raise Err("h.class: pola pemanggilan zd.timer di J() tidak cocok; JAR ini bukan versi yang didukung")


# --------------------------------------------------------------------------
# Operasi JAR
# --------------------------------------------------------------------------
def read_jar(path):
    try:
        z = zipfile.ZipFile(path)
    except Exception as e:
        raise Err("tidak bisa membuka JAR: %s" % e)
    for need in ("zd.class", "h.class"):
        if need not in z.namelist():
            raise Err("%s tidak ada di dalam JAR (bukan JAR mod yang didukung)" % need)
    return z


def write_jar(src_zip, out_path, replace):
    tmp = out_path + ".tmp"
    with zipfile.ZipFile(tmp, "w") as zo:
        for info in src_zip.infolist():
            data = replace.get(info.filename, src_zip.read(info.filename))
            zi = zipfile.ZipInfo(info.filename, info.date_time)
            zi.compress_type = info.compress_type
            zi.external_attr = info.external_attr
            zi.create_system = info.create_system
            zo.writestr(zi, data)
    os.replace(tmp, out_path)


def to_display(params):
    """Bentuk JSON yang mudah dibaca: bantuan + tiap level."""
    doc = {"_format": FORMAT,
           "_catatan": "Edit nilai saja. Kunci berawalan _ diabaikan saat import. "
                       "Import boleh parsial: tulis hanya level/parameter yang mau diubah.",
           "_bantuan": {k: h for k, _t, _a, _b, h in PARAMS}}
    for l in LEVELS:
        doc[l] = {k: params[l][k] for k in PKEYS}
    return doc


def load_json_or_preset(arg):
    if arg in PRESETS:
        return copy.deepcopy(PRESETS[arg]), True
    try:
        with open(arg, "r", encoding="utf-8") as f:
            return json.load(f), False
    except FileNotFoundError:
        raise Err("file JSON tidak ditemukan: %s" % arg)
    except ValueError as e:
        raise Err("JSON tidak valid: %s" % e)


def merge_into(base, doc):
    """Gabungkan doc (boleh parsial) ke base. Kembalikan params lengkap."""
    full = copy.deepcopy(base) if base else {l: {} for l in LEVELS}
    by_lower = {l.lower(): l for l in LEVELS}
    for key, val in doc.items():
        if key.startswith("_"):
            continue
        lvl = by_lower.get(str(key).lower())
        if lvl is None:
            raise Err("level tidak dikenal: %r (harus salah satu dari %s)" % (key, ", ".join(LEVELS)))
        if not isinstance(val, dict):
            raise Err("isi level %s harus berupa objek" % lvl)
        for k, v in val.items():
            if k.startswith("_"):
                continue
            if k not in PSPEC:
                raise Err("parameter tidak dikenal: %s / %s" % (lvl, k))
            full[lvl][k] = v
    for l in LEVELS:
        for k in PKEYS:
            if k not in full[l]:
                raise Err("parameter %s / %s belum diisi (JAR ini tidak punya nilai bawaan; isi JSON lengkap)" % (l, k))
    return full


# --------------------------------------------------------------------------
# Perintah CLI
# --------------------------------------------------------------------------
def cmd_export(a):
    z = read_jar(a.jar)
    params, origin = read_params(z.read("zd.class"))
    text = json.dumps(to_display(params), ensure_ascii=False, indent=2) + "\n"
    if a.output:
        with open(a.output, "w", encoding="utf-8") as f:
            f.write(text)
        print("Diekspor ke %s (sumber: %s)" % (a.output, origin))
    else:
        sys.stdout.write(text)


def cmd_template(a):
    text = json.dumps(to_display(PRESETS[a.preset]), ensure_ascii=False, indent=2) + "\n"
    if a.output:
        with open(a.output, "w", encoding="utf-8") as f:
            f.write(text)
        print("Template '%s' ditulis ke %s" % (a.preset, a.output))
    else:
        sys.stdout.write(text)


def cmd_import(a):
    z = read_jar(a.jar)
    old_zd = z.read("zd.class")
    old_ci = ClassInfo(old_zd)
    doc, is_preset = load_json_or_preset(a.json)
    try:
        base, _origin = read_params(old_zd)
    except Err:
        base = None
    full = merge_into(base, doc)
    errs, warns = [], []
    clean = normalize(full, a.unsafe, errs, warns)
    if errs:
        print("Import dibatalkan, ada nilai bermasalah:", file=sys.stderr)
        for e in errs:
            print("  - " + e, file=sys.stderr)
        sys.exit(2)
    new_zd = build_zd_runtime(old_ci, clean) if has_runtime_table(old_ci) else build_zd(old_ci, clean)
    new_h, hstat = patch_h(z.read("h.class"))
    # pemeriksaan hasil sebelum menulis
    chk, _ = read_params(new_zd)
    if chk != json.loads(json.dumps(clean)):
        raise Err("pemeriksaan internal gagal: parameter hasil tidak sama dengan input")
    out = a.output
    if not out:
        stem, ext = os.path.splitext(a.jar)
        out = stem + "_difficulty" + (ext or ".jar")
    if os.path.abspath(out) == os.path.abspath(a.jar):
        raise Err("file output tidak boleh sama dengan JAR asli")
    if a.dry_run:
        print("Dry-run: semua nilai valid, tidak ada file ditulis.")
    else:
        write_jar(z, out, {"zd.class": new_zd, "h.class": new_h})
        print("Selesai: %s" % out)
    for w in warns:
        print("Peringatan: " + w)
    ecl = ClassInfo(z.read("e.class")) if "e.class" in z.namelist() else None
    if ecl is not None and not any(ecl.ref(i) == "zd.bar:(ILe;)I" for i in range(1, len(ecl.cp))):
        print("Peringatan: JAR ini tidak memanggil zd.bar, bar produksi bisa tampil lebih dari 100% "
              "bila waktu produksi pemain diubah.")
    if hstat == "patched":
        print("h.class: jeda gelombang AI %s" % ("akan dipatch (simulasi)" if a.dry_run else "dipatch (8 byte, panjang kode tetap)"))
    else:
        print("h.class: sudah terpatch sebelumnya")


def main():
    ap = argparse.ArgumentParser(description="Export/Import pengaturan Difficulty AoW2 Global Liberation")
    sub = ap.add_subparsers(dest="cmd", required=True)
    e = sub.add_parser("export", help="JAR -> JSON")
    e.add_argument("jar"); e.add_argument("-o", "--output")
    e.set_defaults(fn=cmd_export)
    i = sub.add_parser("import", help="JSON/preset -> salinan JAR baru")
    i.add_argument("jar"); i.add_argument("json", help="file JSON, atau nama preset: current / rebalance")
    i.add_argument("-o", "--output", help="JAR hasil (bawaan: <nama>_difficulty.jar)")
    i.add_argument("--unsafe", action="store_true", help="lewati batas aman (batas teknis tetap berlaku)")
    i.add_argument("--dry-run", action="store_true", help="hanya validasi, jangan tulis file")
    i.set_defaults(fn=cmd_import)
    t = sub.add_parser("template", help="buat JSON contoh tanpa JAR")
    t.add_argument("preset", choices=sorted(PRESETS)); t.add_argument("-o", "--output")
    t.set_defaults(fn=cmd_template)
    a = ap.parse_args()
    try:
        a.fn(a)
    except Err as ex:
        print("Error: %s" % ex, file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()

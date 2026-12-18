# T4: klasifikasi 257 konstanta `BIPUSH 50` (jar s3) — dibuat 2026-12-18

Dibuat otomatis oleh `an/cls50.py` + keputusan manual (lihat HANDOVER bagian 86). Nomor `#n` = indeks muatan instruksi tanpa label/frame seperti pada `an/parse.py` (BUKAN indeks InsnList ASM).

| Kelas | Jumlah | Arti / tindakan |
|---|---|---|
| IDIV | 62 | `(id-1)/50` (indeks tim dari id) -> `/100` |
| TEAM | 72 | `tim*50` / `(tim+1)*50` / kursor id (`h.iq`,`h.ir`) / `zm.clear` -> `*100` |
| EV | 37 | indeks hitungan `ev[..][50]` -> `[100]` (alokasi `[5][51]` -> `[5][101]` di `a.<init>`) |
| CAP | 6 | batas jumlah `eM/I[tim][0\|1] < 50` -> `100` |
| NO | 18 | JANGAN diubah (efek, ASCII/tabel byte, timer, rasio, sleep) |
| OPEN | 62 | belum diputuskan; baca konteks (daftar di bawah) |

## CAP
- `e.s()V#69` — batas jumlah eM/I[team][0|1] < 50
- `e.A()Z#150` — batas jumlah eM/I[team][0|1] < 50
- `e.a(BIIIIZ)Z#7` — batas jumlah eM/I[team][0|1] < 50
- `h.q()V#284` — batas jumlah eM/I[team][0|1] < 50
- `h.C()V#172` — batas jumlah eM/I[team][0|1] < 50
- `h.a(BIIII)I#6` — batas jumlah eM/I[team][0|1] < 50

## NO
- `e.<init>(La;)V#457` — literal tabel byte/ASCII (bukan batas)
- `e.<init>(La;)V#620` — literal tabel byte/ASCII (bukan batas)
- `e.u()V#74` — loop slot efek e.eC[7][50] (JANGAN ubah)
- `e.v()V#119` — loop slot efek e.eC[7][50] (JANGAN ubah)
- `e.w()V#74` — loop slot efek e.eC[7][50] (JANGAN ubah)
- `e.x()V#123` — loop slot efek e.eC[7][50] (JANGAN ubah)
- `e.b(III)V#87` — (v-1001)%100/50: kelas 1001+, bukan id
- `e.a([BII)I#12` — literal tabel byte/ASCII (bukan batas)
- `e.a([BII)I#203` — literal tabel byte/ASCII (bukan batas)
- `h.<init>(La;)V#332` — literal tabel byte/ASCII (bukan batas)
- `h.g()V#264` — rasio eb[0]*50/eb[1], bukan id
- `h.p()V#162` — banding nilai stat byte dengan 50
- `h.D()V#48` — isi field timer e.fg=50
- `h.D()V#53` — isi field timer e.fl=50
- `a.<init>(Laow2;)V#268` — literal tabel byte/ASCII (bukan batas)
- `a.<init>(Laow2;)V#304` — literal tabel byte/ASCII (bukan batas)
- `a.h()V#76` — sleep 50 ms (I2L)
- `a.c(I)B#81` — banding kode lain (a.c), bukan id

## OPEN
- `e.a(I)V#76` — ISTORE 7 ICONST_4 BIPUSH 51 MULTIANEWARRAY [[B 2 DUP ASTORE 8 ICONST_0 AALOAD | 50 | ICONST_0 BASTORE
- `e.a(I)V#169` — a.fh IF_ICMPNE L8 ALOAD 8 ICONST_0 AALOAD ALOAD 8 ICONST_0 AALOAD | 50 | BALOAD ILOAD 4
- `e.a(I)V#180` — I2B BASTORE ALOAD 8 ICONST_1 AALOAD ALOAD 8 ICONST_0 AALOAD | 50 | BALOAD ILOAD 2
- `e.a(I)V#191` — I2B BASTORE ALOAD 8 ICONST_2 AALOAD ALOAD 8 ICONST_0 AALOAD | 50 | BALOAD ILOAD 3
- `e.a(I)V#202` — I2B BASTORE ALOAD 8 ICONST_3 AALOAD ALOAD 8 ICONST_0 AALOAD | 50 | BALOAD ILOAD 5
- `e.a(I)V#210` — BIPUSH 50 BALOAD ILOAD 5 I2B BASTORE ALOAD 8 ICONST_0 AALOAD | 50 | DUP2 BALOAD
- `e.a(I)V#290` — GOTO L18 IINC 9 1 GOTO L16 ALOAD 0 e.i h.hG ICONST_0 AALOAD | 50 | ALOAD 0 GETFIELD e.i : Lh;
- `e.a(I)V#296` — ICONST_0 AALOAD BIPUSH 50 ALOAD 0 e.i h.hG ICONST_1 AALOAD | 50 | ALOAD 0 GETFIELD e.i : Lh;
- `e.a(I)V#302` — ICONST_1 AALOAD BIPUSH 50 ALOAD 0 e.i h.hG ICONST_2 AALOAD | 50 | ICONST_0 DUP_X2
- `e.a(I)V#315` — BASTORE BASTORE ICONST_0 ISTORE 9 ILOAD 9 ALOAD 8 ICONST_0 AALOAD | 50 | BALOAD IF_ICMPGE L25
- `e.a(I)V#491` — e.i h.hG ALOAD 8 ICONST_3 AALOAD ILOAD 9 BALOAD AALOAD | 50 | BALOAD ALOAD 8
- `e.a(I)V#508` — e.i h.hG ALOAD 8 ICONST_3 AALOAD ILOAD 9 BALOAD AALOAD | 50 | DUP2 BALOAD
- `e.a(I)V#544` — BIPUSH 20 BALOAD IF_ICMPLT L29 ALOAD 0 e.eu SIPUSH 13266 ILOAD 9 IADD | 50 | ALOAD 0 GETFIELD e.h : La;
- `e.a()V#74` — h.gu ICONST_1 IADD I2B PUTFIELD h.gu : B ALOAD 0 e.i h.gu | 50 | IF_ICMPLT L1 ALOAD 0
- `e.o()V#52` — e.h ICONST_0 PUTFIELD a.eQ : B ALOAD 0 ICONST_M1 PUTFIELD e.di : I ALOAD 0 e.fg | 50 | IF_ICMPGE L3 ALOAD 0
- `e.p()V#114` — PUTFIELD e.ds : Z ALOAD 0 ICONST_0 PUTFIELD e.fi : B RETURN ALOAD 0 e.i h.gu | 50 | IF_ICMPLT L4 ALOAD 0
- `e.G()Z#230` — ICONST_0 ISTORE 1 ILOAD 1 ALOAD 0 e.j d.x ICONST_1 AALOAD | 50 | SALOAD ALOAD 0
- `e.G()Z#321` — AALOAD BIPUSH 125 SALOAD ALOAD 0 e.j d.x ICONST_1 AALOAD | 50 | SALOAD IADD
- `e.G()Z#433` — er.toString ()Ljava/lang/String; AASTORE ALOAD 0 INVOKESPECIAL e.al ()V ALOAD 0 e.n IFEQ L22 ALOAD 0 | 50 | ICONST_1 INVOKEVIRTUAL e.a (IZ)Z
- `e.H()V#148` — RETURN ALOAD 0 e.di BIPUSH 18 IF_ICMPNE L8 ALOAD 0 e.i h.gu | 50 | IF_ICMPLT L8 ALOAD 0
- `e.a(IZ)Z#50` — IF_ICMPNE L3 ALOAD 0 e.k ICONST_2 PUTFIELD i.x : I GOTO L2 ALOAD 0 e.di | 50 | IF_ICMPNE L4 ALOAD 0
- `e.b(II)V#165` — I2B SASTORE IINC 3 1 GOTO L1 ALOAD 0 e.ev ILOAD 2 AALOAD | 50 | ALOAD 0 GETFIELD e.ev : [[S
- `e.c(I)V#36` — I2B SASTORE IINC 2 1 GOTO L0 ALOAD 0 e.ev ILOAD 1 AALOAD | 50 | ICONST_0 SASTORE
- `e.c(II)V#91` — ICONST_1 GOTO L15 ICONST_M1 IADD GOTO L1 ICONST_0 ISTORE 3 ILOAD 3 | 50 | IF_ICMPGE L17 ALOAD 0
- `e.e(II)V#162` — ISHL IAND IFEQ L7 ILOAD 5 ALOAD 0 e.ah ALOAD 0 e.ai | 50 | SALOAD BIPUSH 15
- `e.e(II)V#185` — ICONST_2 IMUL IADD BALOAD ALOAD 0 e.ah ALOAD 0 e.ai | 50 | SALOAD BIPUSH 15
- `e.d(IIIII)V#123` — ICONST_M1 INVOKESPECIAL e.o (IIIII)V RETURN ALOAD 0 e.bE ALOAD 0 e.bp BALOAD | 50 | IF_ICMPGE L17 ILOAD 2
- `e.h()V#162` — SASTORE GOTO L2 ALOAD 0 e.i ICONST_1 PUTFIELD h.gs : B ALOAD 0 e.i | 50 | PUTFIELD h.gu : B ALOAD 0
- `e.i()V#436` — ALOAD 0 e.h ICONST_1 INVOKEVIRTUAL a.a (I)V ALOAD 0 e.n IFEQ L33 ALOAD 0 | 50 | ICONST_1 INVOKEVIRTUAL e.a (IZ)Z
- `e.ao()V#820` —  ()V ALOAD 0 e.gK INVOKEVIRTUAL javax/microedition/rms/RecordStore.closeRecordStore ()V ALOAD 0 e.ev ICONST_0 AALOAD | 50 | ICONST_0 SASTORE
- `e.ao()V#1225` — BALOAD IFGT L59 GOTO L60 ALOAD 0 e.i h.hG ILOAD 1 AALOAD | 50 | ALOAD 0 GETFIELD e.ah : [B
- `e.ao()V#1265` — ICONST_0 ISTORE 2 ILOAD 2 ALOAD 0 e.i h.hG ILOAD 1 AALOAD | 50 | BALOAD IF_ICMPGE L60
- `e.aq()V#933` — GOTO L31 ALOAD 0 e.gM INVOKEVIRTUAL java/io/DataInputStream.close ()V ALOAD 0 e.ev ICONST_0 AALOAD | 50 | ICONST_0 SASTORE
- `e.aq()V#1312` — BALOAD IFGT L57 GOTO L58 ALOAD 0 e.i h.hG ILOAD 5 AALOAD | 50 | ALOAD 0 GETFIELD e.ah : [B
- `e.aq()V#1352` — ICONST_0 ISTORE 8 ILOAD 8 ALOAD 0 e.i h.hG ILOAD 5 AALOAD | 50 | BALOAD IF_ICMPGE L58
- `e.f(III)V#489` — BIPUSH 6 IF_ICMPNE L18 BIPUSH 49 ISTORE 4 GOTO L12 ILOAD 4 BIPUSH 12 IF_ICMPNE L19 | 50 | ISTORE 4 GOTO L12
- `h.<init>(La;)V#13` — L java/util/Random.<init> ()V PUTFIELD h.q : Ljava/util/Random; ALOAD 0 ICONST_2 BIPUSH 101 | 50 | MULTIANEWARRAY [[[B 3 PUTFIELD h.G : [[[B
- `h.<init>(La;)V#33` — LOAD 0 ICONST_5 BIPUSH 8 BIPUSH 8 MULTIANEWARRAY [[[B 3 PUTFIELD h.Z : [[[B ALOAD 0 ICONST_5 | 50 | MULTIANEWARRAY [[B 2 PUTFIELD h.aa : [[B
- `h.<init>(La;)V#1092` — E PUTFIELD h.fg : [B ALOAD 0 ICONST_3 NEWARRAY T_BOOLEAN PUTFIELD h.gR : [Z ALOAD 0 ICONST_2 | 50 | MULTIANEWARRAY [[B 2 PUTFIELD h.gX : [[B
- `h.a()V#94` — h.gJ ICONST_4 IF_ICMPGT L12 ALOAD 0 h.J ALOAD 0 h.gJ AALOAD | 50 | ICONST_0 SASTORE
- `h.a()V#208` — IADD PUTFIELD h.gJ : I GOTO L17 ALOAD 0 ICONST_0 PUTFIELD h.gJ : I ALOAD 0 h.gJ | 50 | IF_ICMPGE L22 ALOAD 0
- `h.a(IIIII)B#103` — h.dP ALOAD 0 h.dR ICONST_0 BALOAD BALOAD ILOAD 5 IADD | 50 | IF_ICMPLT L7 GOTO L4
- `h.a(IIIII)B#199` — h.dP ALOAD 0 h.dR ICONST_0 BALOAD BALOAD ILOAD 5 IADD | 50 | IF_ICMPLT L12 ALOAD 0
- `h.a(IIIII)B#207` — BIPUSH 50 IF_ICMPLT L12 ALOAD 0 h.dP ALOAD 0 h.dR ICONST_0 BALOAD | 50 | ILOAD 5 ISUB
- `h.g()V#293` — ALOAD 0 h.eb ICONST_1 BALOAD IADD IF_ICMPGE L13 ALOAD 0 h.gK | 50 | IF_ICMPLT L14 ALOAD 0
- `h.g()V#362` — DUP h.gN ICONST_1 IADD PUTFIELD h.gN : I ALOAD 0 DUP h.gK | 50 | ISUB PUTFIELD h.gK : I
- `h.h()V#148` — h.gJ BALOAD BASTORE ALOAD 0 ICONST_0 PUTFIELD h.gK : I ALOAD 0 h.gK | 50 | IF_ICMPGE L5 ALOAD 0
- `h.b(Z)V#158` — ALOAD 0 h.dP ALOAD 0 h.dR ICONST_2 BALOAD BALOAD IADD | 50 | IF_ICMPGE L5 ALOAD 0
- `h.b(Z)V#253` — h.dP ALOAD 0 h.dR ICONST_1 BALOAD BALOAD IADD ICONST_0 | 50 | INVOKESTATIC h.a (III)I I2B
- `h.b(Z)V#287` — IFEQ L6 ALOAD 0 h.dP ALOAD 0 h.dR ICONST_0 BALOAD BALOAD | 50 | IF_ICMPLT L7 RETURN
- `h.b(Z)V#356` — ALOAD 0 h.dP ALOAD 0 h.dR ICONST_0 BALOAD BALOAD IADD | 50 | IF_ICMPGE L9 ALOAD 0
- `h.b(Z)V#460` — ICONST_2 BALOAD BALOAD IADD ALOAD 0 h.gP ISUB ICONST_0 | 50 | INVOKESTATIC h.a (III)I I2B
- `h.a(BBBBI)V#29` — ALOAD 0 h.p IADD IF_ICMPLT L1 RETURN ICONST_0 ISTORE 6 ILOAD 6 | 50 | IF_ICMPGE L3 ALOAD 0
- `h.z()V#3` — ICONST_0 ISTORE 1 ILOAD 1 | 50 | IF_ICMPGE L1 ALOAD 0
- `h.D()V#152` — ALOAD 0 h.hU ICONST_5 AALOAD ALOAD 0 h.it BALOAD AALOAD | 50 | ALOAD 0 GETFIELD h.r : [B
- `h.D()V#209` — ALOAD 0 h.hU ICONST_5 AALOAD ALOAD 0 h.it BALOAD AALOAD | 50 | BALOAD IF_ICMPGE L5
- `h.D()V#307` — AALOAD ALOAD 0 h.it BALOAD ICONST_3 IF_ICMPGE L13 BIPUSH 100 GOTO L14 | 50 | IF_ICMPGT L5 ALOAD 0
- `h.F()V#49` — LSTORE 2 ICONST_0 ISTORE 4 ILOAD 4 ALOAD 0 h.hG ILOAD 1 AALOAD | 50 | BALOAD IF_ICMPGE L8
- `h.G()V#35` — ALOAD 0 h.hJ ILOAD 1 ICONST_0 BASTORE ICONST_1 ISTORE 2 ILOAD 2 | 50 | IF_ICMPGT L5 ALOAD 0
- `h.d(I)V#283` — ICONST_5 IADD I2B BASTORE RETURN ICONST_1 ISTORE 2 ILOAD 2 | 50 | IF_ICMPGT L53 SIPUSH 16447
- `a.<init>(Laow2;)V#83` — UTFIELD a.cv : [[S ALOAD 0 SIPUSH 14472 NEWARRAY T_SHORT PUTFIELD a.el : [S ALOAD 0 BIPUSH 7 | 50 | MULTIANEWARRAY [[B 2 PUTFIELD a.ev : [[B
- `a.run()V#92` — 2 ICONST_4 SIPUSH 128 MULTIANEWARRAY [[[I 3 PUTFIELD a.ch : [[[I ALOAD 0 INVOKESPECIAL a.i ()V ALOAD 0 | 50 | INVOKESPECIAL a.b (I)V ALOAD 0

## Situs IDIV/TEAM/EV (patch berpola)
Daftar lengkap ada di `an/cls50b.json` (kunci -> [kelas, catatan]).
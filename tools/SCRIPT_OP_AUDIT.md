# Audit Script OP AoW2 (editor)

Sumber: bytecode jar s6p + 51 map asli (30 `mapN` + 14 `cc/m*` + 7 misi campaign `miN`/`m<base>`),
total 2058 event. Format data script tidak berubah: event = `{op, x, y, a, b, group}`, script jalan
berurutan, tiap event menunggu `b * 10` tik sesudah event sebelumnya (jeda dibaca penjadwal untuk semua OP).
Map lama round-trip byte identik: nilai field yang tidak dipakai OP tidak diubah/dinolkan saat simpan.

Hitungan `[dipakai Nx di peta bawaan]` di menu OP = kemunculan di `map1`–`map15` saja
(op20=263, 21=132, 22=18, 23=16, 24=15, 25=15, 26=0, 27=83, 28=4, 29=15, 30=0, 31=0, 32=1, 33=75,
34=1, 35=8, 36=2, 37=0, 38=0, 39=0). Op37/38/39 tidak ada di peta bawaan tetapi dipakai di campaign.

## Tabel per OP

| OP | Efek | Field terpakai | Rentang sah / preset A |
|----|------|----------------|------------------------|
| 20 | AI: atur unit produksi grup, A = kelas pabrik*30 + kode unit | A, grup, jeda | grup 0–2; A < 90 (A ≥ 90 crash `iw`, ditolak); pola sah A%30 ≤ 11 |
| 21 | AI: serangan berkala grup lewat Route, selang A*200 tik | A, grup, jeda | grup 0–2; A ≥ 128 terbaca negatif = tidak pernah menyerang |
| 22 | Label awal loop, tidak melakukan apa-apa | jeda (A diabaikan) | preset A 0, 2, 255 |
| 23 | Ulang ke label: badan loop jalan A+1 kali total | A, jeda | A=0 tidak mengulang, 255 terus; preset termasuk 15, 30 |
| 24 | Awal misi: aturan menang A + parameter skor X/Y (**bukan posisi kamera**) | X skor waktu, Y skor akhir, A, jeda | X: bonus waktu maks(0, X*500 − waktu/20); Y: skala skor akhir Y*100 bila X>0 (bawaan X=Y=2); tanpa validasi posisi/penanda/pilih-dari-peta |
| 25 | Kredit awal pemain X*10 / musuh Y*10 + aturan kalah A (**bukan posisi**) | X kredit pemain, Y kredit musuh, A, jeda | tanpa validasi posisi/penanda/pilih-dari-peta; daftar tampil `kredit 500/500` |
| 26 | AI: pindah titik kumpul ke-A grup yang **sudah ada** ke (x,y); tidak menambah jumlah titik | x, y, A, grup, jeda | A 0–3, grup 0–2, posisi di dalam peta; hanya terpakai bila A < jumlah titik kumpul grup di data map |
| 27 | Spawn unit di (x,y), A = kode komposisi, grup ≥ 3 = pemain | x, y, A, grup, jeda | posisi di dalam peta; pola sah A < 90 dan A%30 ≤ 11 (label crash/rusak dipertahankan) |
| 28 | Tampilkan pesan nomor A (+ dasar misi) | A, jeda | preset mengikuti tabel pesan map |
| 29 | Tampilkan pesan baku #50; A = offset teks layar/tujuan misi | A, jeda | preset mengikuti tabel pesan map (0–3) |
| 30 | AI: hapus unit produksi grup (A=0 kedua kelas pabrik) | A, grup, jeda | A 0–2, grup 0–2 |
| 31 | AI: hentikan serangan berkala grup (kebalikan op21) | grup, jeda (A diabaikan) | grup 0–2 |
| 32 | AI: ganti daftar tipe bangunan yang **dibangun ulang** grup dengan preset resource (**bukan gelombang serang**) | A, grup, jeda | A hanya 0–3 (≥4 rusak/crash, ditolak), grup 0–2; 0=kosong tidak bangun ulang, 1=preset 23 bangunan, 2=preset 15, 3=preset 3 (8,9,8) |
| 33 | Multi-fungsi: A=0/1 aktifkan AI grup (+tembok zona), 2–9 pengali pemain, 10–19 pengali musuh (gw=A+1), 20–28 teknologi, 29 flag iK, ≥30 tebar rintangan di zona grup | A, jeda; grup hanya A=0, 1, ≥30 | grup 0–2 untuk A=0/1/≥30; pengali hanya aktif kesulitan >0 lewat rumus difficulty, bukan persis xA/10; preset termasuk 11,12,13,14,16,220; A=29 perilaku belum dirinci |
| 34 | Teks kemenangan: pesan nomor A (+ dasar misi) | A, jeda | preset A 2, 3, 4, 6 |
| 35 | Gerakkan semua unit grup ke (x,y), A diabaikan | x, y, grup, jeda | posisi di dalam peta; preset A 0, 1, 68 |
| 36 | Pindah kursor pemain dan kamera ke (x,y), A diabaikan game | x, y, jeda | posisi di dalam peta; preset A mengikuti nilai asli 0, 1, 4, 5, 32, 68 |
| 37 | Buka kabut di (x,y), radius A | x, y, A, jeda | A 0–15 (di luar itu membaca tabel lain, ditolak); preset A 5, 6 |
| 38 | Gerbang spawn: izin Op27 berikutnya bila unit pemain + A ≤ 100 | A, jeda | terhalang (>100): izin **tidak** hangus, tetap menggerbangi Op27 sesudahnya; spawn jalan dan A>0: event sesudah Op27 dilewati lalu izin dihapus; preset A 1, 2, 3, 5, 10 |
| 39 | Pesan tutorial A (+ dasar misi), hanya bila tutorial aktif | A, jeda | preset A 3, 5, 6, 7, 8, 9 |

## Aturan menang/kalah A (op24/op25)

Ambang slot adalah **A > 100**, bukan > 50:

- A=0: menang/kalah bila semua unit + bangunan musuh/pemain habis.
- A=1: menang/kalah bila semua entitas musuh/pemain kategori tipe 0/8 (CC/HQ) habis.
- Op24 A=2: menang langsung.
- A=101–127: slot unit pertama sejumlah A−100 (menang: semua slot musuh itu mati;
  kalah: salah satu slot pemain itu mati). Preset editor 0, 1, 2, 101, 102 (op24) dan
  0, 1, 52, 101, 102 (op25).
- A=3–100 (op25: 2–100): tidak ada syarat menang/kalah dari kematian — editor memberi peringatan.
  Khusus op25 A=52 yang dipakai 12 map asli adalah warisan data lama dan **tidak berefek** di game;
  label editor menyatakan itu apa adanya, bukan aturan kalah.

## Validasi editor

`MapScript.validateEvent` menolak hanya nilai yang crash/merusak atau posisi di luar peta:
posisi op26/27/35/36/37 di dalam peta; grup 0–2 untuk op20, 21, 26, 30, 31, 32 dan op33 A=0/1/≥30;
A op20 < 90; A op26 0–3; A op30 0–2; A op32 0–3; A op37 0–15.
Semua 2058 event map asli lolos, termasuk op24 y=50/70/80 di map setinggi 40–80 (dulu 23/51 event
op24 asli ditolak editor karena x,y disangka posisi kamera) dan nilai field tak terpakai warisan
(mis. op34 grup 2, op36/37/38 grup 3). Dialog menonaktifkan + melabeli field yang tidak dipakai OP
terpilih tanpa mengubah nilainya; tombol "Pilih X,Y dari peta" dan penanda di map hanya untuk OP
posisional 26/27/35/36/37.

Verifikasi: `tools/test/ScriptOpAuditTest.java` (51 map, 2058 event lolos validasi, round-trip script
byte identik, hitungan menu cocok data, preset memuat nilai asli, nilai crash ditolak).

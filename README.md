# Art of War 2 - Global Liberation (Android)

<img width="372" height="360" alt="Global_Liberation" src="https://github.com/user-attachments/assets/b1fb3040-d254-40da-94a3-3ca6750bddee" />

Port Android dari game J2ME `Art of War 2 - Global Liberation.jar`

## Build lewat GitHub Actions
1. Tab **Actions** > **Build APK** > **Run workflow**.
2. Setelah selesai, unduh artifact **AoW2-GL-Android**.

## Yang sudah ada
- **Layar:** landscape (`sensorLandscape`): 16 baris tetap, jumlah kolom peta mengikuti rasio layar HP (8..24; 20:9 -> 23 kolom); layar non-peta (menu/Pause/Info/Peta Besar) lebar 240 di tengah. Mode portrait lama: set `MainActivity.LANDSCAPE=false` dan `screenOrientation=portrait`. (Catatan lama:) portrait layar penuh, lebar 8 kolom (240 px game), jumlah baris peta mengikuti rasio layar HP (16..28). Menu utama, Pause, Info bangunan, dan Peta Besar tampil 240x320 di tengah. Nearest-neighbor, rasio terjaga.
- **Kontrol sentuh** (`Touch.java`): tap = kursor, tap ke-2 = OK, saat ada unit terseleksi tap = gerak/serang.
- **Geser kamera** per piksel, 60 FPS (`PanCam.java`).
- **HUD bawah baru** (`HudOverlay.java`): 4 kotak slot grup 1/3/7/9 berisi jumlah unit, menu unit, menu bangunan, soft key kiri/kanan, kotak jumlah unit terseleksi.
- **Suara** (wav/midi) multi-thread lewat MediaPlayer/SoundPool, simpanan game (RMS) di penyimpanan privat aplikasi.
- **Interpolasi animasi gerak unit 60 FPS** `UnitSmooth.java`: gambar meluncur dari posisi tampil ke posisi baru selama ~1 tick (tertinggal maks 1 tick; logika tidak diubah). Aktif hanya eQ=1, aL=-1, dan opsi grafis halus game `a.bi`. Lompatan > 24 px atau tidak digambar > 300 ms = langsung. TIDAK termasuk: frame animasi sprite (langkah kaki), peluru/ledakan, tetap kecepatan asli.

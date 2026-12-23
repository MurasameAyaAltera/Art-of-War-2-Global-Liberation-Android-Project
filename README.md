# Art of War 2 - Global Liberation (Android)

<img width="1488" height="1440" alt="AOW GL" src="https://github.com/user-attachments/assets/bc30715b-a0d9-4c27-b6ab-4948b6584618" />


Port Android dari game J2ME `Art of War 2 - Global Liberation.jar`

## Fitur Port Android:
- **Layar:** landscape (`sensorLandscape`): 16 baris tetap, jumlah kolom peta mengikuti rasio layar HP (8..24; 20:9 -> 23 kolom); layar non-peta (menu/Pause/Info/Peta Besar) lebar 240 di tengah. Mode portrait lama: set `MainActivity.LANDSCAPE=false` dan `screenOrientation=portrait`.
- **Full kontrol sentuh** (`Touch.java`): tap = kursor, tap ke-2 = OK, saat ada unit terseleksi tap = gerak/serang.
- **Geser kamera** per piksel, 60 FPS (`PanCam.java`).
- **HUD bawah baru** (`HudOverlay.java`): 4 kotak slot grup 1/3/7/9 berisi jumlah unit di sebelah kiri. 4 kotak slot menu unit, menu bangunan disebelah kanan, soft key kiri/kanan, kotak jumlah unit terseleksi.
- **Suara** (wav/midi) multi-thread lewat MediaPlayer/SoundPool, simpanan game (RMS) di penyimpanan privat aplikasi.
- **Interpolasi animasi gerak unit 60 FPS** `UnitSmooth.java`: gambar meluncur dari posisi tampil ke posisi baru selama ~1 tick (tertinggal maks 1 tick; logika tidak diubah). Aktif hanya eQ=1, aL=-1, dan opsi grafis halus game `a.bi`. Lompatan > 24 px atau tidak digambar > 300 ms = langsung. TIDAK termasuk: frame animasi sprite (langkah kaki), peluru/ledakan, tetap kecepatan asli.

## Fitur Tag Team Mod:
- **Confederation & Resistance (Ungu) vs. Confederation & Resistance (Hijau)**
  - Pemain jadi Tim Ungu. Pemain bisa memakai Confederation & Resistance (Ungu).
  - Musuh jadi Tim Hijau. AI Musuh bisa memakai Confederation & Resistance (Hijau).
- **Multiple Custom Campaign**
  - Bisa menambahkan sampai 8 cerita dan tiap cerita maksimal 20 misi. Bisa dibuat pakai Map Editor.
  - Save data tiap cerita tersimpan sendiri-sendiri.
- **New Custom Map**
  - Bisa menambahkan 100 Custom Map dengan Map Editor.
- **Random Map Generator**
  - Persentase acak pada terrain, objek, dan jumlah bangunan musuh bisa diatur sebelum mulai di pengaturan Random Map.
- **Map Editor**
  - Map bisa diedit dan disimpan langsung di dalam game tanpa perlu install ulang APK.
- **Status Modifier**
  - Damage: Menambahkan bonus Damage ke Unit (Maksimal Stat 127).
  - Defend: Menambahkan bonus Defend ke Unit (Maksimal Stat 127).
  - Speed: Menambahkan bonus Speed ke Unit (Maksimal Stat 9).
  - Cooldown: Mengurangi waktu dalam membuat Bangunan, memproduksi Unit, melakukan Research.
- **Record**
  - Menyimpan statistik permainan. Total musuh yang dikalahkan, total bangunan yang dihancurkan, dan total waktu bermain.
- **New SFX**
  - Penambahan SFX saat pasukan dan bangunan menembak.
  - Penambahan SFX saat bangunan atau kendaraan hancur dan saat tentara mati.
  - Volume tiap pasukan dan bangunan bisa dikecilkan atau dimatikan di pengaturan jika terlalu ramai.
- **New Difficulty**
  - Menambahkan tingkat kesulitan.
  - Kesulitan terdiri dari Easy, Normal, Hard, Ultimate, Impossible.
- **Multi Language**
  - Tersedia Bahasa Inggris dan Bahasa Indonesia.
  - Bisa diganti di Pengaturan.
- **Auto Siege**
  - Penambahan Auto Siege dan Manual Siege. Bisa diubah di Pengaturan.
  - Dalam Auto Siege, saat ada musuh terdeteksi, unit yang punya Mode Siege akan otomatis masuk ke Mode Siege, saat tidak ada musuh akan membatalkan Mode Siege.
  - Siege yang diaktifkan dari menu perintah tidak akan dibatalkan.
  - Pengaturan Manual Siege berjalan seperti aslinya.
- **New Limit**
  - Batas Unit dan Bangunan dinaikkan ke 100. (Tipe data byte telah diubah jadi short, save data v0.1.0 dan v0.1.1 tidak berfungsi).
- **Max Zoom**
  - Pada menu Map bisa di Zoom sekali lagi, Zoom terakhir memaksimalkan ukurannya.
- **Custom BGM**
  - Bisa memilih BGM di pengaturan.
  - Tersedia 4 BGM, jika kurang bisa ditambahkan sendiri BGM berformat MIDI atau MP3 ke `com.aowmod.gl.android/files/bgm/`.
  - Bisa muat 10 Slot BGM.


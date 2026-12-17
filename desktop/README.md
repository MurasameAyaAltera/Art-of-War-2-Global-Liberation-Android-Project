# AoW2 GL untuk Windows (tahap 1)

Kode game dan kode port Android dipakai apa adanya; `desktop/src/android/` hanyalah tiruan API Android di atas Java2D / Java Sound.

## Main
Pasang Java 17+ (mis. Temurin), lalu klik dua kali `AoW2GL.jar` atau `AoW2GL.bat`.

| Aksi | Kontrol |
|---|---|
| Ketuk / tahan / geser | klik kiri / tahan / seret |
| Softkey kiri / kanan | F1 / Esc |
| Arah, OK, angka | panah, Enter/Spasi, 0-9 |
| Layar penuh | F11 (`--window` untuk mulai berjendela) |

Save: `%APPDATA%\AoW2GL`.

## Build
`bash desktop/build.sh` -> `desktop/out/AoW2GL.jar`. EXE tanpa perlu pasang Java: jalankan workflow `windows.yml` di GitHub Actions.

## Uji tanpa layar
`java -Djava.awt.headless=true -jar AoW2GL.jar --script s.txt` (wait ms | tap x y | hold x y ms | drag x1 y1 x2 y2 | shot f.png).

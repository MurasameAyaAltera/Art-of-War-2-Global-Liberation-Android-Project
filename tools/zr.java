/** Validasi penaruhan bangunan pemain (default package, ikut jar game).
 *
 *  Dipasang oleh RangeConstructionPatch (s6i), diperbarui EdgePatch (s6k) dan
 *  BoxClampPatch (s6l: clamp kotak ke dalam peta).
 *  zr.clamp(this) dipanggil di AWAL e.W() (gambar kotak, SEBELUM zm.preview yang
 *  menggambar kotak) dan di awal zr.rng; zr.rng(this) dipanggil di e.W() (sesudah
 *  zm.preview) dan e.c(III)Z (konfirmasi, sesudah zm.refresh), jadi e.aH yang
 *  ditinggalkan zm untuk mine bisa ditimpa di sini bila perlu. Urutan itu penting:
 *  zm.preview/refresh mengisi aH untuk mine (zm.clear), zr sesudahnya menegakkan
 *  batas peta untuk SEMUA bangunan. Guard zr.inside di awal e.c tetap menolak
 *  konfirmasi yang kursornya dipaksa keluar peta tanpa frame gambar dulu.
 *
 *  Dua aturan, dua-duanya "1 petak saja keluar = kotak merah + konfirmasi ditolak":
 *  1. Batas peta (EdgePatch, semua bangunan termasuk MINE dan dinding 1x1):
 *     seluruh footprint harus di dalam peta, 0 <= as, as+lebar <= e.i.g (lebar peta),
 *     0 <= at, at+tinggi <= e.i.h (tinggi peta). Bytecode asli e.c/e.W TIDAK punya
 *     cek ini sama sekali: loop footprint hanya membaca e.dS (short[128][128]) dan
 *     bitset terrain, jadi petak di luar peta (< 128) terbaca kosong/lolos. Kursor
 *     selalu ter-clamp ke dalam peta (Touch.tileAt: 0..g-1, 0..h-1; tombol arah sama),
 *     jadi jangkar selalu di dalam dan footprint hanya bisa menjulur ke KANAN/BAWAH —
 *     persis keluhan user (4x4 di bawah CC yang sisa 1 petak tetap terbangun).
 *  2. Range Construction CC/HQ (RangeConstructionPatch, bukan mine): SELURUH petak
 *     footprint harus di dalam range hijau (dx*dx + dy*dy <= e.ff^2 dari pusat
 *     bangunan utama mana pun yang hidup & selesai dibangun; tipe 0 CC / 8 HQ,
 *     ff=20, riset -> 25). Lebih ketat dari e.r asli yang hanya mengecek pusat kotak.
 *     CC/HQ baru tidak dikecualikan. MINE (aG 21..23) tetap aturan sendiri
 *     (zm.clear: tidak ada entitas musuh dalam k*k+j*j <= 27 petak), hanya batas
 *     peta yang ikut menegakkannya.
 *
 *  inside(e) dipakai EdgePatch sebagai guard di awal e.c(III)Z: footprint di luar
 *  peta -> konfirmasi langsung false, tanpa loop e.c membaca dS di luar array
 *  (indeks negatif / >= 128 akan crash; lewat kursor memang tidak tercapai, tapi
 *  konfirmasi tidak boleh bergantung pada itu).
 *
 *  clamp(e) (BoxClampPatch s6l, permintaan user "kotaknya juga tidak bisa
 *  menembus batas map"): jangkar kotak (e.as/e.at) dijepit ke
 *  [0, g-lebar] x [0, h-tinggi] sehingga SELURUH footprint selalu di dalam peta;
 *  geser ke kanan/bawah berhenti mepet tepi, bukan merah menjulur keluar.
 *  Tombol arah asli (e.v/e.x) sebenarnya sudah begini (cek as+gz[18]-1 >= g-1);
 *  yang menembus adalah jalur sentuh Android (Touch.setCursorTile menaruh
 *  jangkar di petak tepi terakhir) dan konfirmasi Peta Besar. Clamp di e.W
 *  menutup semua jalur itu sebelum kotak digambar; Touch juga menjepit petak
 *  tap-nya supaya tap kedua di tepi tetap membangun. e.au/e.av hanya ikut
 *  digeser bila memang sedang menunjuk petak kursor yang sama (cermin kursor),
 *  jangkar seleksi yang beda tidak disentuh. Kursor normal (aG < 0) bebas. */
final class zr {
    static void clamp(e e) {
        if (e.aG < 0) return;                         // bukan mode bangun: kursor bebas ke petak tepi
        int mx = e.i.g - e.h.gz[18][e.aG];
        int my = e.i.h - e.h.gz[19][e.aG];
        if (mx < 0) mx = 0;
        if (my < 0) my = 0;
        int x = e.as < 0 ? 0 : e.as > mx ? mx : e.as;
        int y = e.at < 0 ? 0 : e.at > my ? my : e.at;
        if (x != e.as) { if (e.au == e.as) e.au = (byte) x; e.as = (byte) x; }
        if (y != e.at) { if (e.av == e.at) e.av = (byte) y; e.at = (byte) y; }
    }

    static boolean inside(e e) {
        if (e.aG < 0) return true;                    // bukan mode bangun
        return e.as >= 0 && e.at >= 0
                && e.as + e.h.gz[18][e.aG] <= e.i.g
                && e.at + e.h.gz[19][e.aG] <= e.i.h;
    }

    static void rng(e e) {
        if (e.aG < 0) return;                         // bukan mode bangun
        clamp(e);                                     // kotak tidak menembus tepi (di e.c guard inside sudah menolak duluan)
        if (!inside(e)) { e.aH = false; return; }     // 1 petak keluar peta = merah
        if (e.aG >= 21 && e.aG <= 23) return;         // mine: aH dari zm.clear, cukup batas peta
        int ff = e.ff, r2 = ff * ff;
        int lo = e.h.fg * 100 + 1, hi = (e.h.fg + 1) * 100;
        for (int y = e.at; y < e.at + e.h.gz[19][e.aG]; y++) {
            for (int x = e.as; x < e.as + e.h.gz[18][e.aG]; x++) {
                boolean ok = false;
                for (int j = lo; j <= hi && !ok; j++) {
                    if ((e.eu[10854 + j] + 1 & 255) <= 1 || (e.eu[12060 + j] & 1) != 0
                            || e.ah[e.ai[94] + e.eu[11256 + j]] % 3 != 0) continue;
                    int dx = x - e.eu[10452 + j], dy = y - e.eu[10653 + j];
                    ok = dx * dx + dy * dy <= r2;
                }
                if (!ok) { e.aH = false; return; }     // 1 petak keluar range = merah
            }
        }
        e.aH = true;
    }
}

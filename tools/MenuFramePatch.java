import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Sisa sudut bingkai seleksi menu (laporan user 2026-12-23, jar s6o -> s6p).
 *
 *  Gejala: CUSTOM GAME (CUSTOM CAMPAIGN terpilih) -> daftar CUSTOM CAMPAIGN
 *  (MIRROR WAR/FOREST BATTLE): tanda putih kecil kiri-kanan setinggi baris
 *  MIRROR WAR, di tepi dalam panel. Terukur sim (strip 240, koordinat layar
 *  game): piksel terang sisa di (42..44,164..166) dan (195..197,164..166).
 *
 *  Akar: daftar campaign bukan layar game, melainkan overlay mod rmn.pt ->
 *  ccBox -> panel()+caps() yang digambar DI ATAS menu CUSTOM GAME yang masih
 *  digambar game di bawahnya (di=6, bp=2). panel() menggambar ulang isi panel
 *  dari rmbg.png hanya selebar clip x46..194 (149 px), sedangkan bingkai
 *  seleksi game untuk teks "CUSTOM CAMPAIGN" (15 huruf, terpanjang di menu
 *  itu) membentang x42..197, y164..178 — sudutnya di luar clip panel.
 *  caps() memang bertugas menutup tepi itu: strip capL x40..45 + capR
 *  x195..199 dengan warna tepi panel (CAPL/CAPR, pola genap/ganjil), TAPI
 *  stripnya hanya y167..187 (tinggi 21 mulai 167). Sudut bawah bingkai
 *  (y176..178) tertutup, sudut atas (y164..166) lolos 3 baris — persis sisa
 *  yang terlihat. Baris menu lain bingkainya lebih sempit dari clip panel
 *  (terukur semua baris menu utama + CUSTOM GAME + DIFFICULTY), jadi hanya
 *  transisi dari baris CUSTOM CAMPAIGN yang kena: daftar campaign,
 *  CONTINUE/NEW, pesan/briefing ccBox di atas di=6 bp=2. RANDOM MAP
 *  (bp=1), RECORD (bp=4), daftar CUSTOM MAP (di=44, layar game penuh),
 *  briefing misi (di=6 bp=0) dan kembali ke menu sebelumnya terukur bersih.
 *
 *  Perbaikan: strip caps diperpanjang 3 baris ke atas, y164..187 (bawah dan
 *  paritas pola genap/ganjil per baris layar tidak berubah):
 *    rmn.capImg: tinggi 21 -> 24 (3 situs), basis paritas 167 -> 164 (1)
 *    rmn.caps:   drawImage y 167 -> 164 (2 situs, capL + capR)
 *  Warna CAPL/CAPR cocok dengan tepi panel bersih di y164..166 (selisih
 *  <=2 per kanal, terukur sim), jadi tidak ada garis/potongan baru.
 *
 *  Pakai SEKALI di atas s6o:
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/MenuFramePatch.java masuk.jar keluar.jar
 *  Gagal keras bila jumlah situs tidak persis (termasuk sudah dipatch).
 *  Hanya rmn.class berubah; frame dihitung ulang (COMPUTE_FRAMES,
 *  getCommonSuperClass = Object seperti ShortIds/MinePatch). */
public class MenuFramePatch {
  static MethodNode method(ClassNode c, String name, String desc) {
    for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
    throw new IllegalStateException(c.name + "." + name + desc + " tidak ada");
  }
  /** Ganti semua push `from` (bipush/sipush) di metode jadi sipush `to`. */
  static int replacePush(MethodNode m, int from, int to) {
    int k = 0;
    for (AbstractInsnNode i : m.instructions.toArray())
      if ((i.getOpcode() == Opcodes.BIPUSH || i.getOpcode() == Opcodes.SIPUSH)
          && ((IntInsnNode) i).operand == from) {
        m.instructions.set(i, new IntInsnNode(Opcodes.SIPUSH, to)); k++;
      }
    return k;
  }
  static byte[] write(ClassNode c) {
    ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
      protected String getCommonSuperClass(String a, String b) { return "java/lang/Object"; }
    };
    c.accept(w); return w.toByteArray();
  }
  public static void main(String[] a) throws Exception {
    if (a.length != 2) { System.err.println("pakai: MenuFramePatch masuk.jar keluar.jar"); System.exit(2); }
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream();
    int h = 0, p1 = 0, p2 = 0; boolean seen = false;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes(); String n = en.getName();
        if (n.equals("rmn.class")) {
          seen = true;
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          MethodNode capImg = method(c, "capImg", "([I[I)Ljavax/microedition/lcdui/Image;");
          MethodNode caps = method(c, "caps", "(Ljavax/microedition/lcdui/Graphics;)V");
          h = replacePush(capImg, 21, 24);
          p1 = replacePush(capImg, 167, 164);
          p2 = replacePush(caps, 167, 164);
          b = write(c);
        }
        JarEntry e2 = new JarEntry(n); e2.setTime(en.getTime());
        out.putNextEntry(e2); out.write(b); out.closeEntry();
      }
    }
    if (!seen || h != 3 || p1 != 1 || p2 != 2)
      throw new IllegalStateException("situs tidak persis: capImg 21->24=" + h + " (wajib 3), "
          + "capImg 167->164=" + p1 + " (wajib 1), caps 167->164=" + p2 + " (wajib 2)"
          + " — jar mungkin sudah dipatch / bukan s6o");
    try (OutputStream os = new FileOutputStream(a[1])) { os.write(bos.toByteArray()); }
    System.out.println("OK 6 situs (capImg tinggi 21->24 x3, paritas 167->164, caps y 167->164 x2)");
  }
}

import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Tiga masalah MINE (permintaan user 2026-12-23, jar s6n -> s6o).
 *
 *  MINE (Scorpion/Frog/Varan, aG 21..23) bukan entitas bangunan: ia nilai sel
 *  hunian dS. Kode aslinya 118..120 (sisi 0) dan 121..123 (sisi 1); saat limit
 *  naik 100 unit/tim (ID sah 1..200) Tahap4aTerrain menggeser kode terrain
 *  +100 jadi 218..220 / 221..223 supaya tidak bertabrakan ID unit. Tiga situs
 *  tertinggal dari geseran itu, dan itulah akar ketiga keluhan user:
 *
 *  1. Range MINE tidak lengkap, makin ke kanan makin hilang.
 *     zm.preview meng-clip elips ke setClip(0,0,270,340) — ukuran buffer
 *     portrait lama (8 kolom). Di viewport landscape fullscreen buffer
 *     (24+1)*30=750 px, elips terpotong di x=270: kursor di kolom layar 22
 *     elipsnya hilang sama sekali (terukur sim: kiri 482 piksel hijau,
 *     kanan 0). Clip juga tidak dipulihkan, jadi kotak bangun sesudahnya
 *     ikut terpotong. Perbaikan: clip = Bridge.bufW x Bridge.bufH (ukuran
 *     buffer nyata, mengikuti cols Show 24 / Hide 22).
 *
 *  2. MINE dibangun pemain mengeluarkan unit musuh.
 *     zm.tile masih menulis kode lama 118+3*fg+(aG-21). fg pemain = 0, jadi
 *     sel MINE pemain = 118..120 — persis ID unit musuh yang sah (101..200).
 *     Sel itu dibaca di mana-mana sebagai unit musuh 118/119/120: bisa
 *     ditarget/diserang unit pemain, menghalangi jalan seperti unit, dan
 *     sprite MINE sendiri tidak digambar (zm.ground sudah memakai 218).
 *     Perbaikan: zm.tile menulis 218+3*fg+(aG-21) (pemain 218..220, sejalan
 *     zm.ground, save/load e.an/ao yang menyimpan 218..223 sebagai v-221,
 *     dan MINE AI musuh h.g yang menanam 221..223).
 *
 *  3. Unit menginjak MINE musuh: MINE tidak hancur, unit tidak kena apa-apa,
 *     dan petaknya kadang tidak bisa dibangun Wall.
 *     Pemicu ledakan di h.s() (gerak unit) masih memeriksa tanah di bawah
 *     unit (kolom 49) terhadap rentang lama 121-3*gE..123-3*gE, padahal sel
 *     MINE sekarang 218..223 — tidak pernah cocok, jadi MINE yang diinjak
 *     tidak pernah meledak dan selnya tetap terisi selamanya (Wall 1 petak
 *     di situ ditolak seperti masih ada MINE, persis laporan user).
 *     Perbaikan: rentang 221-3*gE..223-3*gE dan gn=(v-218)%3.
 *     Perilaku asli sesudahnya (sudah benar, tidak diubah): gn memicu
 *     ledakan h.c(x,y) — damage area Scorpion 15 radius 1, Frog 30 radius 2,
 *     Varan 80 radius 1 (Varan hanya dipicu infanteri), tanah kolom 49
 *     dikosongkan sebelum ledakan jadi sel bersih sesudahnya (termasuk bila
 *     unit penginjak mati kena ledakan), MINE sendiri tidak meledak diinjak
 *     pemiliknya. Ledakan proyektil di sel MINE (h.v, sudah 218..223) juga
 *     membersihkan sel.
 *
 *  Pakai SEKALI di atas s6n:
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/MinePatch.java masuk.jar keluar.jar
 *  Gagal keras bila jumlah situs tidak persis (termasuk sudah dipatch).
 *  Hanya zm.class + h.class berubah; frame dihitung ulang (COMPUTE_FRAMES,
 *  getCommonSuperClass = Object seperti ShortIds). */
public class MinePatch {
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
    if (a.length != 2) { System.err.println("pakai: MinePatch masuk.jar keluar.jar"); System.exit(2); }
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream();
    int total = 0; boolean seenZm = false, seenH = false;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes(); String n = en.getName();
        if (n.equals("zm.class")) {
          seenZm = true;
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          // (1) zm.preview: sipush 270 -> Bridge.bufW, sipush 340 -> Bridge.bufH
          MethodNode pv = method(c, "preview", "(Le;)V");
          int k1 = 0, k2 = 0;
          for (AbstractInsnNode i : pv.instructions.toArray()) {
            if (i.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) i).operand == 270) {
              pv.instructions.set(i, new FieldInsnNode(Opcodes.GETSTATIC,
                  "javax/microedition/lcdui/Bridge", "bufW", "I")); k1++;
            } else if (i.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) i).operand == 340) {
              pv.instructions.set(i, new FieldInsnNode(Opcodes.GETSTATIC,
                  "javax/microedition/lcdui/Bridge", "bufH", "I")); k2++;
            }
          }
          if (k1 != 1 || k2 != 1)
            throw new IllegalStateException("zm.preview clip situs 270=" + k1 + " 340=" + k2
                + " harusnya 1/1 (sudah dipatch?)");
          // (2) zm.tile: bipush 118 -> sipush 218
          int k3 = replacePush(method(c, "tile", "(ILe;)S"), 118, 218);
          if (k3 != 1)
            throw new IllegalStateException("zm.tile situs 118=" + k3 + " harusnya 1 (sudah dipatch?)");
          total += k1 + k2 + k3; b = write(c);
        } else if (n.equals("h.class")) {
          seenH = true;
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          // (3) h.s pemicu ledakan: 121->221, 123->223, 118->218 (x2: cek Varan + gn)
          MethodNode s = method(c, "s", "()V");
          int k1 = replacePush(s, 121, 221);
          int k2 = replacePush(s, 123, 223);
          int k3 = replacePush(s, 118, 218);
          if (k1 != 1 || k2 != 1 || k3 != 2)
            throw new IllegalStateException("h.s situs 121=" + k1 + " 123=" + k2 + " 118=" + k3
                + " harusnya 1/1/2 (sudah dipatch?)");
          total += k1 + k2 + k3; b = write(c);
        }
        out.putNextEntry(new JarEntry(n)); out.write(b); out.closeEntry();
      }
    }
    if (!seenZm || !seenH) throw new IllegalStateException("zm.class/h.class tidak ada di jar masuk");
    try (FileOutputStream f = new FileOutputStream(a[1])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + total + " (zm.preview clip bufW/bufH, zm.tile 118->218, h.s pemicu 221..223)");
  }
}

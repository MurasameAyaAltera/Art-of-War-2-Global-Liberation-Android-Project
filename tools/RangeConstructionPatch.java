import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Bug Range Construction (garis hijau CC/HQ): bangunan bisa dibangun di mana saja lewat sentuhan.
 *
 *  Akar (bytecode, jar awal sleep maupun s6h sama): validitas range = e.aH, dihitung e.r()V
 *  (pusat kotak harus <= e.ff petak dari pusat bangunan utama sendiri; ff=20, riset case 23 -> 25;
 *  bangunan utama = ah[ai[94]+tipe] % 3 == 0, hidup, kolom 60 bit0 = 0). e.r() aslinya HANYA
 *  dipanggil (1) sesudah tombol arah 2/4/6/8 di mode bangun dan (2) konfirmasi Peta Besar.
 *  Di J2ME kursor memang hanya bergerak lewat tombol arah. Touch.java (Android) memindah kursor
 *  langsung (setCursorTile: e.as/e.at) tanpa tombol arah, dan e.aH diisi true saat mode bangun
 *  dimulai -> aH basi (true terus). Kotak selalu putih dan e.c(III)Z (konfirmasi, dipanggil e.s
 *  saat FIRE) mengembalikan aH itu -> bangun lolos di mana saja. Bukan patch limit 100/viewport:
 *  e.r/e.c/gambar elips di e.U identik dengan jar sleep (selain 50->100 dan stride).
 *
 *  Aturan footprint (permintaan user, LEBIH KETAT dari asli): e.r asli hanya mengecek pusat kotak,
 *  jadi separuh bangunan bisa menjulur keluar garis hijau. Kelas baru zr (tools/zr.java) mengecek
 *  SELURUH petak footprint: 1 petak saja di luar semua range -> aH=false. Tiap petak cukup masuk
 *  range bangunan utama mana pun (gabungan elips hijau), tidak harus satu range yang sama.
 *  zr.rng(this) dipanggil lurus (tanpa cabang, StackMapTable lama tetap valid) di:
 *    - awal e.W()V (gambar kotak bangunan tiap frame peta; sebelum zm.preview) -> warna kotak benar
 *      untuk jalur kursor apa pun (sentuh, pan, tombol, Peta Besar);
 *    - awal e.c(III)Z (cek konfirmasi bangun) -> FIRE tidak bisa lolos walau belum ada frame gambar.
 *  zm.zone >= 0 = mode bangun BUKAN mine: mine (aG 21..23) tetap memakai sistemnya sendiri
 *  (zm.clear: tidak ada entitas musuh dalam radius k*k+j*j <= 27 petak; zm.preview/zm.refresh),
 *  persis seperti sebelumnya. CC/HQ baru TIDAK diberi pengecualian: e.r tidak membedakan tipe yang
 *  ditempatkan, jadi bangunan utama baru juga harus di dalam range yang sudah ada.
 *
 *  Pakai SEKALI di atas s6h:
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/RangeConstructionPatch.java masuk.jar zr.class keluar.jar
 *  (zr.class: javac --release 8 -cp masuk.jar:shim tools/zr.java)
 *  Gagal keras bila bentuk e.W/e.c tidak seperti yang diharapkan atau patch sudah ada. */
public class RangeConstructionPatch {
  static AbstractInsnNode first(MethodNode m) {
    AbstractInsnNode i = m.instructions.getFirst();
    while (i != null && i.getOpcode() < 0) i = i.getNext();
    return i;
  }
  static AbstractInsnNode next(AbstractInsnNode i) {
    i = i.getNext(); while (i != null && i.getOpcode() < 0) i = i.getNext(); return i;
  }
  static boolean isCall(AbstractInsnNode i, String owner, String name, String desc) {
    return i instanceof MethodInsnNode && ((MethodInsnNode) i).owner.equals(owner)
        && ((MethodInsnNode) i).name.equals(name) && ((MethodInsnNode) i).desc.equals(desc);
  }
  public static void main(String[] a) throws Exception {
    if (a.length != 3) { System.err.println("pakai: RangeConstructionPatch masuk.jar zr.class keluar.jar"); System.exit(2); }
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream(); int sites = 0;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes();
        if (en.getName().equals("zr.class")) throw new IllegalStateException("zr sudah ada: patch sudah diterapkan");
        if (en.getName().equals("e.class")) {
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          MethodNode w = null, cc = null, r = null;
          for (MethodNode m : c.methods) {
            if (m.name.equals("W") && m.desc.equals("()V")) w = m;
            if (m.name.equals("c") && m.desc.equals("(III)Z")) cc = m;
            if (m.name.equals("r") && m.desc.equals("()V")) r = m;
          }
          if (w == null || cc == null || r == null) throw new IllegalStateException("e.W/e.c(III)Z/e.r tidak lengkap");
          // e.W harus diawali aload_0; zm.preview(Le;)V
          AbstractInsnNode i = first(w);
          if (i.getOpcode() != Opcodes.ALOAD || ((VarInsnNode) i).var != 0 || !isCall(next(i), "zm", "preview", "(Le;)V"))
            throw new IllegalStateException("awal e.W bukan zm.preview(this)");
          // e.c(III)Z harus diawali aload_0, iload 1..3, zm.refresh(Le;III)V
          AbstractInsnNode j = first(cc);
          boolean ok = j.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) j).var == 0;
          for (int v = 1; v <= 3 && ok; v++) { j = next(j); ok = j.getOpcode() == Opcodes.ILOAD && ((VarInsnNode) j).var == v; }
          if (!ok || !isCall(next(j), "zm", "refresh", "(Le;III)V"))
            throw new IllegalStateException("awal e.c(III)Z bukan zm.refresh(this,n,n2,n3)");
          for (MethodNode m : new MethodNode[] { w, cc }) {
            InsnList p = new InsnList();
            p.add(new VarInsnNode(Opcodes.ALOAD, 0));
            p.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "zr", "rng", "(Le;)V", false));
            m.instructions.insert(p); sites++;
          }
          if (sites != 2) throw new IllegalStateException("situs=" + sites);
          ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS); c.accept(cw); b = cw.toByteArray();
        }
        out.putNextEntry(new JarEntry(en.getName())); out.write(b); out.closeEntry();
      }
      out.putNextEntry(new JarEntry("zr.class"));
      out.write(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[1]))); out.closeEntry();
    }
    if (sites != 2) throw new IllegalStateException("e.class tidak ditemukan, situs=" + sites);
    try (FileOutputStream f = new FileOutputStream(a[2])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + sites + " (+zr.class)");
  }
}

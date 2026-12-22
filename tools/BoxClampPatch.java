import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Kotak bangunan tidak boleh menembus batas map (permintaan user sesudah EdgePatch
 *  s6k terkonfirmasi "sudah tidak bisa dibangun"): bangunan menjulur keluar tepi
 *  sudah ditolak (kotak merah), tapi kotaknya sendiri masih bisa digeser sampai
 *  sebagian keluar peta.
 *
 *  Akar: tombol arah asli e.v/e.x sudah menjepit jangkar kotak ke footprint utuh
 *  di dalam peta (cek as+gz[18][aG]-1 >= h.g-1 sebelum as++), dan masuk mode
 *  bangun (e.A) menjepit ke viewport. Yang menembus adalah jalur sentuh Android:
 *  Touch.setCursorTile menaruh jangkar (e.as/e.at) langsung di petak tepi
 *  terakhir (Touch.tileAt hanya menjepit 0..g-1/0..h-1), jadi footprint 4x4
 *  menjulur 3 petak keluar kanan/bawah. Konfirmasi Peta Besar juga menaruh
 *  kursor tanpa cek footprint.
 *
 *  Perbaikan (kelas zr diperbarui, tools/zr.java): zr.clamp(e) menjepit jangkar
 *  ke [0, g-gz[18][aG]] x [0, h-gz[19][aG]] untuk SEMUA bangunan termasuk MINE
 *  dan dinding 1x1; kursor normal (aG<0) tidak disentuh. Dipasang:
 *    1. di AWAL e.W()V, SEBELUM zm.preview menggambar kotak, jadi tidak ada satu
 *       frame pun kotak tergambar menembus tepi, jalur gerak apa pun (sentuh,
 *       tombol arah/virtual pad, Peta Besar, masuk mode bangun dekat tepi);
 *    2. di awal zr.rng (idempoten; di e.c guard zr.inside tetap menolak duluan
 *       konfirmasi yang kursornya dipaksa keluar tanpa frame gambar).
 *  Touch.java juga menjepit petak tap saat mode bangun supaya tap kedua di petak
 *  tepi tetap membangun (tap pojok kiri atas kotak yang sudah ter-clamp).
 *  Validasi tepi/range s6k/s6i tidak berubah.
 *
 *  Pakai SEKALI di atas s6k (sudah ada zr dari RangeConstructionPatch+EdgePatch):
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/BoxClampPatch.java masuk.jar zr.class keluar.jar
 *  (zr.class: javac --release 8 -cp masuk.jar -d keluar tools/zr.java)
 *  Gagal keras bila e.W tidak diawali zm.preview (bentuk tak terduga / sudah
 *  dipatch: ada panggilan zr.clamp) atau zr.class baru tidak punya
 *  clamp/rng/inside. Hanya e.class + zr.class yang berubah. */
public class BoxClampPatch {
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
  static boolean isAload0(AbstractInsnNode i) {
    return i != null && i.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) i).var == 0;
  }
  public static void main(String[] a) throws Exception {
    if (a.length != 3) { System.err.println("pakai: BoxClampPatch masuk.jar zr.class keluar.jar"); System.exit(2); }
    byte[] zrNew = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[1]));
    ClassNode zc = new ClassNode(); new ClassReader(zrNew).accept(zc, 0);
    boolean hasClamp = false, hasRng = false, hasInside = false;
    for (MethodNode m : zc.methods) {
      if (m.name.equals("clamp") && m.desc.equals("(Le;)V")) hasClamp = true;
      if (m.name.equals("rng") && m.desc.equals("(Le;)V")) hasRng = true;
      if (m.name.equals("inside") && m.desc.equals("(Le;)Z")) hasInside = true;
    }
    if (!zc.name.equals("zr") || !hasClamp || !hasRng || !hasInside)
      throw new IllegalStateException("zr.class baru harus punya clamp/rng(Le;)V dan inside(Le;)Z");
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream();
    int sites = 0; boolean zrSeen = false;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes();
        if (en.getName().equals("zr.class")) { zrSeen = true; b = zrNew; }
        if (en.getName().equals("e.class")) {
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          MethodNode w = null;
          for (MethodNode m : c.methods)
            if (m.name.equals("W") && m.desc.equals("()V")) w = m;
          if (w == null) throw new IllegalStateException("e.W()V tidak ada");
          for (AbstractInsnNode i = w.instructions.getFirst(); i != null; i = i.getNext())
            if (isCall(i, "zr", "clamp", "(Le;)V"))
              throw new IllegalStateException("zr.clamp sudah ada di e.W: patch sudah diterapkan");
          AbstractInsnNode a0 = first(w);
          if (!isAload0(a0) || !isCall(next(a0), "zm", "preview", "(Le;)V"))
            throw new IllegalStateException("e.W tidak diawali zm.preview(this) (bentuk tak terduga, perlu s6k dulu)");
          InsnList p = new InsnList();
          p.add(new VarInsnNode(Opcodes.ALOAD, 0));
          p.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "zr", "clamp", "(Le;)V", false));
          w.instructions.insert(p); sites++;
          ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS); c.accept(cw); b = cw.toByteArray();
        }
        out.putNextEntry(new JarEntry(en.getName())); out.write(b); out.closeEntry();
      }
    }
    if (!zrSeen) throw new IllegalStateException("zr.class tidak ada di jar masuk (perlu s6i..s6k dulu)");
    if (sites != 1) throw new IllegalStateException("situs=" + sites);
    try (FileOutputStream f = new FileOutputStream(a[2])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + sites + " (zr.class diganti)");
  }
}

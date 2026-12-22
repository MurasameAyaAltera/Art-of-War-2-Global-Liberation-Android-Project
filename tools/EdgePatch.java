import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Bug tepi peta: bangunan bisa ditaruh menjulur keluar batas peta di KANAN dan BAWAH
 *  (mis. River Valley 40x40, di bawah CC hanya sisa 1 petak tapi 4x4 tetap terbangun,
 *  uang terpotong). Map lain sama.
 *
 *  Akar (bytecode): e.c(III)Z (konfirmasi) dan e.W()V (warna kotak) TIDAK punya cek
 *  batas peta sama sekali. Loop footprint-nya hanya membaca e.dS (short[128][128],
 *  hunian petak) dan bitset terrain a.ch/a.ci; petak di luar peta tapi < 128 terbaca
 *  kosong dan terrain-nya lolos, jadi e.c mengembalikan e.aH (valid range) apa adanya.
 *  Kiri/atas tidak pernah kena karena kursor selalu ter-clamp ke dalam peta
 *  (Touch.tileAt: tx 0..h.g-1, ty 0..h.h-1; gerak tombol arah sama), jadi jangkar
 *  (e.as/e.at) selalu di dalam dan footprint hanya bisa menjulur kanan/bawah.
 *  Reproduksi sim jar s6j (RangeTest bagian g, misi 1 60x40, ff=100 agar range
 *  menutupi peta): 4x4 sisa 1 petak di bawah, 4x4 1 baris/kolom keluar, 1x1 di luar
 *  kanan/bawah, mine di luar bawah — semuanya terbangun dan uang terpotong (6 GAGAL).
 *
 *  Perbaikan (kelas zr diperbarui, tools/zr.java): seluruh footprint harus di dalam
 *  peta (0 <= as, as+gz[18][aG] <= e.i.g; sama at/gz[19]/e.i.h), 1 petak saja keluar
 *  = aH=false (kotak merah) + konfirmasi ditolak. Berlaku SEMUA bangunan pemain,
 *  termasuk MINE dan dinding 1x1; aturan range s6i untuk non-mine tidak berubah,
 *  mine tetap zm.clear. AI/bangunan bawaan map tidak disentuh (jalur ini hanya
 *  penaruhan pemain e.s -> e.c, satu-satunya pemanggil e.c).
 *
 *  Dua perubahan bytecode di e.class:
 *    1. Urutan panggilan ditukar di awal e.W dan e.c: zm.preview/zm.refresh DULU,
 *       baru zr.rng. Sebelumnya zr di depan; zm menimpa aH untuk mine sesudahnya,
 *       jadi cek batas zr untuk mine tidak akan menempel. Untuk non-mine zm no-op.
 *    2. Guard di awal e.c(III)Z: if (!zr.inside(this)) return false; supaya
 *       konfirmasi di luar peta langsung ditolak tanpa loop e.c membaca dS di luar
 *       array (negatif/>=128 crash; lewat kursor tidak tercapai, tapi tidak boleh
 *       bergantung pada itu). Satu-satunya cabang baru; frame F_SAME di targetnya
 *       (locals = locals masuk, stack kosong), frame lama tetap valid.
 *  zr.class di jar diganti versi baru (punya inside()+cek batas di rng()).
 *
 *  Pakai SEKALI di atas s6j (sudah ada zr dari RangeConstructionPatch):
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/EdgePatch.java masuk.jar zr.class keluar.jar
 *  (zr.class: javac --release 8 -cp masuk.jar -d keluar tools/zr.java)
 *  Gagal keras bila bentuk e.W/e.c tidak seperti yang diharapkan (termasuk sudah
 *  dipatch: e.W diawali zm.preview / ada panggilan zr.inside) atau zr.class baru
 *  tidak punya inside/rng. */
public class EdgePatch {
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
  /** e.W/e.c harus diawali aload_0; zr.rng(this) lalu panggilan zm. Pindahkan zr ke sesudah zm. */
  static AbstractInsnNode swapAfterZm(MethodNode m, String zmName, String zmDesc, int zmArgs) {
    AbstractInsnNode a = first(m);
    if (!isAload0(a) || !isCall(next(a), "zr", "rng", "(Le;)V"))
      throw new IllegalStateException(m.name + m.desc + " tidak diawali zr.rng(this) (sudah dipatch?)");
    AbstractInsnNode zrCall = next(a);
    AbstractInsnNode b = next(zrCall);
    if (!isAload0(b)) throw new IllegalStateException(m.name + m.desc + ": sesudah zr bukan aload_0");
    AbstractInsnNode cur = b;
    for (int v = 1; v <= zmArgs; v++) {
      cur = next(cur);
      if (cur == null || cur.getOpcode() != Opcodes.ILOAD || ((VarInsnNode) cur).var != v)
        throw new IllegalStateException(m.name + m.desc + ": argumen zm." + zmName + " bukan iload " + v);
    }
    AbstractInsnNode zmCall = next(cur);
    if (!isCall(zmCall, "zm", zmName, zmDesc))
      throw new IllegalStateException(m.name + m.desc + ": bukan zm." + zmName + zmDesc + " sesudah zr.rng");
    m.instructions.remove(a);
    m.instructions.remove(zrCall);
    InsnList p = new InsnList();
    p.add(new VarInsnNode(Opcodes.ALOAD, 0));
    p.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "zr", "rng", "(Le;)V", false));
    m.instructions.insert(zmCall, p);
    return zmCall;
  }
  public static void main(String[] a) throws Exception {
    if (a.length != 3) { System.err.println("pakai: EdgePatch masuk.jar zr.class keluar.jar"); System.exit(2); }
    byte[] zrNew = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[1]));
    ClassNode zc = new ClassNode(); new ClassReader(zrNew).accept(zc, 0);
    boolean hasRng = false, hasInside = false;
    for (MethodNode m : zc.methods) {
      if (m.name.equals("rng") && m.desc.equals("(Le;)V")) hasRng = true;
      if (m.name.equals("inside") && m.desc.equals("(Le;)Z")) hasInside = true;
    }
    if (!zc.name.equals("zr") || !hasRng || !hasInside)
      throw new IllegalStateException("zr.class baru harus punya rng(Le;)V dan inside(Le;)Z");
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream();
    int sites = 0; boolean zrSeen = false;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes();
        if (en.getName().equals("zr.class")) { zrSeen = true; b = zrNew; }
        if (en.getName().equals("e.class")) {
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          MethodNode w = null, cc = null;
          for (MethodNode m : c.methods) {
            if (m.name.equals("W") && m.desc.equals("()V")) w = m;
            if (m.name.equals("c") && m.desc.equals("(III)Z")) cc = m;
          }
          if (w == null || cc == null) throw new IllegalStateException("e.W/e.c(III)Z tidak lengkap");
          for (AbstractInsnNode i = cc.instructions.getFirst(); i != null; i = i.getNext())
            if (isCall(i, "zr", "inside", "(Le;)Z"))
              throw new IllegalStateException("zr.inside sudah ada di e.c: patch sudah diterapkan");
          swapAfterZm(w, "preview", "(Le;)V", 0); sites++;
          swapAfterZm(cc, "refresh", "(Le;III)V", 3); sites++;
          // guard awal e.c: if (!zr.inside(this)) return false;
          LabelNode ok = new LabelNode();
          InsnList g = new InsnList();
          g.add(new VarInsnNode(Opcodes.ALOAD, 0));
          g.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "zr", "inside", "(Le;)Z", false));
          g.add(new JumpInsnNode(Opcodes.IFNE, ok));
          g.add(new InsnNode(Opcodes.ICONST_0));
          g.add(new InsnNode(Opcodes.IRETURN));
          g.add(ok);
          g.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
          cc.instructions.insert(g); sites++;
          ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS); c.accept(cw); b = cw.toByteArray();
        }
        out.putNextEntry(new JarEntry(en.getName())); out.write(b); out.closeEntry();
      }
    }
    if (!zrSeen) throw new IllegalStateException("zr.class tidak ada di jar masuk (perlu s6i/s6j dulu)");
    if (sites != 3) throw new IllegalStateException("situs=" + sites);
    try (FileOutputStream f = new FileOutputStream(a[2])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + sites + " (zr.class diganti)");
  }
}

import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Pemain tidak bisa menyerang Wall musuh (kind editor 25..29) maupun Wall Zona
 *  (permintaan user 2026-12-23, jar s6m).
 *
 *  Akar: penanda target dinding di kolom 19 masih nilai lama 126, sisa era limit
 *  50 unit/tim (ID unit sah 1..100; 126 = dinding, 127 = tanah/misil).
 *  Tahap6Target memindahkan penanda tanah 127 -> 255 saat limit naik 100/tim,
 *  tapi penanda dinding 126 tertinggal. Sekarang ID unit sah 1..200, jadi 126
 *  juga ID unit musuh yang sah: perintah serang dinding menulis target19=126,
 *  lalu validasi/jarak/akuisisi membacanya sebagai unit 126; bila unit itu tidak
 *  hidup target dibersihkan <1 detik dan dinding tidak pernah ditembak (bila
 *  unit 126 hidup target bertahan tapi tetap menunjuk petak dinding, dinding
 *  tetap utuh). Dinding sendiri bukan entitas: nilai sel dS 1001..1100 pemain /
 *  1101..1200 musuh (kind 25..29 -> 1101/1121/1141/1161/1181; Wall Zona h.hE
 *  diisi 1101 oleh h.E/h.G), HP terenkode di nilai sel, hancur -> sel 0.
 *  e.O() sebenarnya mengenali dinding musuh dengan benar; yang rusak penandanya.
 *
 *  Perbaikan: penanda dinding 126 -> 254 (bebas dari ID unit 1..200, beda dari
 *  penanda tanah 255, muat format save kolom ID 9-bit offset 200):
 *    1. e.O()V          3x bipush 126 -> sipush 254 (penulisan perintah serang)
 *    2. h.a(BB)V        1x bipush 126 -> sipush 254 (jk: dinding penghalang jalan)
 *    3. h.k(I)Z         1x bipush 126 -> sipush 254 (validasi target dinding:
 *                       sel tujuan harus 1001..1200; sesudah hancur sel 0 ->
 *                       target dibersihkan, tidak menembak petak kosong)
 *    4. h.k()Z gerbang siege komputer: target != 0 && target <= 200 menjadi
 *       target != 0 && (target <= 200 || target == 254), supaya unit siege
 *       komputer yang diperintah menyerang dinding pemain tetap masuk siege
 *       seperti dulu (126 lolos <=200). Cek HP a(dest, ambang, 5, 0) sesudahnya
 *       tidak berubah (dinding >= 0 seperti dulu).
 *    5. h.b(IIII)B      bipush 127 -> (target | 1) == 255, yaitu menerima
 *       penanda tanah baru 255 DAN dinding 254 untuk tipe siege 14/15/16
 *       (127 kini ID unit sah; tanpa ini perintah tanah/dinding unit siege
 *       bisa dibersihkan jalur gerak). Tanpa label baru: iconst_1, ior,
 *       sipush 255 menggantikan bipush 127, lompatan if_icmpne tetap.
 *  Situs bipush 126/127 lain (indeks tabel, koordinat, menu) tidak disentuh.
 *  Akuisisi otomatis tidak berubah: dinding diserang bila diperintah atau
 *  menghalangi jalan, seperti desain asli. Save lama berisi target19=126
 *  sesudah patch dibaca sebagai unit 126 (dulu pun sudah ambigu/rusak).
 *
 *  Pakai SEKALI di atas s6m:
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/WallMarkerPatch.java masuk.jar keluar.jar
 *  Gagal keras bila jumlah situs tidak persis (termasuk sudah dipatch).
 *  Hanya e.class + h.class berubah; frame dihitung ulang (COMPUTE_FRAMES,
 *  getCommonSuperClass = Object seperti ShortIds). */
public class WallMarkerPatch {
  static MethodNode method(ClassNode c, String name, String desc) {
    for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
    throw new IllegalStateException(c.name + "." + name + desc + " tidak ada");
  }
  /** Ganti semua bipush `from` di metode jadi sipush `to`; kembalikan jumlahnya. */
  static int replacePush(MethodNode m, int from, int to) {
    int k = 0;
    for (AbstractInsnNode i : m.instructions.toArray())
      if (i.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) i).operand == from) {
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
    if (a.length != 2) { System.err.println("pakai: WallMarkerPatch masuk.jar keluar.jar"); System.exit(2); }
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream();
    int total = 0; boolean seenE = false, seenH = false;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes(); String n = en.getName();
        if (n.equals("e.class")) {
          seenE = true;
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          int k = replacePush(method(c, "O", "()V"), 126, 254);
          if (k != 3) throw new IllegalStateException("e.O situs 126=" + k + " harusnya 3 (sudah dipatch?)");
          total += k; b = write(c);
        } else if (n.equals("h.class")) {
          seenH = true;
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          int k1 = replacePush(method(c, "a", "(BB)V"), 126, 254);
          int k2 = replacePush(method(c, "k", "(I)Z"), 126, 254);
          if (k1 != 1 || k2 != 1)
            throw new IllegalStateException("h.a(BB) situs=" + k1 + " h.k(I) situs=" + k2 + " harusnya 1/1 (sudah dipatch?)");
          // (4) gerbang siege komputer di h.k()Z: satu-satunya sipush 200 di metode ini,
          //     pola F[3819+gF] sipush 200 if_icmpgt L457; sisipkan cek ==254 -> lompat
          //     ke instruksi sesudah lompatan itu (awal cabang siege).
          MethodNode k = method(c, "k", "()Z");
          AbstractInsnNode push200 = null;
          for (AbstractInsnNode i : k.instructions.toArray())
            if (i.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) i).operand == 200) {
              if (push200 != null) throw new IllegalStateException("h.k() sipush 200 lebih dari satu");
              push200 = i;
            }
          if (push200 == null) throw new IllegalStateException("h.k() sipush 200 tidak ada");
          AbstractInsnNode jump = push200.getNext();
          while (jump != null && jump.getOpcode() < 0) jump = jump.getNext();
          if (jump == null || jump.getOpcode() != Opcodes.IF_ICMPGT)
            throw new IllegalStateException("h.k() sipush 200 tidak diikuti if_icmpgt");
          AbstractInsnNode after = jump.getNext();
          LabelNode pass = new LabelNode();
          k.instructions.insert(jump, pass);
          // muat ulang target19 persis seperti pola aslinya: F[3819+gF]
          InsnList pre = new InsnList();
          pre.add(new VarInsnNode(Opcodes.ALOAD, 0));
          pre.add(new FieldInsnNode(Opcodes.GETFIELD, "h", "F", "[S"));
          pre.add(new IntInsnNode(Opcodes.SIPUSH, 3819));
          pre.add(new VarInsnNode(Opcodes.ALOAD, 0));
          pre.add(new FieldInsnNode(Opcodes.GETFIELD, "h", "gF", "I"));
          pre.add(new InsnNode(Opcodes.IADD));
          pre.add(new InsnNode(Opcodes.SALOAD));
          pre.add(new IntInsnNode(Opcodes.SIPUSH, 254));
          pre.add(new JumpInsnNode(Opcodes.IF_ICMPEQ, pass));
          // Sisipkan SEBELUM muatan target asli (aload_0 getfield F sipush 3819
          // aload_0 getfield gF iadd saload) supaya tumpukan kosong di kedua cabang:
          // ==254 lompat ke pass dengan tumpukan kosong; selain itu muatan asli +
          // sipush 200/if_icmpgt bekerja seperti semula.
          AbstractInsnNode loadStart = push200;
          int[] pat = { Opcodes.SALOAD, Opcodes.IADD, Opcodes.GETFIELD, Opcodes.ALOAD,
                        Opcodes.SIPUSH, Opcodes.GETFIELD, Opcodes.ALOAD };
          for (int op : pat) {
            loadStart = loadStart.getPrevious();
            while (loadStart != null && loadStart.getOpcode() < 0) loadStart = loadStart.getPrevious();
            if (loadStart == null || loadStart.getOpcode() != op)
              throw new IllegalStateException("h.k() pola muat target19 sebelum sipush 200 tidak cocok");
          }
          k.instructions.insertBefore(loadStart, pre);
          // (5) h.b(IIII)B: bipush 127 -> (target|1)==255
          MethodNode bm = method(c, "b", "(IIII)B");
          int k3 = 0;
          for (AbstractInsnNode i : bm.instructions.toArray())
            if (i.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) i).operand == 127) {
              InsnList l = new InsnList();
              l.add(new InsnNode(Opcodes.ICONST_1));
              l.add(new InsnNode(Opcodes.IOR));
              l.add(new IntInsnNode(Opcodes.SIPUSH, 255));
              bm.instructions.insertBefore(i, l);
              bm.instructions.remove(i); k3++;
            }
          if (k3 != 1) throw new IllegalStateException("h.b(IIII) situs 127=" + k3 + " harusnya 1 (sudah dipatch?)");
          total += k1 + k2 + k3 + 1; b = write(c);
        }
        out.putNextEntry(new JarEntry(n)); out.write(b); out.closeEntry();
      }
    }
    if (!seenE || !seenH) throw new IllegalStateException("e.class/h.class tidak ada di jar masuk");
    try (FileOutputStream f = new FileOutputStream(a[1])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + total + " (e.O x3, h.a(BB), h.k(I), gerbang siege h.k(), h.b 127->254/255)");
  }
}

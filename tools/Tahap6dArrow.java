import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Tahap 6d. e.d(IIIII)V (gambar dialog jumlah produksi): panah atas hanya digambar bila bE[bp] < 50 -> 100.
 *  (Batas nyata tetap tabel rank di handler tombol: ah[ai[130]+C].) Pakai SEKALI di atas s6c. Gagal keras bila situs != 1. */
public class Tahap6dArrow {
  public static void main(String[] a) throws Exception {
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream(); int total = 0;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes();
        if (en.getName().equals("e.class")) {
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          for (MethodNode m : c.methods) {
            if (!m.name.equals("d") || !m.desc.equals("(IIIII)V")) continue;
            for (AbstractInsnNode i : m.instructions.toArray()) {
              if (i.getOpcode() != Opcodes.GETFIELD || !((FieldInsnNode) i).name.equals("bE")) continue;
              AbstractInsnNode p = i.getNext(); int k = 0;
              while (p != null && k < 4 && p.getOpcode() != Opcodes.BALOAD) { p = p.getNext(); k++; }
              if (p == null || p.getOpcode() != Opcodes.BALOAD) continue;
              AbstractInsnNode q = p.getNext(), r = q == null ? null : q.getNext();
              if (q != null && q.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) q).operand == 50 && r.getOpcode() == Opcodes.IF_ICMPGE) {
                m.instructions.set(q, new IntInsnNode(Opcodes.BIPUSH, 100)); total++;
              }
            }
          }
          if (total != 1) throw new IllegalStateException("situs=" + total);
          ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS); c.accept(w); b = w.toByteArray();
        }
        out.putNextEntry(new JarEntry(en.getName())); out.write(b); out.closeEntry();
      }
    }
    try (FileOutputStream f = new FileOutputStream(a[1])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + total);
  }
}

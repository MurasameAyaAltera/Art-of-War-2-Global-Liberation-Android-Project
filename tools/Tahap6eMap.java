import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Tahap 6e. e.X()V (Peta Besar): penanda kabut (fog) BIPUSH -101 -> SIPUSH -201 (2 situs).
 *  Alasan: id bangunan tim 1 kini -101..-200, jadi -101 bentrok dengan id bangunan nyata (tampil hitam).
 *  Pasangan: tabel ambang warna di resource `a` (Tahap6eData.py). Pakai SEKALI di atas s6d. Gagal keras bila situs != 2. */
public class Tahap6eMap {
  public static void main(String[] a) throws Exception {
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream(); int total = 0;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes();
        if (en.getName().equals("e.class")) {
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          for (MethodNode m : c.methods) {
            if (!m.name.equals("X") || !m.desc.equals("()V")) continue;
            for (AbstractInsnNode i : m.instructions.toArray()) {
              if (i.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) i).operand == -101
                  && i.getNext() != null && i.getNext().getOpcode() == Opcodes.ISTORE && ((VarInsnNode) i.getNext()).var == 11) {
                m.instructions.set(i, new IntInsnNode(Opcodes.SIPUSH, -201)); total++;
              }
            }
          }
          if (total != 2) throw new IllegalStateException("situs=" + total);
          ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS); c.accept(w); b = w.toByteArray();
        }
        out.putNextEntry(new JarEntry(en.getName())); out.write(b); out.closeEntry();
      }
    }
    try (FileOutputStream f = new FileOutputStream(a[1])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + total);
  }
}

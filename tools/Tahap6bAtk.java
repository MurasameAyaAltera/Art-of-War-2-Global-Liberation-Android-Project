import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Tahap 6b. h.a(IIIIII)V (fungsi serang): kepala metode `if (target > 100)` = "target bukan unit (tanah/misil)".
 *  Dengan id tim 1 = 101..200 semua serangan ke tim 1 salah masuk cabang tanah -> kebal. BIPUSH 100 -> SIPUSH 200.
 *  Pakai SEKALI di atas s6a: java <add-exports> Tahap6bAtk.java in.jar out.jar */
public class Tahap6bAtk {
  public static void main(String[] a) throws Exception {
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream(); int total = 0;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes();
        if (en.getName().equals("h.class")) {
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          for (MethodNode m : c.methods) {
            if (!m.name.equals("a") || !m.desc.equals("(IIIIII)V")) continue;
            AbstractInsnNode i = m.instructions.getFirst();
            while (i != null && i.getOpcode() < 0) i = i.getNext();
            AbstractInsnNode j = i.getNext(), k = j.getNext();
            if (i.getOpcode() == Opcodes.ILOAD && ((VarInsnNode) i).var == 1 && j.getOpcode() == Opcodes.BIPUSH
                && ((IntInsnNode) j).operand == 100 && k.getOpcode() == Opcodes.IF_ICMPLE) {
              m.instructions.set(j, new IntInsnNode(Opcodes.SIPUSH, 200)); total++;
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

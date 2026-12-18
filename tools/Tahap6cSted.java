import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Tahap 6c. Kelas sted: uji rentang id `1..100` / `-100..100` masih 100 (id tim 1 = 101..200 dianggap di luar rentang).
 *  sted.adj([[B[[B[S[BIII)I (id = var 4): `id<=100` -> 200, `id>=-100` -> -200; sted.sp(II)I (id = var 1) -> 200; sted.cn(I)I (id = var 0) -> 200.
 *  Pakai SEKALI di atas s6b: java <add-exports> Tahap6cSted.java in.jar out.jar. Gagal keras bila jumlah situs != 4. */
public class Tahap6cSted {
  public static void main(String[] a) throws Exception {
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream(); int total = 0;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes();
        if (en.getName().equals("sted.class")) {
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
          for (MethodNode m : c.methods) {
            int idv = m.name.equals("adj") ? 4 : m.name.equals("sp") ? 1 : m.name.equals("cn") ? 0 : -1;
            if (idv < 0) continue;
            for (AbstractInsnNode i : m.instructions.toArray()) {
              if (i.getOpcode() != Opcodes.ILOAD || ((VarInsnNode) i).var != idv) continue;
              AbstractInsnNode j = i.getNext();
              if (j == null || j.getOpcode() != Opcodes.BIPUSH || !(j.getNext().getOpcode() >= Opcodes.IF_ICMPEQ && j.getNext().getOpcode() <= Opcodes.IF_ICMPLE)) continue;
              int v = ((IntInsnNode) j).operand;
              if (v == 100) { m.instructions.set(j, new IntInsnNode(Opcodes.SIPUSH, 200)); total++; }
              else if (v == -100) { m.instructions.set(j, new IntInsnNode(Opcodes.SIPUSH, -200)); total++; }
            }
          }
          if (total != 4) throw new IllegalStateException("situs=" + total + " harusnya 4");
          ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS); c.accept(w); b = w.toByteArray();
        }
        out.putNextEntry(new JarEntry(en.getName())); out.write(b); out.closeEntry();
      }
    }
    try (FileOutputStream f = new FileOutputStream(a[1])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + total);
  }
}

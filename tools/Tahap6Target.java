import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Tahap 6. (B) batas AI di h.p 50 -> 100; (C) batas unit rank General of Army (data r[s[130]+2] = 50) -> 100.
 *  (A) Penanda target "tembak misil ke tanah" (kolom 19) 127 -> 255: 127 kini id unit tim 1 yang sah.
 *  Pakai SEKALI di atas s5a: java <add-exports> Tahap6Target.java in.jar out.jar */
public class Tahap6Target {
  public static void main(String[] a) throws Exception {
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream(); int total = 0;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes(); String n = en.getName();
        if (n.equals("e.class") || n.equals("h.class") || n.equals("zs.class")) {
          ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0); int k = 0;
          for (MethodNode m : c.methods) {
            boolean want = n.equals("e.class") && m.name.equals("P") && m.desc.equals("()V")
              || n.equals("h.class") && m.name.equals("k") && m.desc.equals("(I)Z")
              || n.equals("zs.class") && m.name.equals("order");
            if (!want) continue;
            for (AbstractInsnNode i : m.instructions.toArray())
              if (i.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) i).operand == 127) { m.instructions.set(i, new IntInsnNode(Opcodes.SIPUSH, 255)); k++; }
          }
          int exp = n.equals("e.class") ? 2 : 1;
          if (k != exp) throw new IllegalStateException(n + " situs=" + k + " harusnya " + exp);
          if (n.equals("h.class")) {
            int cap = 0, init = 0;
            for (MethodNode m : c.methods) {
              for (AbstractInsnNode i : m.instructions.toArray()) {
                if (m.name.equals("p") && m.desc.equals("()V") && i.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) i).operand == 50) { ((IntInsnNode) i).operand = 100; cap++; }
                if (m.name.equals("<init>") && i.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) i).owner.equals("h") && ((FieldInsnNode) i).name.equals("s")) {
                  InsnList l = new InsnList();
                  l.add(new VarInsnNode(Opcodes.ALOAD, 0)); l.add(new FieldInsnNode(Opcodes.GETFIELD, "h", "r", "[B"));
                  l.add(new VarInsnNode(Opcodes.ALOAD, 0)); l.add(new FieldInsnNode(Opcodes.GETFIELD, "h", "s", "[S"));
                  l.add(new IntInsnNode(Opcodes.SIPUSH, 130)); l.add(new InsnNode(Opcodes.SALOAD)); l.add(new InsnNode(Opcodes.ICONST_2)); l.add(new InsnNode(Opcodes.IADD));
                  l.add(new IntInsnNode(Opcodes.BIPUSH, 100)); l.add(new InsnNode(Opcodes.BASTORE));
                  m.instructions.insert(i, l); init++;
                }
              }
            }
            if (cap != 1 || init != 1) throw new IllegalStateException("h cap=" + cap + " init=" + init);
          }
          total += k; ClassWriter w = new ClassWriter(n.equals("h.class") ? ClassWriter.COMPUTE_MAXS : 0); c.accept(w); b = w.toByteArray();
        }
        out.putNextEntry(new JarEntry(n)); out.write(b); out.closeEntry();
      }
    }
    try (FileOutputStream f = new FileOutputStream(a[1])) { f.write(bos.toByteArray()); }
    System.out.println("OK situs=" + total);
  }
}

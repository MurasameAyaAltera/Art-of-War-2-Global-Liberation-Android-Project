// Tahap 3 menu: layar RECORD (rmn.recBox) digeser mengikuti bingkai game: translate(0, midY-160) di awal, translate balik sebelum RETURN.
// Pakai SEKALI: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED RmnRecPatch.java in.jar out.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*; import java.util.zip.*;
public class RmnRecPatch {
  static int ins1 = 0, ins2 = 0;
  static void shift(MethodVisitor mv, boolean back) {
    mv.visitVarInsn(Opcodes.ALOAD, 1);
    mv.visitInsn(Opcodes.ICONST_0);
    mv.visitFieldInsn(Opcodes.GETSTATIC, "javax/microedition/lcdui/Bridge", "midY", "I");
    mv.visitIntInsn(Opcodes.SIPUSH, 160);
    mv.visitInsn(Opcodes.ISUB);
    if (back) mv.visitInsn(Opcodes.INEG);
    mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "javax/microedition/lcdui/Graphics", "translate", "(II)V", false);
  }
  public static void main(String[] a) throws Exception {
    ZipFile zf = new ZipFile(a[0]);
    ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(a[1]));
    for (var en = zf.entries(); en.hasMoreElements();) {
      ZipEntry e = en.nextElement();
      byte[] b = zf.getInputStream(e).readAllBytes();
      if (e.getName().equals("rmn.class")) b = patch(b);
      zo.putNextEntry(new ZipEntry(e.getName())); zo.write(b); zo.closeEntry();
    }
    zo.close();
    if (ins1 != 1 || ins2 != 1) throw new RuntimeException("pola tidak cocok: " + ins1 + "," + ins2);
    System.out.println("OK mulai=" + ins1 + " return=" + ins2);
  }
  static byte[] patch(byte[] b) {
    ClassReader cr = new ClassReader(b);
    ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
      public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
        MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
        if (!name.equals("recBox") || !desc.equals("(La;Ljavax/microedition/lcdui/Graphics;)V")) return mv;
        return new MethodVisitor(Opcodes.ASM9, mv) {
          public void visitCode() { super.visitCode(); shift(mv, false); ins1++; }
          public void visitFieldInsn(int op, String o, String n, String d) {
            if (n.equals("midY")) throw new RuntimeException("recBox sudah dipatch");
            super.visitFieldInsn(op, o, n, d);
          }
          public void visitInsn(int op) {
            if (op == Opcodes.RETURN) { shift(mv, true); ins2++; }
            super.visitInsn(op);
          }
        };
      }
    }, 0);
    return cw.toByteArray();
  }
}

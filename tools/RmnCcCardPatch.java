// Tahap 2b menu: kartu CUSTOM CAMPAIGN selain daftar (CONTINUE/NEW CAMPAIGN, intro, MISSION, dst) = sisa rmn.ccBox(a,Graphics,int) sesudah cabang LIST.
// Dijalankan SETELAH RmnCcPatch (cabang LIST sudah punya translate balik sebelum RETURN-nya). Sisip translate(0, midY-160) pada instruksi pertama sesudah RETURN itu,
// dan translate balik sebelum setiap RETURN sesudahnya. Pakai SEKALI: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED RmnCcCardPatch.java in.jar out.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*; import java.util.zip.*;
public class RmnCcCardPatch {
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
    if (ins1 != 1 || ins2 < 1) throw new RuntimeException("pola tidak cocok: " + ins1 + "," + ins2);
    System.out.println("OK mulai=" + ins1 + " return=" + ins2);
  }
  static byte[] patch(byte[] b) {
    ClassReader cr = new ClassReader(b);
    ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
      public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
        MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
        if (!name.equals("ccBox") || !desc.equals("(La;Ljavax/microedition/lcdui/Graphics;I)V")) return mv;
        return new MethodVisitor(Opcodes.ASM9, mv) {
          int st = 0;            // 0 cari translate-balik LIST, 1 translate-balik terlihat, 2 RETURN LIST terlihat, 3 sedang di cabang kartu
          boolean negSeen = false;
          void start() { if (st == 2) { shift(mv, false); ins1++; st = 3; } }
          public void visitInsn(int op) {
            if (st == 0 && op == Opcodes.INEG) negSeen = true;
            if (st == 3 && op == Opcodes.RETURN) { shift(mv, true); ins2++; }
            else start();
            super.visitInsn(op);
            if (st == 1 && false) {}
            if (st == 0 && op == Opcodes.RETURN && lastWasBack) st = 2;
            lastWasBack = false;
          }
          boolean lastWasBack = false;
          public void visitMethodInsn(int op, String o, String n, String d, boolean i) {
            start();
            super.visitMethodInsn(op, o, n, d, i);
            if (st == 0 && negSeen && n.equals("translate")) { lastWasBack = true; negSeen = false; }
          }
          public void visitVarInsn(int op, int v) { start(); super.visitVarInsn(op, v); }
          public void visitIntInsn(int op, int v) { start(); super.visitIntInsn(op, v); }
          public void visitFieldInsn(int op, String o, String n, String d) { start(); super.visitFieldInsn(op, o, n, d); }
          public void visitLdcInsn(Object c) { start(); super.visitLdcInsn(c); }
          public void visitJumpInsn(int op, Label l) { start(); super.visitJumpInsn(op, l); }
          public void visitTypeInsn(int op, String t) { start(); super.visitTypeInsn(op, t); }
          public void visitIincInsn(int v, int i) { start(); super.visitIincInsn(v, i); }
        };
      }
    }, 0);
    return cw.toByteArray();
  }
}

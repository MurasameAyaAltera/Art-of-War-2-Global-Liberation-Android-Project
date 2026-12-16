// Tahap 1 menu: tampilan RANDOM MAP (rmn.pt, cabang mode != SETTINGS) digeser ke bingkai game yang sudah di tengah layar tinggi.
// Sisip translate(0, Bridge.midY-160) sebelum panel() dan translate balik sebelum RETURN cabang itu. Gagal keras bila pola tidak ditemukan tepat sekali.
// Pakai: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED RmnRandomPatch.java in.jar out.jar  (jalankan SEKALI)
import jdk.internal.org.objectweb.asm.*;
import java.io.*; import java.util.zip.*;
public class RmnRandomPatch {
  static int ins1 = 0, ins2 = 0;
  static void shift(MethodVisitor mv, boolean back) {
    mv.visitVarInsn(Opcodes.ALOAD, 0);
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
      ZipEntry n = new ZipEntry(e.getName()); zo.putNextEntry(n); zo.write(b); zo.closeEntry();
    }
    zo.close();
    if (ins1 != 1 || ins2 != 1) throw new RuntimeException("pola tidak tepat sekali: " + ins1 + "," + ins2);
    System.out.println("OK 2 situs");
  }
  static byte[] patch(byte[] b) {
    ClassReader cr = new ClassReader(b);
    ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
      public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
        MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
        if (!name.equals("pt")) return mv;
        return new MethodVisitor(Opcodes.ASM9, mv) {
          int st = 0; // 0 cari anim, 1 anim terlihat, 2 sisip selesai, 3 LDC SETTINGS terlihat
          boolean pendingAload = false;
          public void visitMethodInsn(int op, String o, String n, String d, boolean i) {
            if (st == 0 && o.equals("rmn") && n.equals("anim")) { super.visitMethodInsn(op, o, n, d, i); st = 1; return; }
            super.visitMethodInsn(op, o, n, d, i);
          }
          public void visitVarInsn(int op, int v) {
            if (st == 1 && op == Opcodes.ALOAD && v == 0) { shift(mv, false); ins1++; st = 2; }
            super.visitVarInsn(op, v);
          }
          public void visitLdcInsn(Object c) { if (st == 2 && "SETTINGS".equals(c)) st = 3; super.visitLdcInsn(c); }
          public void visitInsn(int op) {
            if (st == 3 && op == Opcodes.RETURN) { shift(mv, true); ins2++; st = 4; }
            super.visitInsn(op);
          }
        };
      }
    }, 0);
    return cw.toByteArray();
  }
}

// Latar komposit setinggi 320 digambar dua kali agar menutup viewport tinggi: 2103 (gelap transparan) di y=0 dan 320;
// 2104 (latar penuh) di viewH-320 lalu di 0. Jalankan SESUDAH RowsPatch (penyisipan menggeser indeks). Pakai SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/DimPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class DimPatch {
    public static void main(String[] args) throws Exception {
        int[] n = { 0 };
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                if (e.getName().equals("e.class")) {
                    ClassReader cr = new ClassReader(d);
                    ClassWriter cw = new ClassWriter(cr, 0);
                    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                        public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                            MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                            if (!(name + desc).equals("a(Z)V") && !(name + desc).equals("f()V")) return mv;
                            boolean bg = name.equals("f");   // f(): latar penuh (bola dunia menu / Info); a(Z): lapisan gelap transparan
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                int id;
                                public void visitIntInsn(int op, int v) {
                                    if (bg && v == 2104) {   // [this] sudah di stack: gambar salinan bawah DULU, lalu yang asli menimpanya
                                        super.visitIntInsn(Opcodes.SIPUSH, v);
                                        super.visitInsn(Opcodes.ICONST_0);
                                        super.visitFieldInsn(Opcodes.GETSTATIC, "javax/microedition/lcdui/Bridge", "viewH", "I");
                                        super.visitIntInsn(Opcodes.SIPUSH, 320);
                                        super.visitInsn(Opcodes.ISUB);
                                        super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "e", "a", "(III)V", false);
                                        super.visitVarInsn(Opcodes.ALOAD, 0);
                                        n[0]++;
                                    }
                                    if (!bg && v == 2103) id = v;
                                    super.visitIntInsn(op, v);
                                }
                                public void visitMethodInsn(int op, String o, String m, String md, boolean itf) {
                                    super.visitMethodInsn(op, o, m, md, itf);
                                    if (id != 0 && o.equals("e") && m.equals("a") && md.equals("(III)V")) {
                                        super.visitVarInsn(Opcodes.ALOAD, 0);
                                        super.visitIntInsn(Opcodes.SIPUSH, id);
                                        super.visitInsn(Opcodes.ICONST_0);
                                        super.visitIntInsn(Opcodes.SIPUSH, 320);
                                        super.visitMethodInsn(op, o, m, md, itf);
                                        id = 0; n[0]++;
                                    }
                                }
                                public void visitMaxs(int s, int l) { super.visitMaxs(Math.max(s, 6), l); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 2) throw new IllegalStateException("situs dim: " + n[0] + " (harapan 2)");
        System.out.println("ok: 2 situs dim");
    }
}

// Menyembunyikan kursor panah kuning dan angka kuning jumlah unit terseleksi yang digambar game di peta (e.W()V),
// karena angkanya kini tampil di kotak "unit box" HUD baru (HudOverlay.unitBox). Hanya saat mode peta (a.eQ == 1) dan Bridge.hudNew.
//  - 2 situs kursor: GETFIELD a.fi, ICONST_M1, INVOKESPECIAL e.o(IIIII)V  ->  INVOKESTATIC Bridge.cursorDraw(Object,IIIII)V
//    (meneruskan ke e.o lewat refleksi bila tidak disembunyikan)
//  - 4 situs e.ev[0][50] (BALOAD di W()V): sisip INVOKESTATIC Bridge.hideCount(I)I -> 0 saat disembunyikan, sehingga cabang "if (ev[0][50] > 0) gambar angka" lewat
// Pakai SEKALI atas jar repo (gagal keras bila jumlah situs tidak 2 dan 4):
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/CursorHidePatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class CursorHidePatch {
    static final String BR = "javax/microedition/lcdui/Bridge";
    public static void main(String[] args) throws Exception {
        int[] n = { 0, 0 };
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
                            if (!(name + desc).equals("W()V")) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                boolean fi, fiM1;                 // GETFIELD a.fi lalu ICONST_M1 berurutan
                                int ev;                           // 1: GETFIELD e.ev, 2: ICONST_0, 3: AALOAD, 4: BIPUSH 50
                                void rst() { fi = false; fiM1 = false; ev = 0; }
                                public void visitFieldInsn(int op, String o, String f, String d) {
                                    boolean isFi = op == Opcodes.GETFIELD && o.equals("a") && f.equals("fi");
                                    boolean isEv = op == Opcodes.GETFIELD && o.equals("e") && f.equals("ev");
                                    rst(); fi = isFi; if (isEv) ev = 1;
                                    super.visitFieldInsn(op, o, f, d);
                                }
                                public void visitInsn(int op) {
                                    boolean m1 = op == Opcodes.ICONST_M1 && fi;
                                    int nev = (op == Opcodes.ICONST_0 && ev == 1) ? 2 : (op == Opcodes.AALOAD && ev == 2) ? 3 : 0;
                                    boolean gate = op == Opcodes.BALOAD && ev == 4;
                                    rst(); fiM1 = m1; ev = nev;
                                    super.visitInsn(op);
                                    if (gate) { super.visitMethodInsn(Opcodes.INVOKESTATIC, BR, "hideCount", "(I)I", false); n[1]++; }
                                }
                                public void visitIntInsn(int op, int v) {
                                    boolean b50 = op == Opcodes.BIPUSH && v == 50 && ev == 3;
                                    rst(); if (b50) ev = 4;
                                    super.visitIntInsn(op, v);
                                }
                                public void visitMethodInsn(int op, String o, String nm, String ds, boolean itf) {
                                    boolean site = fiM1 && op == Opcodes.INVOKESPECIAL && o.equals("e") && nm.equals("o") && ds.equals("(IIIII)V");
                                    rst();
                                    if (site) { super.visitMethodInsn(Opcodes.INVOKESTATIC, BR, "cursorDraw", "(Ljava/lang/Object;IIIII)V", false); n[0]++; }
                                    else super.visitMethodInsn(op, o, nm, ds, itf);
                                }
                                public void visitVarInsn(int op, int v) { rst(); super.visitVarInsn(op, v); }
                                public void visitJumpInsn(int op, Label l) { rst(); super.visitJumpInsn(op, l); }
                                public void visitLdcInsn(Object o) { rst(); super.visitLdcInsn(o); }
                                public void visitTypeInsn(int op, String t) { rst(); super.visitTypeInsn(op, t); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 2 || n[1] != 4) throw new IllegalStateException("situs kursor=" + n[0] + " (harapan 2), situs hitungan=" + n[1] + " (harapan 4)");
        System.out.println("ok: 2 situs kursor, 4 situs hitungan");
    }
}

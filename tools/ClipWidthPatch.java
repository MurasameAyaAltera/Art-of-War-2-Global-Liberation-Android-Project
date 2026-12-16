// Klip penuh buffer dunia: e.b(IIIII)V, e.e()V dan e.X()V (2x) mereset klip dengan Graphics.setClip(0,0,500,bufH) lewat e.c(Graphics,IIII)V.
// 500 > lebar buffer lama (270), jadi dulu berarti "seluruh buffer". Pada peta lebar (bufW > 500, mis. 22 kolom = 690) klip terpotong di x=500:
// salinan geser ground S[0]->S[1] (e.T) berhenti di kolom ~16 dan sisanya tampil "hasil copyan" (tidak ikut bergeser).
// Ganti 500 -> Bridge.bufW hanya pada pola  SIPUSH 500 ; GETSTATIC Bridge.bufH  (tileClipV Peta Besar memakai 500 diikuti ALOAD: tidak disentuh).
// Pada 8 kolom bufW = 270 -> klip 270 (dulu 500, sama-sama menutup seluruh buffer). Pakai SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/ClipWidthPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class ClipWidthPatch {
    static final String BR = "javax/microedition/lcdui/Bridge";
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
                            return new MethodVisitor(Opcodes.ASM9, super.visitMethod(acc, name, desc, sig, ex)) {
                                boolean pend;
                                void flush() { if (pend) { pend = false; super.visitIntInsn(Opcodes.SIPUSH, 500); } }
                                public void visitIntInsn(int op, int v) { flush(); if (op == Opcodes.SIPUSH && v == 500) pend = true; else super.visitIntInsn(op, v); }
                                public void visitFieldInsn(int op, String o, String nm, String ds) {
                                    if (pend && op == Opcodes.GETSTATIC && o.equals(BR) && nm.equals("bufH")) {
                                        pend = false; n[0]++;
                                        super.visitFieldInsn(Opcodes.GETSTATIC, BR, "bufW", "I");
                                    } else flush();
                                    super.visitFieldInsn(op, o, nm, ds);
                                }
                                public void visitInsn(int op) { flush(); super.visitInsn(op); }
                                public void visitVarInsn(int op, int v) { flush(); super.visitVarInsn(op, v); }
                                public void visitTypeInsn(int op, String t) { flush(); super.visitTypeInsn(op, t); }
                                public void visitMethodInsn(int op, String o, String nm, String ds, boolean itf) { flush(); super.visitMethodInsn(op, o, nm, ds, itf); }
                                public void visitJumpInsn(int op, Label l) { flush(); super.visitJumpInsn(op, l); }
                                public void visitLabel(Label l) { flush(); super.visitLabel(l); }
                                public void visitLdcInsn(Object v) { flush(); super.visitLdcInsn(v); }
                                public void visitIincInsn(int v, int i) { flush(); super.visitIincInsn(v, i); }
                                public void visitTableSwitchInsn(int a, int b, Label d, Label... l) { flush(); super.visitTableSwitchInsn(a, b, d, l); }
                                public void visitLookupSwitchInsn(Label d, int[] k, Label[] l) { flush(); super.visitLookupSwitchInsn(d, k, l); }
                                public void visitMaxs(int a, int b) { flush(); super.visitMaxs(a, b); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 4) throw new IllegalStateException("situs klip 500: " + n[0] + " (harapan 4)");
        System.out.println("ok: 4 situs klip 500 -> bufW");
    }
}

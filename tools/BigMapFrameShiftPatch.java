// Bingkai Peta Besar terpotong saat kamera tidak di tepi petak (Q/R != 0): sprite ubin bingkai digambar e.f(III)V dengan x -= a.Q, y -= a.R
// (bila a.bi && !e.eN), sedangkan klip dari BigMapFramePatch (15+eP+eT / 10+eQ+eU) tetap nominal. Klip jadi tidak sejajar dengan ubin dan
// memotong ujung tepi atas/bawah (kanan) atau kiri/kanan (bawah).
// Perbaikan: 4 pemanggilan e.c(Graphics,IIII)V sisipan BigMapFramePatch di e.X()V dialihkan ke Bridge.tileClipH / Bridge.tileClipV, yang
// menggeser klip sebesar -Q / -R yang sama dengan sprite. Klip penuh (reset sebelum isi panel) tidak diubah.
// Pakai SEKALI sesudah BigMapFramePatch: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/BigMapFrameShiftPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class BigMapFrameShiftPatch {
    static final String G = "javax/microedition/lcdui/Graphics", BR = "javax/microedition/lcdui/Bridge";
    static int h, v, already;

    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipFile in = new ZipFile(args[0]); ZipOutputStream out = new ZipOutputStream(bos)) {
            for (ZipEntry en : java.util.Collections.list(in.entries())) {
                byte[] b = in.getInputStream(en).readAllBytes();
                if (en.getName().equals("e.class")) b = patch(b);
                out.putNextEntry(new ZipEntry(en.getName()));
                out.write(b);
                out.closeEntry();
            }
        }
        if (already != 0) throw new IllegalStateException("sudah dipatch (tileClip ditemukan " + already + "x); tidak ditulis");
        if (h != 2 || v != 2) throw new IllegalStateException("situs cocok H=" + h + " V=" + v + " (harus 2 dan 2); tidak ditulis");
        java.nio.file.Files.write(java.nio.file.Paths.get(args[1]), bos.toByteArray());
        System.out.println("BigMapFrameShiftPatch: 2 klip H + 2 klip V dialihkan");
    }

    static byte[] patch(byte[] b) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                if (!name.equals("X") || !desc.equals("()V")) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    String l1 = "", l2 = "", l3 = "";
                    void rec(String t) { l3 = l2; l2 = l1; l1 = t; }
                    @Override public void visitInsn(int op) { rec("I" + op); super.visitInsn(op); }
                    @Override public void visitIntInsn(int op, int a) { rec("N" + op + ":" + a); super.visitIntInsn(op, a); }
                    @Override public void visitVarInsn(int op, int v_) { rec("V" + op + ":" + v_); super.visitVarInsn(op, v_); }
                    @Override public void visitTypeInsn(int op, String t) { rec("T" + t); super.visitTypeInsn(op, t); }
                    @Override public void visitFieldInsn(int op, String o, String n, String d) { rec("F" + op + ":" + o + "." + n); super.visitFieldInsn(op, o, n, d); }
                    @Override public void visitJumpInsn(int op, Label l) { rec("J"); super.visitJumpInsn(op, l); }
                    @Override public void visitLdcInsn(Object c) { rec("L"); super.visitLdcInsn(c); }
                    @Override public void visitIincInsn(int v_, int i) { rec("X"); super.visitIincInsn(v_, i); }
                    @Override public void visitMethodInsn(int op, String o, String n, String d, boolean itf) {
                        boolean isClip = op == Opcodes.INVOKESTATIC && o.equals("e") && n.equals("c") && d.equals("(L" + G + ";IIII)V");
                        if (op == Opcodes.INVOKESTATIC && o.equals(BR) && (n.equals("tileClipH") || n.equals("tileClipV"))) already++;
                        String bufH = "F" + Opcodes.GETSTATIC + ":" + BR + ".bufH";
                        if (isClip && l2.equals("F" + Opcodes.GETFIELD + ":e.eR") && l1.equals(bufH)) {           // klipH: ..., eR, bufH
                            h++; rec("M"); super.visitMethodInsn(op, BR, "tileClipH", d, false); return;
                        }
                        if (isClip && l3.equals("N" + Opcodes.SIPUSH + ":500") && l2.equals("V" + Opcodes.ALOAD + ":0") && l1.equals("F" + Opcodes.GETFIELD + ":e.eS")) {   // klipV: 500, this.eS
                            v++; rec("M"); super.visitMethodInsn(op, BR, "tileClipV", d, false); return;
                        }
                        rec("M"); super.visitMethodInsn(op, o, n, d, itf);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}

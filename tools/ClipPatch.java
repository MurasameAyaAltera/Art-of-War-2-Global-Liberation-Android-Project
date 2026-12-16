// Klip Peta Besar: e.e()V #87 dan e.X()V #1000 = tinggi setClip(0,0,500,500) -> Bridge.bufH.
// Klip itu tertinggal di Graphics buffer (S[0]); pada viewport > 500 px (mis. 25 baris, bufH=520) frame peta pertama
// setelah Peta Besar ditutup hanya digambar sampai y=500, sehingga sisa Peta Besar tertinggal di balik HUD bawah.
// Pemakaian: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/ClipPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class ClipPatch {
    static int hits;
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
        if (hits != 2) throw new IllegalStateException("situs cocok " + hits + " (harus 2); tidak ditulis");
        java.nio.file.Files.write(java.nio.file.Paths.get(args[1]), bos.toByteArray());
        System.out.println("ClipPatch: 2 situs");
    }
    static byte[] patch(byte[] b) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(cr, 0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                final int target = desc.equals("()V") && name.equals("e") ? 87 : desc.equals("()V") && name.equals("X") ? 1000 : -1;
                if (target < 0) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    int i = 0;   // penomoran sama dengan tools/Dump.java (label/frame tidak dihitung)
                    public void visitIntInsn(int op, int v) {
                        if (i++ == target && v == 500) { hits++; super.visitFieldInsn(Opcodes.GETSTATIC, "javax/microedition/lcdui/Bridge", "bufH", "I"); }
                        else super.visitIntInsn(op, v);
                    }
                    public void visitInsn(int op) { i++; super.visitInsn(op); }
                    public void visitVarInsn(int op, int v) { i++; super.visitVarInsn(op, v); }
                    public void visitTypeInsn(int op, String t) { i++; super.visitTypeInsn(op, t); }
                    public void visitFieldInsn(int op, String o, String n, String d) { i++; super.visitFieldInsn(op, o, n, d); }
                    public void visitMethodInsn(int op, String o, String n, String d, boolean itf) { i++; super.visitMethodInsn(op, o, n, d, itf); }
                    public void visitLdcInsn(Object v) { i++; super.visitLdcInsn(v); }
                    public void visitJumpInsn(int op, Label l) { i++; super.visitJumpInsn(op, l); }
                    public void visitIincInsn(int v, int n) { i++; super.visitIincInsn(v, n); }
                    public void visitTableSwitchInsn(int a, int z, Label d, Label... l) { i++; super.visitTableSwitchInsn(a, z, d, l); }
                    public void visitLookupSwitchInsn(Label d, int[] k, Label[] l) { i++; super.visitLookupSwitchInsn(d, k, l); }
                    public void visitMultiANewArrayInsn(String d, int n) { i++; super.visitMultiANewArrayInsn(d, n); }
                    public void visitInvokeDynamicInsn(String n, String d, Handle h, Object... a) { i++; super.visitInvokeDynamicInsn(n, d, h, a); }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}

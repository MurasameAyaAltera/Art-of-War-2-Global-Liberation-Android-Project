// Macet keempat (2026-12-14, screenshot 324132.png, landscape): e.U menelusuri daftar efek e.eC[6] (kepala di cache e.eD) tanpa akhir.
// Akar: e.u()V (scroll KIRI) menggeser kolom cache e.eD ke kanan dan menaikkan indeks kolom efek eC[2][i]++. Efek yang keluar dari cache
// (indeks kolom == lebar cache) dibebaskan (eC[1]=-1, eC[6]=-1). Batas itu masih literal BIPUSH 11 (= 8 kolom + 3).
// Pada N kolom lebar cache = colsPlus3 (N+3), jadi efek di kolom 10..N+1 ikut "dibebaskan" padahal masih tertaut di e.eD;
// slot dipakai ulang efek baru -> daftar saling silang / melingkar -> e.U berputar selamanya (sama jenis dengan bagian 9 dan 12).
// Patch: di e.u()V ganti  ... BALOAD ; BIPUSH 11 ; IF_ICMPLT  ->  ... BALOAD ; GETSTATIC Bridge.colsPlus3 ; IF_ICMPLT  (tepat 1 situs, gagal keras bila tidak).
// Pada 8 kolom colsPlus3 = 11: perilaku identik. Pakai SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/EffectColPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class EffectColPatch {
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
                            final boolean target = name.equals("u") && desc.equals("()V");
                            return new MethodVisitor(Opcodes.ASM9, super.visitMethod(acc, name, desc, sig, ex)) {
                                int last = -1;          // opcode instruksi sebelumnya
                                boolean pend;           // BIPUSH 11 sesudah BALOAD, ditahan sampai tahu instruksi berikutnya
                                void flush() { if (pend) { pend = false; super.visitIntInsn(Opcodes.BIPUSH, 11); } }
                                public void visitIntInsn(int op, int v) {
                                    flush();
                                    if (target && op == Opcodes.BIPUSH && v == 11 && last == Opcodes.BALOAD) { pend = true; last = op; return; }
                                    last = op; super.visitIntInsn(op, v);
                                }
                                public void visitJumpInsn(int op, Label l) {
                                    if (pend && op == Opcodes.IF_ICMPLT) {
                                        pend = false; n[0]++;
                                        super.visitFieldInsn(Opcodes.GETSTATIC, BR, "colsPlus3", "I");
                                    } else flush();
                                    last = op; super.visitJumpInsn(op, l);
                                }
                                public void visitInsn(int op) { flush(); last = op; super.visitInsn(op); }
                                public void visitVarInsn(int op, int v) { flush(); last = op; super.visitVarInsn(op, v); }
                                public void visitTypeInsn(int op, String t) { flush(); last = op; super.visitTypeInsn(op, t); }
                                public void visitFieldInsn(int op, String o, String nm, String ds) { flush(); last = op; super.visitFieldInsn(op, o, nm, ds); }
                                public void visitMethodInsn(int op, String o, String nm, String ds, boolean itf) { flush(); last = op; super.visitMethodInsn(op, o, nm, ds, itf); }
                                public void visitLabel(Label l) { flush(); super.visitLabel(l); }
                                public void visitLdcInsn(Object v) { flush(); last = Opcodes.LDC; super.visitLdcInsn(v); }
                                public void visitIincInsn(int v, int i) { flush(); last = Opcodes.IINC; super.visitIincInsn(v, i); }
                                public void visitTableSwitchInsn(int a, int b, Label dd, Label... l) { flush(); super.visitTableSwitchInsn(a, b, dd, l); }
                                public void visitLookupSwitchInsn(Label dd, int[] k, Label[] l) { flush(); super.visitLookupSwitchInsn(dd, k, l); }
                                public void visitMaxs(int a, int b) { flush(); super.visitMaxs(a, b); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 1) throw new IllegalStateException("situs batas kolom efek e.u: " + n[0] + " (harapan 1)");
        System.out.println("ok: e.u()V BIPUSH 11 -> Bridge.colsPlus3 (1 situs)");
    }
}

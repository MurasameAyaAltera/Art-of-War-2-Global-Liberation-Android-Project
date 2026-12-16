// Peta Besar terpotong sebelah (2026-12-15, landscape 22 kolom, map Miguel Capture).
// Akar: rutin memusatkan kamera ke kursor masih memakai lebar viewport 8 kolom (literal) yang terlewat dari ColsPatch:
//     hi = clamp(kursor - 4, 0, lebarPeta - 8)        (e.c()V = pemusatan umum, e.D()V = Peta Besar dikonfirmasi/disentuh)
//     kursor = hi + 4                                  (e.X()V = Peta Besar dibuka)
// Pada N kolom, lebarPeta - 8 membiarkan hi melewati tepi kanan peta (22 kolom: hi sampai 47, padahal maks 38) -> separuh layar kosong/artefak.
// Patch (semua di class e; gagal keras bila jumlah situs tidak tepat):
//   e.c()V  : GETFIELD e.as ; ICONST_4 ; ISUB ...        -> ICONST_4 diganti  GETSTATIC Bridge.mapCols ; ICONST_2 ; IDIV
//             GETFIELD h.g  ; BIPUSH 8 ; ISUB ; h.a(III)I -> BIPUSH 8 diganti  GETSTATIC Bridge.mapCols
//   e.D()V  : sama dengan e.c()V (1 + 1 situs)
//   e.X()V  : GETFIELD h.i ; ICONST_4 ; IADD ; PUTFIELD e.eX -> ICONST_4 diganti  GETSTATIC Bridge.mapCols ; ICONST_2 ; IDIV (1 situs)
// Pada 8 kolom mapCols = 8 sehingga 8/2 = 4 dan 8 = 8: perilaku IDENTIK. SENGAJA tidak diubah: e.M()V (batas menu 240 px),
// e.b(IIIII)V dan e.d(I)V (hi + 4 - fR = jarak ke pusat untuk menggambar, bukan pemusatan kamera).
// Pakai SEKALI (gagal keras bila dijalankan lagi):
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/CenterColsPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class CenterColsPatch {
    static final String BR = "javax/microedition/lcdui/Bridge";
    public static void main(String[] args) throws Exception {
        Map<String, int[]> cnt = new TreeMap<>();   // metode -> {icont4, bipush8}
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                if (e.getName().equals("e.class")) {
                    ClassReader cr = new ClassReader(d);
                    ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
                    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                        public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                            final String key = name + desc;
                            final boolean clamp = key.equals("c()V") || key.equals("D()V");
                            final boolean open = key.equals("X()V");
                            final int[] c = cnt.computeIfAbsent(key, k -> new int[2]);
                            return new MethodVisitor(Opcodes.ASM9, super.visitMethod(acc, name, desc, sig, ex)) {
                                String last = "";   // instruksi field sebelumnya "Owner.nama" bila instruksi terakhir GETFIELD, selain itu ""
                                public void visitFieldInsn(int op, String o, String nm, String ds) {
                                    last = (op == Opcodes.GETFIELD) ? o + "." + nm : "";
                                    super.visitFieldInsn(op, o, nm, ds);
                                }
                                void half() {   // mapCols / 2
                                    super.visitFieldInsn(Opcodes.GETSTATIC, BR, "mapCols", "I");
                                    super.visitInsn(Opcodes.ICONST_2);
                                    super.visitInsn(Opcodes.IDIV);
                                }
                                public void visitInsn(int op) {
                                    if (op == Opcodes.ICONST_4 && ((clamp && last.equals("e.as")) || (open && last.equals("h.i")))) {
                                        c[0]++; last = ""; half(); return;
                                    }
                                    last = ""; super.visitInsn(op);
                                }
                                public void visitIntInsn(int op, int v) {
                                    if (clamp && op == Opcodes.BIPUSH && v == 8 && last.equals("h.g")) {
                                        c[1]++; last = ""; super.visitFieldInsn(Opcodes.GETSTATIC, BR, "mapCols", "I"); return;
                                    }
                                    last = ""; super.visitIntInsn(op, v);
                                }
                                public void visitVarInsn(int op, int v) { last = ""; super.visitVarInsn(op, v); }
                                public void visitTypeInsn(int op, String t) { last = ""; super.visitTypeInsn(op, t); }
                                public void visitMethodInsn(int op, String o, String nm, String ds, boolean itf) { last = ""; super.visitMethodInsn(op, o, nm, ds, itf); }
                                public void visitJumpInsn(int op, Label l) { last = ""; super.visitJumpInsn(op, l); }
                                public void visitLdcInsn(Object v) { last = ""; super.visitLdcInsn(v); }
                                public void visitIincInsn(int v, int i) { last = ""; super.visitIincInsn(v, i); }
                                public void visitLabel(Label l) { last = ""; super.visitLabel(l); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        int[] cc = cnt.getOrDefault("c()V", new int[2]), dd = cnt.getOrDefault("D()V", new int[2]), xx = cnt.getOrDefault("X()V", new int[2]);
        if (cc[0] != 1 || cc[1] != 1 || dd[0] != 1 || dd[1] != 1 || xx[0] != 1)
            throw new IllegalStateException("situs tidak cocok: c()V=" + Arrays.toString(cc) + " D()V=" + Arrays.toString(dd) + " X()V=" + Arrays.toString(xx) + " (harapan c:[1,1] D:[1,1] X:[1,0])");
        System.out.println("ok: e.c()V, e.D()V (kursor-4 & lebar-8 -> mapCols) dan e.X()V (hi+4 -> mapCols/2): 5 situs");
    }
}

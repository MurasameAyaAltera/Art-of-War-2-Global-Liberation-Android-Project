// Pilihan bahasa. Jalankan SEKALI (gagal keras bila situs tidak cocok):
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED LangPatch.java masuk.jar keluar.jar lg.class vw.class cht.class
//  - d.a(I)V: LDC "/0" -> lg.dir() (1 situs)
//  - sfx, sted, zs, rmn, crk/CCamp, cht(baru): tiap LDC String -> LDC + lg.t(String)
//  - vw.class dan cht.class diganti versi baru; lg.class ditambahkan (versi class diturunkan ke 51).
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class LangPatch {
    static int nDir, nWrap;
    static byte[] down(byte[] b) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public void visit(int v, int acc, String n, String s, String sup, String[] i) { super.visit(Opcodes.V1_7, acc, n, s, sup, i); }
        }, 0);
        return cw.toByteArray();
    }
    static byte[] wrap(byte[] d, boolean dir) {
        ClassReader cr = new ClassReader(d);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                final boolean target = dir && name.equals("a") && desc.equals("(I)V");
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    public void visitLdcInsn(Object v) {
                        if (dir) {
                            if (target && "/0".equals(v)) { super.visitMethodInsn(Opcodes.INVOKESTATIC, "lg", "dir", "()Ljava/lang/String;", false); nDir++; return; }
                            super.visitLdcInsn(v); return;
                        }
                        super.visitLdcInsn(v);
                        if (v instanceof String) { super.visitMethodInsn(Opcodes.INVOKESTATIC, "lg", "t", "(Ljava/lang/String;)Ljava/lang/String;", false); nWrap++; }
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
    public static void main(String[] a) throws Exception {
        byte[] lg = down(Files.readAllBytes(Paths.get(a[2])));
        byte[] vw = down(Files.readAllBytes(Paths.get(a[3])));
        byte[] cht = down(Files.readAllBytes(Paths.get(a[4])));
        Set<String> wrapSet = new HashSet<>(Arrays.asList("sfx.class", "sted.class", "zs.class", "rmn.class", "crk/CCamp.class"));
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]))) {
            ZipEntry en;
            while ((en = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                String n = en.getName();
                if (n.equals("lg.class")) throw new IllegalStateException("lg.class sudah ada: patch sudah dijalankan");
                if (n.equals("vw.class")) d = vw;
                else if (n.equals("cht.class")) d = wrap(cht, false);
                else if (n.equals("d.class")) d = wrap(d, true);
                else if (wrapSet.contains(n)) d = wrap(d, false);
                out.putNextEntry(new ZipEntry(n)); out.write(d); out.closeEntry();
            }
            out.putNextEntry(new ZipEntry("lg.class")); out.write(lg); out.closeEntry();
        }
        if (nDir != 1) throw new IllegalStateException("situs d.a(I)V != 1: " + nDir);
        System.out.println("ok: dir=" + nDir + " LDC dibungkus=" + nWrap);
    }
}

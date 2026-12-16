// Menu VIEW/BRIGHT di OPTIONS. Jalankan SEKALI SESUDAH OptViewRes.py (gagal keras bila jumlah situs tidak cocok):
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED OptViewPatch.java masuk.jar vw.class keluar.jar
//  - e.dm(d,I,I,I,I): INVOKEVIRTUAL d.a(IIII)V -> INVOKESTATIC vw.dmv(Ld;IIII)V (1 situs)
//  - e.zC(I)I: ICONST_3 -> vw.r(I)I + ICONST_3 (baris 4/5 = item baru bernilai 0; GRAPHICS pindah ke baris 6)
//  - e.a(B)V: BIPUSH 126 -> vw.m(I)I + BIPUSH 126 (id 100/101 dipetakan ke 126); INVOKESTATIC sfx.op()V -> ILOAD 1; vw.go(I)V
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

public class OptViewPatch {
    static int nDm, n126, nOp, nZc;
    public static void main(String[] args) throws Exception {
        ClassReader cr0 = new ClassReader(Files.readAllBytes(Paths.get(args[1])));
        ClassWriter cw0 = new ClassWriter(0);
        cr0.accept(new ClassVisitor(Opcodes.ASM9, cw0) {
            public void visit(int v, int acc, String n, String s, String sup, String[] i) { super.visit(Opcodes.V1_7, acc, n, s, sup, i); }
        }, 0);
        byte[] vw = cw0.toByteArray();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[2]))) {
            ZipEntry en;
            while ((en = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                if (en.getName().equals("vw.class")) throw new IllegalStateException("vw.class sudah ada: patch sudah dijalankan");
                if (en.getName().equals("e.class")) d = patchE(d);
                out.putNextEntry(new ZipEntry(en.getName())); out.write(d); out.closeEntry();
            }
            out.putNextEntry(new ZipEntry("vw.class")); out.write(vw); out.closeEntry();
        }
        if (nDm != 1 || n126 != 1 || nOp != 1 || nZc != 1) throw new IllegalStateException("situs tidak cocok: dm=" + nDm + " 126=" + n126 + " op=" + nOp + " zC=" + nZc);
        System.out.println("ok: menu VIEW/BRIGHT terpasang (dm 1, a(B)V 1+1, zC 1)");
    }

    static byte[] patchE(byte[] d) {
        ClassReader cr = new ClassReader(d);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, final String name, final String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                final boolean dm = name.equals("dm") && desc.equals("(Ld;IIII)V");
                final boolean ab = name.equals("a") && desc.equals("(B)V");
                final boolean zc = name.equals("zC") && desc.equals("(I)I");
                if (!dm && !ab && !zc) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    public void visitInsn(int op) {
                        if (zc && op == Opcodes.ICONST_3) { super.visitMethodInsn(Opcodes.INVOKESTATIC, "vw", "r", "(I)I", false); nZc++; }
                        super.visitInsn(op);
                    }
                    public void visitIntInsn(int op, int v) {
                        if (ab && op == Opcodes.BIPUSH && v == 126) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "vw", "m", "(I)I", false);
                            n126++;
                        }
                        super.visitIntInsn(op, v);
                    }
                    public void visitMethodInsn(int op, String o, String n, String ds, boolean itf) {
                        if (dm && op == Opcodes.INVOKEVIRTUAL && o.equals("d") && n.equals("a") && ds.equals("(IIII)V")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "vw", "dmv", "(Ld;IIII)V", false); nDm++; return;
                        }
                        if (ab && op == Opcodes.INVOKESTATIC && o.equals("sfx") && n.equals("op") && ds.equals("()V")) {
                            super.visitVarInsn(Opcodes.ILOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "vw", "go", "(I)V", false); nOp++; return;
                        }
                        super.visitMethodInsn(op, o, n, ds, itf);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}

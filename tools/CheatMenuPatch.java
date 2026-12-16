// Menu CHEAT di bawah STATUS MODIFIER (menu Pause). Jalankan SEKALI (gagal keras bila jumlah situs tidak cocok).
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED CheatMenuPatch.java masuk.jar cht.class keluar.jar
// Item menu baru = id 81 (resource /a: lihat tools/CheatMenuRes.py). Semua sisipan netral stack/lokal (StackMapTable tetap valid).
//  - e.dm(d,I,I,I,I): cabang id 80 juga menerima 81 (id>>1 == 40) dan nama dibaca dari cht.nm(id).
//  - e.a(B)V: cabang id 80 juga menerima 81; sted.op() diganti cht.go(id) (81 = buka layar CHEAT, selain itu sted.op()).
//  - e.a(Z)V dan e.f()V: GETSTATIC sted.open -> cht.so() (sted.open || cht.open), layar CHEAT ikut membekukan/menggantikan layar Pause.
//  - rmn.ky: sted.ky -> cht.ky2 (cht.ky || sted.ky); rmn.pt: sted.pt -> cht.pt2 (cht.pt lalu sted.pt).
//  - cht.class ditambahkan (versi class diturunkan ke 51 seperti class game lain).
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

public class CheatMenuPatch {
    static int nDm, nDmName, nAb, nAbOp, nSo, nKy, nPt;

    public static void main(String[] args) throws Exception {
        byte[] cht = Files.readAllBytes(Paths.get(args[1]));
        ClassReader cr0 = new ClassReader(cht);
        ClassWriter cw0 = new ClassWriter(0);
        cr0.accept(new ClassVisitor(Opcodes.ASM9, cw0) {
            public void visit(int v, int acc, String n, String s, String sup, String[] i) { super.visit(Opcodes.V1_7, acc, n, s, sup, i); }
        }, 0);
        cht = cw0.toByteArray();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[2]))) {
            ZipEntry en;
            while ((en = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                if (en.getName().equals("cht.class")) throw new IllegalStateException("cht.class sudah ada: patch sudah dijalankan");
                if (en.getName().equals("e.class")) d = patchE(d);
                else if (en.getName().equals("rmn.class")) d = patchRmn(d);
                out.putNextEntry(new ZipEntry(en.getName())); out.write(d); out.closeEntry();
            }
            out.putNextEntry(new ZipEntry("cht.class")); out.write(cht); out.closeEntry();
        }
        if (nDm != 1 || nDmName != 1 || nAb != 1 || nAbOp != 1 || nSo != 2 || nKy != 1 || nPt != 1)
            throw new IllegalStateException("situs tidak cocok: dm=" + nDm + " dmName=" + nDmName + " a(B)=" + nAb + " a(B)op=" + nAbOp + " so=" + nSo + " ky=" + nKy + " pt=" + nPt);
        System.out.println("ok: menu CHEAT terpasang (dm 1+1, a(B)V 1+1, sted.open 2, rmn.ky 1, rmn.pt 1)");
    }

    static byte[] patchE(byte[] d) {
        ClassReader cr = new ClassReader(d);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, final String name, final String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                final boolean dm = name.equals("dm") && desc.equals("(Ld;IIII)V");
                final boolean ab = name.equals("a") && desc.equals("(B)V");
                final boolean so = (name.equals("a") && desc.equals("(Z)V")) || (name.equals("f") && desc.equals("()V"));
                if (!dm && !ab && !so) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    public void visitIntInsn(int op, int v) {
                        if ((dm || ab) && op == Opcodes.BIPUSH && v == 80) {
                            // sebelumnya ILOAD x; tepat sebelum IF_ICMPNE: bandingkan (id >> 1) dengan 40 (80 dan 81)
                            super.visitInsn(Opcodes.ICONST_1); super.visitInsn(Opcodes.ISHR); super.visitIntInsn(Opcodes.BIPUSH, 40);
                            if (dm) nDm++; else nAb++;
                            return;
                        }
                        super.visitIntInsn(op, v);
                    }
                    public void visitLdcInsn(Object c) {
                        if (dm && "STATUS MODIFIER".equals(c)) {
                            super.visitVarInsn(Opcodes.ILOAD, 4);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "cht", "nm", "(I)Ljava/lang/String;", false);
                            nDmName++;
                            return;
                        }
                        super.visitLdcInsn(c);
                    }
                    public void visitMethodInsn(int op, String o, String n, String ds, boolean itf) {
                        if (ab && op == Opcodes.INVOKESTATIC && o.equals("sted") && n.equals("op") && ds.equals("()V")) {
                            super.visitVarInsn(Opcodes.ILOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "cht", "go", "(I)V", false);
                            nAbOp++;
                            return;
                        }
                        super.visitMethodInsn(op, o, n, ds, itf);
                    }
                    public void visitFieldInsn(int op, String o, String n, String ds) {
                        if (so && op == Opcodes.GETSTATIC && o.equals("sted") && n.equals("open")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "cht", "so", "()Z", false);
                            nSo++;
                            return;
                        }
                        super.visitFieldInsn(op, o, n, ds);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }

    static byte[] patchRmn(byte[] d) {
        ClassReader cr = new ClassReader(d);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, final String name, final String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    public void visitMethodInsn(int op, String o, String n, String ds, boolean itf) {
                        if (op == Opcodes.INVOKESTATIC && o.equals("sted") && n.equals("ky") && ds.equals("(I)Z")) {
                            super.visitMethodInsn(op, "cht", "ky2", "(I)Z", false); nKy++; return;
                        }
                        if (op == Opcodes.INVOKESTATIC && o.equals("sted") && n.equals("pt")) {
                            super.visitMethodInsn(op, "cht", "pt2", ds, false); nPt++; return;
                        }
                        super.visitMethodInsn(op, o, n, ds, itf);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}

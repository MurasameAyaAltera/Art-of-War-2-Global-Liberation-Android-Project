// Mengunci GRAPHICS ke MAX (a.Z = 2): level MIN/MED merusak mod 60 fps dan HUD. Jalankan SEKALI (gagal keras bila jumlah situs tidak cocok):
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED GfxLockPatch.java masuk.jar keluar.jar
//  - e.*: setiap PUTFIELD a.Z : B dipaksa 2 (POP; ICONST_2 sebelum PUTFIELD): berlaku untuk menu, muat pengaturan (RMS) dan muat save.
//  - e.d(II)V: ILOAD 2 (level baru) -> ICONST_2, supaya a.bi/penyetelan lain ikut level MAX.
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class GfxLockPatch {
    static int nPut, nLoad;
    public static void main(String[] args) throws Exception {
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            ZipEntry en;
            while ((en = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                if (en.getName().equals("e.class")) d = patchE(d);
                out.putNextEntry(new ZipEntry(en.getName())); out.write(d); out.closeEntry();
            }
        }
        System.out.println("PUTFIELD a.Z=" + nPut + " ILOAD2 di e.d=" + nLoad);
        if (nPut < 1 || nLoad < 1) throw new IllegalStateException("situs tidak cocok");
    }
    static byte[] patchE(byte[] d) {
        ClassReader cr = new ClassReader(d);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, final String name, final String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                final boolean dd = name.equals("d") && desc.equals("(II)V");
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    public void visitVarInsn(int op, int v) {
                        if (dd && op == Opcodes.ILOAD && v == 2) { super.visitInsn(Opcodes.ICONST_2); nLoad++; return; }
                        super.visitVarInsn(op, v);
                    }
                    public void visitFieldInsn(int op, String o, String n, String ds) {
                        if (op == Opcodes.PUTFIELD && o.equals("a") && n.equals("Z") && ds.equals("B")) {
                            super.visitInsn(Opcodes.POP); super.visitInsn(Opcodes.ICONST_2); nPut++;
                        }
                        super.visitFieldInsn(op, o, n, ds);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}

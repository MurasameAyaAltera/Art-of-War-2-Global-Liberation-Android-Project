// Peta Besar di tengah viewport LEBAR: e.X()V menghitung x panel eT = (240 - eR) / 2; 240 -> Bridge.viewW.
// Bingkai, ubin tepi, kursor, dan sentuhan panel semuanya relatif eT. Pada 8 kolom viewW = 240 (identik). Pakai SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/BigMapWidePatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class BigMapWidePatch {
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
                            MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                            if (!(name + desc).equals("X()V")) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                public void visitIntInsn(int op, int v) {
                                    if (op == Opcodes.SIPUSH && v == 240) {
                                        super.visitFieldInsn(Opcodes.GETSTATIC, "javax/microedition/lcdui/Bridge", "viewW", "I");
                                        n[0]++;
                                    } else super.visitIntInsn(op, v);
                                }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 1) throw new IllegalStateException("situs: " + n[0] + " (harapan 1)");
        System.out.println("ok: 1 situs");
    }
}

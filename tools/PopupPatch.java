// Popup menu bangunan/dialog (e.aL != 145) digambar di tengah layar 240x320: e.a(Z)V mengirim y = 160.
// Ganti literal itu dengan Bridge.midY (= viewH/2) agar popup tetap di tengah viewport tinggi. Pakai SEKALI, sesudah RowsPatch/DimPatch:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/PopupPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class PopupPatch {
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
                            if (!(name + desc).equals("a(Z)V")) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                public void visitIntInsn(int op, int v) {
                                    if (op == Opcodes.SIPUSH && v == 160) {
                                        super.visitFieldInsn(Opcodes.GETSTATIC, "javax/microedition/lcdui/Bridge", "midY", "I");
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
        if (n[0] != 1) throw new IllegalStateException("situs popup: " + n[0] + " (harapan 1)");
        System.out.println("ok: 1 situs popup");
    }
}

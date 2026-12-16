// Popup menu bangunan/dialog digambar di tengah layar 240 px: e.a(Z)V mengirim x = 120 (BIPUSH 120) di DUA situs (popup e.aP dan popup e.aL != 145).
// Ganti literal itu dengan Bridge.midX (= viewW/2) agar popup tetap di tengah viewport LEBAR (landscape). Pada 8 kolom midX = 120 -> identik.
// Pakai SEKALI, sesudah PopupPatch (midY):
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/PopupXPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class PopupXPatch {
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
                                    if (op == Opcodes.BIPUSH && v == 120) {
                                        super.visitFieldInsn(Opcodes.GETSTATIC, "javax/microedition/lcdui/Bridge", "midX", "I");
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
        if (n[0] != 2) throw new IllegalStateException("situs popup x: " + n[0] + " (harapan 2)");
        System.out.println("ok: 2 situs popup x");
    }
}

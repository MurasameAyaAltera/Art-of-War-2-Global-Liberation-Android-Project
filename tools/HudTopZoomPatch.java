// HUD atas (minimap + unit/listrik/uang) diperbesar 135%: di e.a(Z)V seluruh HUD atas digambar SATU panggilan e.a(133,0,0,1,0)
// (sprite 133; terbukti di simulator: menyembunyikan panggilan ini menghilangkan minimap dan bar unit/listrik/uang, tidak ada yang lain).
// Panggilan itu dibungkus Bridge.hudTopBegin()V ... Bridge.hudTopEnd()V supaya Graphics menggambarnya ke lapisan terpisah.
// Sisipan netral stack (static void tanpa argumen), StackMapTable tetap valid. Gagal keras bila situs != 1. Pakai SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/HudTopZoomPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class HudTopZoomPatch {
    static final String B = "javax/microedition/lcdui/Bridge";
    static int begin = 0, end = 0;
    public static void main(String[] a) throws Exception {
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                if (e.getName().equals("e.class")) d = patch(d);
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (begin != 1 || end != 1) throw new IllegalStateException("situs: begin=" + begin + " end=" + end + " (harapan 1 dan 1)");
        System.out.println("ok: HUD atas dibungkus (e.a(Z)V, sprite 133)");
    }
    static byte[] patch(byte[] b) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(cr, 0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                if (!(name + desc).equals("a(Z)V")) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    boolean armed = false;
                    public void visitIntInsn(int op, int v) {
                        if (op == Opcodes.SIPUSH && v == 133) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, B, "hudTopBegin", "()V", false);
                            begin++; armed = true;
                        }
                        super.visitIntInsn(op, v);
                    }
                    public void visitMethodInsn(int op, String o, String n, String d, boolean i) {
                        super.visitMethodInsn(op, o, n, d, i);
                        if (armed && op == Opcodes.INVOKEVIRTUAL && o.equals("e") && n.equals("a") && d.equals("(IIIII)V")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, B, "hudTopEnd", "()V", false);
                            end++; armed = false;
                        }
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}

// Bar loading lebar: di a.b(I)V satu-satunya Graphics.fillRect(IIII)V (5 segmen bar) -> Bridge.loadRect(Graphics,IIII)V.
// Bridge.loadRect memetakan bar asli 100x5 ke bar selebar sayap GLOBAL dan tinggi 15 (lihat Bridge/Image.replacementBg).
// Jalankan SEKALI:  java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/LoadBarPatch.java masuk.jar keluar.jar
// Gagal keras bila situs != 1 (jar yang sudah dipatch tidak punya fillRect lagi di a.b(I)V -> "harapan 1").
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class LoadBarPatch {
    public static void main(String[] args) throws Exception {
        int[] n = { 0 };
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                if (e.getName().equals("a.class")) {
                    ClassReader cr = new ClassReader(d);
                    ClassWriter cw = new ClassWriter(cr, 0);
                    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                        public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                            MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                            if (!name.equals("b") || !desc.equals("(I)V")) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                public void visitMethodInsn(int op, String o, String nm, String d2, boolean itf) {
                                    if (op == Opcodes.INVOKEVIRTUAL && o.equals("javax/microedition/lcdui/Graphics") && nm.equals("fillRect") && d2.equals("(IIII)V")) {
                                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "javax/microedition/lcdui/Bridge", "loadRect", "(Ljavax/microedition/lcdui/Graphics;IIII)V", false);
                                        n[0]++;
                                        return;
                                    }
                                    super.visitMethodInsn(op, o, nm, d2, itf);
                                }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 1) throw new IllegalStateException("situs fillRect di a.b(I)V: " + n[0] + " (harapan 1)");
        System.out.println("ok: bar loading -> Bridge.loadRect (1 situs)");
    }
}

// HUD bawah lama (sprite 134 dan 144) digambar e.a(Z)V lewat e.a(IIIII)V dengan y = Bridge.viewH.
// Ganti argumen y di dua situs itu menjadi Bridge.hudSpriteY(): = viewH normal, = viewH+4000 (di luar buffer, terpotong)
// saat mode peta (a.eQ == 1) dan Bridge.hudNew aktif, sehingga HUD lama tidak tergambar dan HUD baru (Android) menggantikannya.
// Pause (eQ 0) dan Peta Besar (eQ 2) tidak berubah. Pakai SEKALI atas jar repo:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/HudHidePatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class HudHidePatch {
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
                                int sprite = 0, step = 0;   // step 1: SIPUSH 134/144 terlihat; 2: ICONST_0 (x) terlihat; berikutnya GETSTATIC viewH = y
                                public void visitIntInsn(int op, int v) {
                                    if (op == Opcodes.SIPUSH && (v == 134 || v == 144)) { sprite = v; step = 1; } else step = 0;
                                    super.visitIntInsn(op, v);
                                }
                                public void visitInsn(int op) {
                                    if (step == 1 && op == Opcodes.ICONST_0) step = 2; else step = 0;
                                    super.visitInsn(op);
                                }
                                public void visitFieldInsn(int op, String owner, String fn, String fd) {
                                    if (step == 2 && op == Opcodes.GETSTATIC && owner.equals("javax/microedition/lcdui/Bridge") && fn.equals("viewH")) {
                                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "javax/microedition/lcdui/Bridge", "hudSpriteY", "()I", false);
                                        n[0]++;
                                    } else super.visitFieldInsn(op, owner, fn, fd);
                                    step = 0;
                                }
                                public void visitVarInsn(int op, int v) { step = 0; super.visitVarInsn(op, v); }
                                public void visitMethodInsn(int op, String o, String nm, String ds, boolean itf) { step = 0; super.visitMethodInsn(op, o, nm, ds, itf); }
                                public void visitJumpInsn(int op, Label l) { step = 0; super.visitJumpInsn(op, l); }
                                public void visitLdcInsn(Object o) { step = 0; super.visitLdcInsn(o); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 2) throw new IllegalStateException("situs HUD bawah: " + n[0] + " (harapan 2)");
        System.out.println("ok: 2 situs HUD bawah");
    }
}

// Pause dan layar misi berlatar dunia (e.dm == false) selebar viewport landscape:
//  - e.f()V: 8 kotak menu di x = 120 -> Bridge.menuX(e.dm); penunjuk/sprite x = 30 -> 30 + Bridge.menuDx(e.dm)
//  - e.h(IIIII)V: 4 teks menu/dialog di x = 120 -> Bridge.textX(e.dm, e.h.eQ)
//  - e.a(Z)V: lapisan gelap 2103 (lebar 240) diulang di x = 240 dan 480 (cukup sampai 24 kolom = 720 px)
// Layar latar bola dunia (dm == true: menu utama, kartu misi) tetap di koordinat 240. Pada 8 kolom perilaku identik.
// Pakai SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/PauseWidePatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class PauseWidePatch {
    static final String B = "javax/microedition/lcdui/Bridge";

    public static void main(String[] args) throws Exception {
        int[] menu = { 0 }, cur = { 0 }, dim = { 0 }, text = { 0 };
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
                            boolean f = (name + desc).equals("f()V"), a = (name + desc).equals("a(Z)V");
                            if ((name + desc).equals("h(IIIII)V")) return new MethodVisitor(Opcodes.ASM9, mv) {
                                public void visitIntInsn(int op, int v) {
                                    if (op != Opcodes.BIPUSH || v != 120) { super.visitIntInsn(op, v); return; }
                                    super.visitVarInsn(Opcodes.ALOAD, 0);
                                    super.visitFieldInsn(Opcodes.GETFIELD, "e", "dm", "Z");
                                    super.visitVarInsn(Opcodes.ALOAD, 0);
                                    super.visitFieldInsn(Opcodes.GETFIELD, "e", "h", "La;");
                                    super.visitFieldInsn(Opcodes.GETFIELD, "a", "eQ", "B");
                                    super.visitMethodInsn(Opcodes.INVOKESTATIC, B, "textX", "(ZB)I", false);
                                    text[0]++;
                                }
                                public void visitMaxs(int s, int l) { super.visitMaxs(s + 4, l); }
                            };
                            if (!f && !a) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                int dimArgs;   // jumlah konstanta sesudah SIPUSH 2103
                                boolean dim320;
                                void dm(String m) {
                                    super.visitVarInsn(Opcodes.ALOAD, 0);
                                    super.visitFieldInsn(Opcodes.GETFIELD, "e", "dm", "Z");
                                    super.visitMethodInsn(Opcodes.INVOKESTATIC, B, m, "(Z)I", false);
                                }
                                public void visitIntInsn(int op, int v) {
                                    if (f && op == Opcodes.BIPUSH && v == 120) { dm("menuX"); menu[0]++; return; }
                                    super.visitIntInsn(op, v);
                                    if (f && op == Opcodes.BIPUSH && v == 30) { dm("menuDx"); super.visitInsn(Opcodes.IADD); cur[0]++; }
                                    if (a && v == 2103) dimArgs = 1;
                                    else if (a && dimArgs > 0 && v == 320) dim320 = true;
                                }
                                public void visitMethodInsn(int op, String o, String m, String md, boolean itf) {
                                    super.visitMethodInsn(op, o, m, md, itf);
                                    if (a && dim320 && o.equals("e") && m.equals("a") && md.equals("(III)V")) {
                                        for (int x = 240; x <= 480; x += 240)
                                            for (int y = 0; y <= 320; y += 320) {
                                                super.visitVarInsn(Opcodes.ALOAD, 0);
                                                super.visitIntInsn(Opcodes.SIPUSH, 2103);
                                                super.visitIntInsn(Opcodes.SIPUSH, x);
                                                super.visitIntInsn(Opcodes.SIPUSH, y);
                                                super.visitMethodInsn(op, o, m, md, itf);
                                            }
                                        dim320 = false; dimArgs = 0; dim[0]++;
                                    }
                                }
                                public void visitMaxs(int s, int l) { super.visitMaxs(s + 4, l); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (menu[0] != 8 || cur[0] != 1 || dim[0] != 1 || text[0] != 4) throw new IllegalStateException("situs: menu " + menu[0] + "/8, penunjuk " + cur[0] + "/1, redup " + dim[0] + "/1, teks " + text[0] + "/4");
        System.out.println("ok: 8 menu, 1 penunjuk, 1 redup, 4 teks");
    }
}

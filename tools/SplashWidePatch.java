// Splash (/l1) dan loading (/l2) selebar viewport landscape (class a):
//  1) a.h()V : drawImage(/l{i}, 135, bufH/2, anchor 3)  -> x = bufW/2  (pusat buffer; 8 kolom: 135, sama)
//  2) a.b(I)V: progress bar fillRect(85 + fq[i], ...)    -> x = midX - 35 (8 kolom: 85, sama)
// Jalankan SEKALI (sesudah LoadingBgPatch & ColsPatch):
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/SplashWidePatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class SplashWidePatch {
    static final String BR = "javax/microedition/lcdui/Bridge";
    public static void main(String[] args) throws Exception {
        int[] n = { 0, 0 };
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
                            final boolean isH = name.equals("h") && desc.equals("()V");
                            final boolean isB = name.equals("b") && desc.equals("(I)V");
                            MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                            if (!isH && !isB) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                int held = -1;   // SIPUSH 135 retained until the next instruction shows what follows
                                void flush() { if (held >= 0) { super.visitIntInsn(Opcodes.SIPUSH, held); held = -1; } }
                                public void visitIntInsn(int op, int v) {
                                    flush();
                                    if (isH && op == Opcodes.SIPUSH && v == 135) { held = 135; return; }
                                    if (isB && op == Opcodes.BIPUSH && v == 85) {
                                        super.visitFieldInsn(Opcodes.GETSTATIC, BR, "midX", "I");
                                        super.visitIntInsn(Opcodes.BIPUSH, -35);
                                        super.visitInsn(Opcodes.IADD); n[1]++; return;
                                    }
                                    super.visitIntInsn(op, v);
                                }
                                public void visitFieldInsn(int op, String o, String nm, String ds) {
                                    if (held >= 0 && op == Opcodes.GETSTATIC && o.equals(BR) && nm.equals("bufH")) {
                                        held = -1;   // 135 -> Bridge.bufW / 2
                                        super.visitFieldInsn(Opcodes.GETSTATIC, BR, "bufW", "I");
                                        super.visitInsn(Opcodes.ICONST_2); super.visitInsn(Opcodes.IDIV); n[0]++;
                                    }
                                    flush(); super.visitFieldInsn(op, o, nm, ds);
                                }
                                public void visitInsn(int op) { flush(); super.visitInsn(op); }
                                public void visitVarInsn(int op, int v) { flush(); super.visitVarInsn(op, v); }
                                public void visitMethodInsn(int op, String o, String nm, String ds, boolean i) { flush(); super.visitMethodInsn(op, o, nm, ds, i); }
                                public void visitJumpInsn(int op, Label l) { flush(); super.visitJumpInsn(op, l); }
                                public void visitLdcInsn(Object v) { flush(); super.visitLdcInsn(v); }
                                public void visitLabel(Label l) { flush(); super.visitLabel(l); }
                                public void visitMaxs(int s, int l) { flush(); super.visitMaxs(s + 2, l); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 1 || n[1] != 1) throw new IllegalStateException("situs: " + n[0] + "," + n[1] + " (harapan 1,1)");
        System.out.println("ok: splash/loading di tengah bufW, bar di midX-35");
    }
}

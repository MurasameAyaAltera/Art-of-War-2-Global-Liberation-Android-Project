// Latar loading baru (240 x tinggi viewport) di class a:
//  1) bg /l2 digambar di (135,170) anchor 3 = pusat buffer 320 px -> pusat buffer sebenarnya: y = Bridge.bufH / 2 (16 baris: 170, sama).
//  2) progress bar: fillRect(85+.., 312+.., ..) -> y = Bridge.loadBarY (default 312; diisi Image dari garis grid ke-4 bg_loading).
// Jalankan SEKALI:  java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/LoadingBgPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class LoadingBgPatch {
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
                            return new MethodVisitor(Opcodes.ASM9, super.visitMethod(acc, name, desc, sig, ex)) {
                                int prev = -1;
                                public void visitIntInsn(int op, int v) {
                                    if (op == Opcodes.SIPUSH && v == 170 && prev == 135) {
                                        super.visitFieldInsn(Opcodes.GETSTATIC, "javax/microedition/lcdui/Bridge", "bufH", "I");
                                        super.visitInsn(Opcodes.ICONST_2); super.visitInsn(Opcodes.IDIV); n[0]++; prev = -1; return;
                                    }
                                    if (op == Opcodes.SIPUSH && v == 312) {
                                        super.visitFieldInsn(Opcodes.GETSTATIC, "javax/microedition/lcdui/Bridge", "loadBarY", "I");
                                        n[1]++; prev = -1; return;
                                    }
                                    prev = op == Opcodes.SIPUSH ? v : -1;
                                    super.visitIntInsn(op, v);
                                }
                                public void visitInsn(int op) { prev = -1; super.visitInsn(op); }
                                public void visitVarInsn(int op, int v) { prev = -1; super.visitVarInsn(op, v); }
                                public void visitFieldInsn(int op, String o, String nm, String d) { prev = -1; super.visitFieldInsn(op, o, nm, d); }
                                public void visitMethodInsn(int op, String o, String nm, String d, boolean i) { prev = -1; super.visitMethodInsn(op, o, nm, d, i); }
                                public void visitJumpInsn(int op, Label l) { prev = -1; super.visitJumpInsn(op, l); }
                                public void visitLdcInsn(Object v) { prev = -1; super.visitLdcInsn(v); }
                                public void visitMaxs(int s, int l) { super.visitMaxs(s + 2, l); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 1 || n[1] != 1) throw new IllegalStateException("situs: " + n[0] + "," + n[1] + " (harapan 1,1)");
        System.out.println("ok: pusat bg + bar");
    }
}

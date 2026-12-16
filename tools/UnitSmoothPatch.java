// Interpolasi gerak unit: di e.d(III)V, "sx + eu[202+id]" dan "sy + eu[303+id]" dialihkan ke Bridge.unitX/unitY(III)I.
// Pakai SEKALI: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/UnitSmoothPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.nio.file.*;
import java.util.zip.*;
import java.io.*;

public class UnitSmoothPatch {
    static int sites;
    public static void main(String[] a) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(a[0])); ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (ZipEntry z; (z = in.getNextEntry()) != null; ) {
                byte[] b = in.readAllBytes();
                if (z.getName().equals("e.class")) b = patch(b);
                ZipEntry n = new ZipEntry(z.getName()); n.setTime(z.getTime());
                out.putNextEntry(n); out.write(b); out.closeEntry();
            }
        }
        if (sites != 2) throw new IllegalStateException("situs = " + sites + " (harus 2; jar sudah dipatch?)");
        Files.write(Paths.get(a[1]), bytes.toByteArray());
        System.out.println("ok: 2 situs posisi unit");
    }
    static byte[] patch(byte[] b) {
        ClassReader r = new ClassReader(b);
        ClassWriter w = new ClassWriter(r, ClassWriter.COMPUTE_MAXS);
        r.accept(new ClassVisitor(Opcodes.ASM9, w) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                if (!name.equals("d") || !desc.equals("(III)V")) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    int step, off;   // pola: SIPUSH 202|303, ILOAD 1, IADD, BALOAD, IADD
                    public void visitIntInsn(int op, int v) {
                        super.visitIntInsn(op, v);
                        if (op == Opcodes.SIPUSH && (v == 202 || v == 303)) { off = v; step = 1; } else step = 0;
                    }
                    public void visitVarInsn(int op, int v) {
                        super.visitVarInsn(op, v);
                        step = step == 1 && op == Opcodes.ILOAD && v == 1 ? 2 : 0;
                    }
                    public void visitInsn(int op) {
                        if (step == 4 && op == Opcodes.IADD) {
                            super.visitVarInsn(Opcodes.ILOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "javax/microedition/lcdui/Bridge", off == 202 ? "unitX" : "unitY", "(III)I", false);
                            sites++; step = 0;
                            return;
                        }
                        super.visitInsn(op);
                        step = step == 2 && op == Opcodes.IADD ? 3 : step == 3 && op == Opcodes.BALOAD ? 4 : 0;
                    }
                };
            }
        }, 0);
        return w.toByteArray();
    }
}

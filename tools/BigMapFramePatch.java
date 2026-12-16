// Bingkai Peta Besar tidak pas pada peta yang lebar/tingginya bukan kelipatan 20 (mis. cc/m2 = 50x50, cc/m5 = 80x50, peta acak).
// e.X()V menggambar tepi bingkai dengan ubin 20 px (sprite 2037 atas, 2038 kanan, 2039 bawah, 2040 kiri; loop i += 20 sampai eR / eS).
// Panel = eR x eS (mis. 50 pada zoom terkecil), jadi ubin terakhir kelebihan sampai 19 px: tepi atas/bawah melewati sudut kanan dan
// tepi kiri/kanan turun melewati sudut bawah.
// Perbaikan: sebelum tiap ubin, klip dipasang ke rentang panel (atas/bawah: x = [15+eP+eT, +eR]; kiri/kanan: y = [10+eQ+eU, +eS]), dan
// klip penuh (0,0,500,Bridge.bufH) dipasang lagi sebelum setColor(1825) (isi panel). Sisi-sisi yang kelipatan 20 tidak berubah.
// Kode sisipan netral terhadap stack dan variabel lokal, jadi StackMapTable tetap valid.
// Pakai SEKALI: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/BigMapFramePatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class BigMapFramePatch {
    static final String E = "e", G = "javax/microedition/lcdui/Graphics", BR = "javax/microedition/lcdui/Bridge";
    static int tiles, resets, bufHSeen;

    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipFile in = new ZipFile(args[0]); ZipOutputStream out = new ZipOutputStream(bos)) {
            for (ZipEntry en : java.util.Collections.list(in.entries())) {
                byte[] b = in.getInputStream(en).readAllBytes();
                if (en.getName().equals("e.class")) b = patch(b);
                out.putNextEntry(new ZipEntry(en.getName()));
                out.write(b);
                out.closeEntry();
            }
        }
        if (bufHSeen != 1) throw new IllegalStateException("e.X()V memuat Bridge.bufH " + bufHSeen + "x (harus 1): jar sudah dipatch BigMapFramePatch atau ClipPatch belum dipasang; tidak ditulis");
        if (tiles != 4 || resets != 1) throw new IllegalStateException("situs cocok tiles=" + tiles + " reset=" + resets + " (harus 4 dan 1); tidak ditulis");
        java.nio.file.Files.write(java.nio.file.Paths.get(args[1]), bos.toByteArray());
        System.out.println("BigMapFramePatch: 4 ubin + 1 reset klip");
    }

    // push this.aJ[this.aK]  (Graphics buffer dunia)
    static void pushG(MethodVisitor mv) {
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, E, "aJ", "[Ljavax/microedition/lcdui/Graphics;");
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, E, "aK", "B");
        mv.visitInsn(Opcodes.AALOAD);
    }
    static void pushField(MethodVisitor mv, String n) {
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, E, n, "I");
    }
    // push base + this.a + this.b
    static void pushSum(MethodVisitor mv, int base, String a, String b) {
        mv.visitIntInsn(Opcodes.BIPUSH, base);
        pushField(mv, a); mv.visitInsn(Opcodes.IADD);
        pushField(mv, b); mv.visitInsn(Opcodes.IADD);
    }
    static void call(MethodVisitor mv) {
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, E, "c", "(Ljavax/microedition/lcdui/Graphics;IIII)V", false);
    }
    // tepi atas/bawah: klip x ke panel
    static void clipH(MethodVisitor mv) {
        pushG(mv);
        pushSum(mv, 15, "eP", "eT");
        mv.visitInsn(Opcodes.ICONST_0);
        pushField(mv, "eR");
        mv.visitFieldInsn(Opcodes.GETSTATIC, BR, "bufH", "I");
        call(mv);
    }
    // tepi kiri/kanan: klip y ke panel
    static void clipV(MethodVisitor mv) {
        pushG(mv);
        mv.visitInsn(Opcodes.ICONST_0);
        pushSum(mv, 10, "eQ", "eU");
        mv.visitIntInsn(Opcodes.SIPUSH, 500);
        pushField(mv, "eS");
        call(mv);
    }
    static void clipFull(MethodVisitor mv) {
        pushG(mv);
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitIntInsn(Opcodes.SIPUSH, 500);
        mv.visitFieldInsn(Opcodes.GETSTATIC, BR, "bufH", "I");
        call(mv);
    }

    static byte[] patch(byte[] b) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                if (!name.equals("X") || !desc.equals("()V")) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    public void visitFieldInsn(int op, String o, String n, String d) {
                        if (n.equals("bufH")) bufHSeen++;   // jar asli: 1 (ClipPatch). Lebih dari 1 = patch ini sudah terpasang.
                        super.visitFieldInsn(op, o, n, d);
                    }
                    public void visitIntInsn(int op, int v) {
                        if (op == Opcodes.SIPUSH && v >= 2037 && v <= 2040) {
                            tiles++;
                            // 2037 atas, 2039 bawah = horizontal; 2038 kanan, 2040 kiri = vertikal
                            if (v == 2037 || v == 2039) clipH(mv); else clipV(mv);
                        } else if (op == Opcodes.SIPUSH && v == 1825) {
                            resets++;
                            clipFull(mv);   // sesudah loop ubin terakhir, sebelum setColor + isi panel
                        }
                        super.visitIntInsn(op, v);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}

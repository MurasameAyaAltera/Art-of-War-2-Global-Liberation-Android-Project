// Memusatkan dialog CHEAT (cht), ADVANCED SFX (sfx) dan STATUS MODIFIER (sted) secara vertikal.
// Ketiganya menghitung y0 = (H - ph) / 2 + 15 di method pt(Graphics,Canvas): sisa +15 dibuang dengan
// mengganti BIPUSH 15 menjadi ICONST_0 (tumpukan & StackMapTable tetap valid). Gagal keras bila jumlah situs != 1.
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/CenterDlgPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class CenterDlgPatch {
    static final Set<String> TARGET = new HashSet<>(Arrays.asList("cht.class", "sfx.class", "sted.class"));
    static final Map<String, Integer> N = new HashMap<>();
    public static void main(String[] a) throws Exception {
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                String n = e.getName();
                if (TARGET.contains(n)) d = patch(d, n);
                out.putNextEntry(new ZipEntry(n)); out.write(d); out.closeEntry();
            }
        }
        for (String t : TARGET) if (N.getOrDefault(t, 0) != 1)
            throw new IllegalStateException("situs " + t + " = " + N.getOrDefault(t, 0) + " (harapan 1)");
        System.out.println("ok: " + N);
    }
    static byte[] patch(byte[] b, String name) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(cr, 0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String mn, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, mn, desc, sig, ex);
                if (!(mn + desc).equals("pt(Ljavax/microedition/lcdui/Graphics;Ljavax/microedition/lcdui/Canvas;)V")) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    public void visitIntInsn(int op, int v) {
                        if (op == Opcodes.BIPUSH && v == 15) { N.merge(name, 1, Integer::sum); super.visitInsn(Opcodes.ICONST_0); }
                        else super.visitIntInsn(op, v);
                    }
                };
            }
        }, ClassReader.EXPAND_FRAMES == 0 ? 0 : 0);
        return cw.toByteArray();
    }
}

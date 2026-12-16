// Dialog mod di layar globe (letterbox 240 px): sfx.pt (ADVANCED SFX) dan rmn.pt cabang SETTINGS (MAP SETTINGS) memusatkan kotaknya
// dengan Canvas.getWidth() = lebar viewport (mis. 690), jadi kotak jatuh di luar strip 240 px yang tampil (tidak terlihat / tidak di tengah).
// Ganti INVOKEVIRTUAL Canvas.getWidth()I di kedua method dengan Bridge.dlgW(Canvas,boolean)I (true = dialog sungguhan: tanpa zoom) (240 di layar globe, lebar penuh di latar dunia).
// Gagal keras bila jumlah situs != 1 per kelas. Pakai SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/DlgWidePatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class DlgWidePatch {
    static int sfxN = 0, rmnN = 0;
    public static void main(String[] a) throws Exception {
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                String n = e.getName();
                if (n.equals("sfx.class") || n.equals("rmn.class")) d = patch(d, n.equals("sfx.class"));
                ZipEntry ne = new ZipEntry(n); out.putNextEntry(ne); out.write(d); out.closeEntry();
            }
        }
        if (sfxN != 1 || rmnN != 1) throw new IllegalStateException("situs getWidth: sfx=" + sfxN + " rmn=" + rmnN + " (harapan 1 dan 1)");
        System.out.println("ok: 2 situs (sfx.pt, rmn.pt)");
    }
    static byte[] patch(byte[] b, boolean sfx) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);   // frame tidak berubah; hanya tinggi stack +1
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                if (!(name + desc).equals("pt(Ljavax/microedition/lcdui/Graphics;Ljavax/microedition/lcdui/Canvas;)V")) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    public void visitMethodInsn(int op, String o, String n, String d, boolean i) {
                        if (op == Opcodes.INVOKEVIRTUAL && o.equals("javax/microedition/lcdui/Canvas") && n.equals("getWidth") && d.equals("()I")) {
                            if (sfx) { sfxN++; super.visitInsn(Opcodes.ICONST_1); }
                            else { rmnN++; super.visitVarInsn(Opcodes.ILOAD, 8); }   // rmn.pt: var 8 = (mode == SETTINGS), sudah terisi sebelum getWidth; panel RANDOM MAP (false) tetap zoom 135%
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "javax/microedition/lcdui/Bridge", "dlgW", "(Ljavax/microedition/lcdui/Canvas;Z)I", false);
                        } else super.visitMethodInsn(op, o, n, d, i);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}

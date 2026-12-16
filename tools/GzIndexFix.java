// e.v()V (geser kamera kanan saat penempatan bangunan) membaca a.gz[18][aG]: 18 = INDEKS TABEL, bukan jumlah baris.
// RowsPatch salah mengubahnya jadi Bridge.rowsPlus2 (kebetulan benar di 16 baris, di 25/26 baris -> AIOOBE length=26 index=27).
// Kembalikan ke BIPUSH 18 (2 situs, hanya di e.v()V). Jalankan SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/GzIndexFix.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class GzIndexFix {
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
                            if (!(name + desc).equals("v()V")) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                boolean afterGz;
                                public void visitFieldInsn(int op, String owner, String nm, String d) {
                                    if (op == Opcodes.GETSTATIC && afterGz && nm.equals("rowsPlus2")) {
                                        super.visitIntInsn(Opcodes.BIPUSH, 18); n[0]++; afterGz = false; return;
                                    }
                                    afterGz = op == Opcodes.GETFIELD && owner.equals("a") && nm.equals("gz");
                                    super.visitFieldInsn(op, owner, nm, d);
                                }
                                public void visitInsn(int op) { afterGz = false; super.visitInsn(op); }
                                public void visitVarInsn(int op, int v) { afterGz = false; super.visitVarInsn(op, v); }
                                public void visitIntInsn(int op, int v) { afterGz = false; super.visitIntInsn(op, v); }
                                public void visitJumpInsn(int op, Label l) { afterGz = false; super.visitJumpInsn(op, l); }
                                public void visitMethodInsn(int op, String o, String nm, String d, boolean i) { afterGz = false; super.visitMethodInsn(op, o, nm, d, i); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 2) throw new IllegalStateException("situs: " + n[0] + " (harapan 2)");
        System.out.println("ok: 2 situs");
    }
}

// Menu mod (RANDOM MAP, MAP SETTINGS, CUSTOM CAMPAIGN) berputar di ujung daftar (sel ^= 1, (i+-1) % n), sedangkan menu bawaan game berhenti di ujung.
// Akibatnya geser jari (banyak tombol arah beruntun) membuat sorotan bolak-balik. Sebelum tiap PUTSTATIC hasil putar, nilai baru diganti
// Bridge.navClamp(lama, tombol, n): tombol 8 (bawah) -> min(lama+1, n-1), selain itu (atas) -> max(lama-1, 0).
// 5 situs (gagal keras bila beda): rmn.ky: sel (IXOR), row x2 (IREM); crk/CCamp.key: csel (IREM), sel (IXOR). Pakai SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/NavClampPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class NavClampPatch {
    static int nRmnSel, nRmnRow, nCcSel, nCcCsel;
    public static void main(String[] a) throws Exception {
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                String n = e.getName();
                if (n.equals("rmn.class")) d = patch(d, "rmn", "ky(I)Z");
                else if (n.equals("crk/CCamp.class")) d = patch(d, "crk/CCamp", "key(I)I");
                out.putNextEntry(new ZipEntry(n)); out.write(d); out.closeEntry();
            }
        }
        if (nRmnSel != 1 || nRmnRow != 2 || nCcSel != 1 || nCcCsel != 1)
            throw new IllegalStateException("situs: rmn.sel=" + nRmnSel + " rmn.row=" + nRmnRow + " CCamp.sel=" + nCcSel + " CCamp.csel=" + nCcCsel + " (harapan 1,2,1,1)");
        System.out.println("ok: 5 situs");
    }
    static byte[] patch(byte[] b, final String cls, final String method) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);   // frame tidak berubah (hanya tinggi stack)
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                if (!(name + desc).equals(method)) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    int last = -1;
                    public void visitInsn(int op) { last = op; super.visitInsn(op); }
                    public void visitIntInsn(int op, int v) { last = op; super.visitIntInsn(op, v); }
                    public void visitVarInsn(int op, int v) { last = op; super.visitVarInsn(op, v); }
                    public void visitJumpInsn(int op, Label l) { last = op; super.visitJumpInsn(op, l); }
                    public void visitLdcInsn(Object o) { last = Opcodes.LDC; super.visitLdcInsn(o); }
                    public void visitMethodInsn(int op, String o, String n, String d, boolean i) { last = op; super.visitMethodInsn(op, o, n, d, i); }
                    public void visitFieldInsn(int op, String o, String n, String d) {
                        int prev = last; last = op;
                        if (op == Opcodes.PUTSTATIC && o.equals(cls) && d.equals("I")) {
                            int size = -1;   // 0 = konstanta; -1 = tidak dipatch
                            boolean ixor = prev == Opcodes.IXOR, irem = prev == Opcodes.IREM;
                            if (cls.equals("rmn") && n.equals("sel") && ixor) { nRmnSel++; size = 2; }
                            else if (cls.equals("rmn") && n.equals("row") && irem) { nRmnRow++; size = 6; }
                            else if (cls.equals("crk/CCamp") && n.equals("sel") && ixor) { nCcSel++; size = 2; }
                            else if (cls.equals("crk/CCamp") && n.equals("csel") && irem) { nCcCsel++; size = 0; }
                            if (size != -1) {
                                super.visitInsn(Opcodes.POP);                                   // buang nilai hasil putar
                                super.visitFieldInsn(Opcodes.GETSTATIC, o, n, d);               // nilai lama
                                super.visitVarInsn(Opcodes.ILOAD, 0);                           // tombol (2 atas, 8 bawah)
                                if (size == 0) super.visitFieldInsn(Opcodes.GETSTATIC, "crk/CCamp", "nc", "I");
                                else super.visitIntInsn(Opcodes.BIPUSH, size);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, "javax/microedition/lcdui/Bridge", "navClamp", "(III)I", false);
                            }
                        }
                        super.visitFieldInsn(op, o, n, d);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}

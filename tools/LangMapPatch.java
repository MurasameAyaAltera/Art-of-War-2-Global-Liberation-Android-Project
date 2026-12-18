// Terjemahan teks hasil RANDOM MAP (briefing/tujuan misi di berkas peta) saat bahasa INDONESIA. Jalankan SEKALI:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED LangMapPatch.java masuk.jar keluar.jar lg.class
//  - lg.class diganti versi baru (ada lg.fm([B)[B + tabel MAPT).
//  - crk/RPost.make(J[[B)[B: sebelum tiap ARETURN disisipkan INVOKESTATIC lg.fm([B)[B (gagal keras bila jumlah != 4).
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

public class LangMapPatch {
    static int nRet;
    static byte[] down(byte[] b) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public void visit(int v, int acc, String n, String s, String sup, String[] i) { super.visit(Opcodes.V1_7, acc, n, s, sup, i); }
        }, 0);
        return cw.toByteArray();
    }
    static byte[] patchPost(byte[] d) {
        ClassReader cr = new ClassReader(d);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                if (!(name.equals("make") && desc.equals("(J[[B)[B"))) return mv;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    public void visitInsn(int op) {
                        if (op == Opcodes.ARETURN) { super.visitMethodInsn(Opcodes.INVOKESTATIC, "lg", "fm", "([B)[B", false); nRet++; }
                        super.visitInsn(op);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
    public static void main(String[] a) throws Exception {
        byte[] lg = down(Files.readAllBytes(Paths.get(a[2])));
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]))) {
            ZipEntry en; boolean hadLg = false;
            while ((en = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                String n = en.getName();
                if (n.equals("lg.class")) { d = lg; hadLg = true; }
                else if (n.equals("crk/RPost.class")) {
                    if (new String(d, "ISO-8859-1").contains("\u0000\u0002lg")) throw new IllegalStateException("RPost sudah merujuk lg: patch sudah dijalankan");
                    d = patchPost(d);
                }
                out.putNextEntry(new ZipEntry(n)); out.write(d); out.closeEntry();
            }
            if (!hadLg) throw new IllegalStateException("lg.class tidak ada di jar masukan");
        }
        if (nRet != 4) throw new IllegalStateException("ARETURN di RPost.make != 4: " + nRet);
        System.out.println("ok: RPost.make ARETURN dibungkus=" + nRet);
    }
}

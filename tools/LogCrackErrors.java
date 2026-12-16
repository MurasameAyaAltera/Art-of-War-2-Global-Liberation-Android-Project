// Mengalihkan System.out.println(exception) di crk.Maps.run() dan crk.canvas (crack rank/map) ke
// com.aowmod.gl.android.Host.log(String) agar error yang selama ini DIAM (tidak tampil di overlay
// debug hijau) jadi kelihatan di HP. Tidak mengubah logika crack sama sekali, hanya visibilitas error.
// Dijalankan pada jar class game: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/LogCrackErrors.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/**
 * Kenapa perlu ini:
 * aow2.startApp() -> crk.Maps.run(crk.canvas) -> crk.canvas.start() adalah jalur yang:
 *   1) menulis 15 RMS "aow21<n>" (peta tambahan), dan
 *   2) SELALU (tiap startApp, baik run pertama maupun berikutnya) membuka RMS "aow212",
 *      membaca record #1, mengisi byte[14]=2 (Rank -> General of Army), lalu setRecord lagi.
 * Semua try/catch di sekitar jalur ini (di crk.Maps.run dan di dalam crk.canvas) memakai
 * System.out.println(exception), yang TIDAK muncul di overlay debug (Host.log) ataupun di
 * tempat lain yang terlihat di HP. Jadi kalau langkah (2) gagal (mis. RMS belum berisi record #1
 * pada urutan tertentu, atau exception lain), kita tidak pernah tahu -- gejalanya cuma "Rank
 * tidak naik" tanpa jejak. Patch ini mengubah SETIAP System.out.println(Object)/(String) di
 * kedua class itu menjadi Host.log(String), termasuk throwable (pakai toString()), sehingga
 * pesan errornya tampil di overlay hijau seperti log lain ("rms open ...", dsb).
 */
public class LogCrackErrors {
    static final String[] TARGET_CLASSES = { "crk/Maps.class", "crk/canvas.class" };

    public static void main(String[] args) throws Exception {
        File in = new File(args[0]), out = new File(args[1]);
        try (ZipFile zf = new ZipFile(in); ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(out))) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            boolean[] hit = new boolean[TARGET_CLASSES.length];
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                byte[] data = zf.getInputStream(e).readAllBytes();
                for (int i = 0; i < TARGET_CLASSES.length; i++) {
                    if (e.getName().equals(TARGET_CLASSES[i])) {
                        data = patch(data);
                        hit[i] = true;
                    }
                }
                ZipEntry ne = new ZipEntry(e.getName());
                zo.putNextEntry(ne); zo.write(data); zo.closeEntry();
            }
            for (int i = 0; i < TARGET_CLASSES.length; i++) {
                if (!hit[i]) throw new IllegalStateException("tidak ditemukan di jar: " + TARGET_CLASSES[i]);
            }
        }
        System.out.println("ok -> " + out);
    }

    static byte[] patch(byte[] cls) {
        ClassReader cr = new ClassReader(cls);
        ClassWriter cw = new ClassWriter(cr, 0);
        final int[] rewritten = {0};
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    // Pola asli: GETSTATIC java/lang/System.out ; <push arg> ; INVOKEVIRTUAL println
                    // Kita buang GETSTATIC-nya (tidak diteruskan ke cw), lalu saat sampai di
                    // INVOKEVIRTUAL println kita ganti jadi toString()+Host.log(String) sehingga
                    // stack tetap seimbang tanpa PrintStream di bawahnya.
                    boolean skippedOut = false;

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fname, String fdesc) {
                        if (opcode == Opcodes.GETSTATIC && owner.equals("java/lang/System") && fname.equals("out")) {
                            skippedOut = true; // jangan diteruskan: PrintStream tidak lagi dibutuhkan
                            return;
                        }
                        super.visitFieldInsn(opcode, owner, fname, fdesc);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mname, String mdesc, boolean itf) {
                        boolean isPrintln = opcode == Opcodes.INVOKEVIRTUAL
                                && owner.equals("java/io/PrintStream")
                                && mname.equals("println")
                                && (mdesc.equals("(Ljava/lang/Object;)V") || mdesc.equals("(Ljava/lang/String;)V"));
                        if (isPrintln && skippedOut) {
                            skippedOut = false;
                            rewritten[0]++;
                            if (mdesc.equals("(Ljava/lang/Object;)V")) {
                                // argumen di stack biasanya exception -> jadikan String dulu
                                super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "toString",
                                        "()Ljava/lang/String;", false);
                            }
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/aowmod/gl/android/Host", "log",
                                    "(Ljava/lang/String;)V", false);
                            return;
                        }
                        skippedOut = false;
                        super.visitMethodInsn(opcode, owner, mname, mdesc, itf);
                    }
                };
            }
        }, 0);
        if (rewritten[0] == 0) throw new IllegalStateException("tidak ada println yang dipatch (cek nama class)");
        return cw.toByteArray();
    }
}

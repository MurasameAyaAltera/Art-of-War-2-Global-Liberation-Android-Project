// Bug: pengaturan Status Modifier (RMS "aow2sted") hanya dimuat oleh sted.op() (saat menu dibuka). Efek (sted.sp/pd/pa/ps/adj/tp/tr/tb)
// membaca sted.v dari memori, jadi sesudah game dibuka ulang nilai-nilainya 0 sampai pemain membuka menu / mengubah nilai.
// Perbaikan: sted.<clinit> memanggil sted.ld() di akhir, jadi nilai tersimpan dimuat saat kelas sted pertama kali dipakai.
// Jalankan SEKALI: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED StedAutoLoad.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class StedAutoLoad {
    public static void main(String[] args) throws Exception {
        int[] n = { 0 };
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                if (e.getName().equals("sted.class")) {
                    ClassReader cr = new ClassReader(d);
                    ClassWriter cw = new ClassWriter(cr, 0);
                    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                        public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                            MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                            if (!name.equals("<clinit>")) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                public void visitInsn(int op) {
                                    if (op == Opcodes.RETURN) { super.visitMethodInsn(Opcodes.INVOKESTATIC, "sted", "ld", "()V", false); n[0]++; }
                                    super.visitInsn(op);
                                }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 1) throw new IllegalStateException("situs: " + n[0] + " (harapan 1)");
        System.out.println("ok: sted.<clinit> memanggil ld()");
    }
}

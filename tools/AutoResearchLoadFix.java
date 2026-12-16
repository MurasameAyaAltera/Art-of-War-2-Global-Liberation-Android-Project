// Bug: riset otomatis mod (h.zMrls = MLRS bit 13; h.zAuto = bit 29/36/37) dijalankan di e.j() SEBELUM e.ao()
// memutar ulang semua riset dari h.gg yang disimpan. Akibatnya h.d(13) berjalan 2x saat Load:
// e.bm[2] (tier Vehicle Factory) 1 -> 2, dan tier 2 hanya berisi Fortress + Hammer.
// Perbaikan: zMrls()/zAuto() tidak melakukan apa pun selama Maps.loadFlag (true persis selama e.j() di jalur Load).
// Maps.loadFlag dijadikan public agar bisa dibaca class h.
// Jalankan SEKALI: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED AutoResearchLoadFix.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class AutoResearchLoadFix {
    public static void main(String[] args) throws Exception {
        int[] n = { 0, 0 };
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] d = in.readAllBytes();
                String nm = e.getName();
                if (nm.equals("crk/Maps.class")) {
                    ClassReader cr = new ClassReader(d);
                    ClassWriter cw = new ClassWriter(cr, 0);
                    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                        public FieldVisitor visitField(int acc, String name, String desc, String sig, Object v) {
                            if (name.equals("loadFlag") && desc.equals("Z")) { acc = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC; n[1]++; }
                            return super.visitField(acc, name, desc, sig, v);
                        }
                    }, 0);
                    d = cw.toByteArray();
                } else if (nm.equals("h.class")) {
                    ClassReader cr = new ClassReader(d);
                    final boolean frames = (((d[6] & 0xFF) << 8) | (d[7] & 0xFF)) >= 50;   // class versi < 50 (J2ME asli, 45.3) tanpa StackMapTable
                    ClassWriter cw = new ClassWriter(cr, 0);
                    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                        public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                            MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                            if (!desc.equals("()V") || !(name.equals("zMrls") || name.equals("zAuto"))) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                public void visitCode() {
                                    super.visitCode();
                                    Label go = new Label();
                                    super.visitFieldInsn(Opcodes.GETSTATIC, "crk/Maps", "loadFlag", "Z");
                                    super.visitJumpInsn(Opcodes.IFEQ, go);
                                    super.visitInsn(Opcodes.RETURN);
                                    super.visitLabel(go);
                                    if (frames) super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                                    n[0]++;
                                }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(nm)); out.write(d); out.closeEntry();
            }
        }
        if (n[0] != 2 || n[1] != 1) throw new IllegalStateException("situs h=" + n[0] + " (2), Maps=" + n[1] + " (1)");
        System.out.println("ok: zMrls+zAuto dijaga, Maps.loadFlag public");
    }
}

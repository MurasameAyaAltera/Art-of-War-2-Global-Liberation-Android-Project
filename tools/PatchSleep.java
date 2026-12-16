// Mengalihkan fungsi tidur game a.a(long) ke javax.microedition.lcdui.Bridge.sleep(long) (dipakai PanCam untuk frame tambahan).
// Dijalankan pada jar class game: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/PatchSleep.java masuk.jar keluar.jar
// (memakai ASM bawaan JDK; bila memakai ASM biasa, ganti import ke org.objectweb.asm).
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Rewrites the game's sleep helper a.a(long) to call javax.microedition.lcdui.Bridge.sleep(long) so the shim can use idle time for extra frames. */
public class PatchSleep {
    public static void main(String[] args) throws Exception {
        File in = new File(args[0]), out = new File(args[1]);
        try (ZipFile zf = new ZipFile(in); ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(out))) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                byte[] data = zf.getInputStream(e).readAllBytes();
                if (e.getName().equals("a.class")) data = patch(data);
                ZipEntry ne = new ZipEntry(e.getName());
                zo.putNextEntry(ne); zo.write(data); zo.closeEntry();
            }
        }
        System.out.println("ok -> " + out);
    }
    static byte[] patch(byte[] cls) {
        ClassReader cr = new ClassReader(cls);
        ClassWriter cw = new ClassWriter(cr, 0);
        final boolean[] hit = {false};
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                if (name.equals("a") && desc.equals("(J)V") && (acc & Opcodes.ACC_STATIC) != 0) {
                    hit[0] = true;
                    MethodVisitor mv = super.visitMethod(acc, name, desc, sig, null);
                    mv.visitCode();
                    mv.visitVarInsn(Opcodes.LLOAD, 0);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, "javax/microedition/lcdui/Bridge", "sleep", "(J)V", false);
                    mv.visitInsn(Opcodes.RETURN);
                    mv.visitMaxs(2, 2);
                    mv.visitEnd();
                    return null;   // drop the original body
                }
                return super.visitMethod(acc, name, desc, sig, ex);
            }
        }, 0);
        if (!hit[0]) throw new IllegalStateException("a.a(J)V not found");
        return cw.toByteArray();
    }
}

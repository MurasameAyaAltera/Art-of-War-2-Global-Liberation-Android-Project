// Popup dalam misi (dialog, Objectives, Pause, menu bangunan) diperbesar 135%: tiap pemanggilan yang menggambar popup dibungkus
// Bridge.popupBegin*(this) ... Bridge.popupEnd() supaya Graphics menggambarnya ke lapisan terpisah.
//  - e.f()V: pemanggilan sesudah Bridge.menuX (8 situs) dan sprite gulir sesudah Bridge.menuDx (1 situs) -> popupBeginMenu
//  - e.a(Z)V: pemanggilan sesudah Bridge.midX (2 situs) -> popupBeginMap
// Gagal keras bila jumlah situs tidak cocok. Pakai SEKALI, sesudah PauseWidePatch dan PopupXPatch:
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/PopupZoomPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.zip.*;

public class PopupZoomPatch {
    static final String B = "javax/microedition/lcdui/Bridge";

    public static void main(String[] args) throws Exception {
        int[] menu = { 0 }, map = { 0 }, done = { 0 };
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
                            boolean f = (name + desc).equals("f()V"), a = (name + desc).equals("a(Z)V");
                            if (!f && !a) return mv;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                String want;   // deskriptor pemanggilan popup berikutnya
                                public void visitFieldInsn(int op, String o, String n, String fd) {
                                    if (n.startsWith("popup")) done[0]++;
                                    super.visitFieldInsn(op, o, n, fd);
                                    if (a && op == Opcodes.GETSTATIC && o.equals(B) && n.equals("midX")) want = "(IIIII)V";
                                }
                                public void visitMethodInsn(int op, String o, String m, String md, boolean itf) {
                                    if (o.equals(B) && m.startsWith("popup")) done[0]++;
                                    boolean hit = want != null && o.equals("e") && md.equals(want) && (m.equals("a") || m.equals("o"));
                                    if (hit) {
                                        super.visitVarInsn(Opcodes.ALOAD, 0);
                                        super.visitMethodInsn(Opcodes.INVOKESTATIC, B, f ? "popupBeginMenu" : "popupBeginMap", "(Ljava/lang/Object;)V", false);
                                    }
                                    super.visitMethodInsn(op, o, m, md, itf);
                                    if (hit) {
                                        super.visitMethodInsn(Opcodes.INVOKESTATIC, B, "popupEnd", "()V", false);
                                        want = null;
                                        if (f) menu[0]++; else map[0]++;
                                    }
                                    if (f && o.equals(B) && m.equals("menuX")) want = "(IIIII)V";
                                    if (f && o.equals(B) && m.equals("menuDx") && menu[0] >= 6) want = "(III)V";   // sprite 1886 (penunjuk sebelumnya bukan popup)
                                }
                                public void visitMaxs(int s, int l) { super.visitMaxs(s + 1, l); }
                            };
                        }
                    }, 0);
                    d = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
            }
        }
        if (done[0] != 0) throw new IllegalStateException("jar sudah dipatch");
        if (menu[0] != 9 || map[0] != 2) throw new IllegalStateException("situs: menu " + menu[0] + "/9, peta " + map[0] + "/2");
        System.out.println("ok: 9 situs menu, 2 situs peta");
    }
}

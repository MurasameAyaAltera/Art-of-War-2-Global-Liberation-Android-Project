// Pasang Auto Siege: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/AutoSiegePatch.java masuk.jar zs.class keluar.jar
// Sekali saja. h.k() -> h.zSg(); e.P() (tombol siege, tembak) dan e.O() (gerak/serang) -> memberi tahu zs; e.h(IIIII) -> nilai baris OPTIONS ikut gulir.
import jdk.internal.org.objectweb.asm.*;
import java.nio.file.*;
import java.util.zip.*;
import java.io.*;
import static jdk.internal.org.objectweb.asm.Opcodes.*;

public class AutoSiegePatch {
    static int hk, btn, fire, ord, fit;
    public static void main(String[] a) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(a[0])); ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (ZipEntry z; (z = in.getNextEntry()) != null; ) {
                byte[] b = in.readAllBytes();
                if (z.getName().equals("zs.class")) throw new IllegalStateException("jar sudah dipatch");
                if (z.getName().equals("h.class")) b = patchH(b);
                if (z.getName().equals("e.class")) b = patchE(b);
                ZipEntry n = new ZipEntry(z.getName()); n.setTime(z.getTime());
                out.putNextEntry(n); out.write(b); out.closeEntry();
            }
            out.putNextEntry(new ZipEntry("zs.class")); out.write(Files.readAllBytes(Paths.get(a[1]))); out.closeEntry();
        }
        if (hk != 1 || btn != 1 || fire != 1 || ord != 1 || fit != 2) throw new IllegalStateException("situs hk=" + hk + " btn=" + btn + " fire=" + fire + " ord=" + ord + " fit=" + fit);
        Files.write(Paths.get(a[2]), bytes.toByteArray());
        System.out.println("ok: auto siege");
    }

    static void F(MethodVisitor m) { m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, "h", "F", "[B"); }
    static void gF(MethodVisitor m) { m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, "h", "gF", "I"); }
    static void rs(MethodVisitor m) { m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, "h", "r", "[B"); m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, "h", "s", "[S"); }
    static void xy(MethodVisitor m) {
        F(m); gF(m); m.visitInsn(BALOAD);
        F(m); m.visitIntInsn(BIPUSH, 101); gF(m); m.visitInsn(IADD); m.visitInsn(BALOAD);
    }

    static byte[] patchH(byte[] b) {
        ClassReader r = new ClassReader(b);
        ClassWriter w = new ClassWriter(r, ClassWriter.COMPUTE_MAXS);
        r.accept(new ClassVisitor(ASM9, w) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                if (!name.equals("k") || !desc.equals("()Z")) return mv;
                return new MethodVisitor(ASM9, mv) {
                    public void visitCode() { super.visitCode(); hk++; super.visitVarInsn(ALOAD, 0); super.visitMethodInsn(INVOKESPECIAL, "h", "zSg", "()V", false); }
                };
            }
            public void visitEnd() {
                MethodVisitor m = super.visitMethod(ACC_PRIVATE, "zSg", "()V", null, null);
                Label end = new Label(), loop = new Label(), found = new Label(), none = new Label(), apply = new Label();
                m.visitCode();
                m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, "h", "gE", "I");
                m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, "h", "a", "La;"); m.visitFieldInsn(GETFIELD, "a", "fh", "I");
                m.visitJumpInsn(IF_ICMPEQ, end);                              // tim komputer: logika asli game
                F(m); gF(m); rs(m); m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, "h", "Q", "[[B");
                m.visitMethodInsn(INVOKESTATIC, "zs", "range", "([BI[B[S[[B)I", false);
                m.visitVarInsn(ISTORE, 1);
                m.visitVarInsn(ILOAD, 1); m.visitJumpInsn(IFLE, end);
                m.visitVarInsn(ALOAD, 0); xy(m); m.visitVarInsn(ILOAD, 1); m.visitMethodInsn(INVOKESPECIAL, "h", "a", "(BBI)V", false);
                m.visitVarInsn(ALOAD, 0); m.visitInsn(ICONST_0); m.visitFieldInsn(PUTFIELD, "h", "jl", "I");
                m.visitVarInsn(ALOAD, 0); m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, "h", "gE", "I"); m.visitInsn(ICONST_1); m.visitInsn(IXOR); m.visitFieldInsn(PUTFIELD, "h", "iS", "I");
                Object[] loc = { "h", INTEGER };
                m.visitLabel(loop); m.visitFrame(F_FULL, 2, loc, 0, null);
                m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, "h", "iS", "I"); m.visitInsn(ICONST_4); m.visitJumpInsn(IF_ICMPGE, none);
                m.visitVarInsn(ALOAD, 0); xy(m); m.visitInsn(ICONST_0); m.visitVarInsn(ILOAD, 1); m.visitInsn(ICONST_0);
                m.visitMethodInsn(INVOKESPECIAL, "h", "a", "(BBIII)Z", false); m.visitJumpInsn(IFNE, found);
                m.visitVarInsn(ALOAD, 0); m.visitInsn(DUP); m.visitFieldInsn(GETFIELD, "h", "iS", "I"); m.visitInsn(ICONST_2); m.visitInsn(IADD); m.visitFieldInsn(PUTFIELD, "h", "iS", "I");
                m.visitJumpInsn(GOTO, loop);
                m.visitLabel(found); m.visitFrame(F_FULL, 2, loc, 0, null);
                m.visitInsn(ICONST_1); m.visitVarInsn(ISTORE, 1); m.visitJumpInsn(GOTO, apply);
                m.visitLabel(none); m.visitFrame(F_FULL, 2, loc, 0, null);
                m.visitInsn(ICONST_0); m.visitVarInsn(ISTORE, 1);
                m.visitLabel(apply); m.visitFrame(F_FULL, 2, loc, 0, null);
                F(m); gF(m); rs(m); m.visitVarInsn(ILOAD, 1);
                m.visitMethodInsn(INVOKESTATIC, "zs", "apply", "([BI[B[SZ)V", false);
                m.visitLabel(end); m.visitFrame(F_FULL, 1, new Object[] { "h" }, 0, null);
                m.visitInsn(RETURN); m.visitMaxs(0, 0); m.visitEnd();
                super.visitEnd();
            }
        }, 0);
        return w.toByteArray();
    }

    static byte[] patchE(byte[] b) {
        ClassReader r = new ClassReader(b);
        ClassWriter w = new ClassWriter(r, ClassWriter.COMPUTE_MAXS);
        r.accept(new ClassVisitor(ASM9, w) {
            public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                boolean p = name.equals("P") && desc.equals("()V"), o = name.equals("O") && desc.equals("()V");
                // h(IIIII)V: OPTIONS bergulir. Nilai baris (di == 11) asli memakai indeks baris TERLIHAT (i);
                // harus indeks item (i + bt), kalau tidak label tertukar saat digulir. 2 situs setelah "di != 11".
                if (name.equals("h") && desc.equals("(IIIII)V")) return new MethodVisitor(ASM9, mv) {
                    boolean di; int left, last;
                    public void visitFieldInsn(int op, String ow, String n, String d) {
                        super.visitFieldInsn(op, ow, n, d); di = op == GETFIELD && n.equals("di"); last = 0;
                    }
                    public void visitIntInsn(int op, int v) { super.visitIntInsn(op, v); last = op == BIPUSH && di ? v : 0; }
                    public void visitJumpInsn(int op, Label l) {
                        super.visitJumpInsn(op, l); if (op == IF_ICMPNE && last == 11) left = 2; last = 0;
                    }
                    public void visitVarInsn(int op, int v) {
                        super.visitVarInsn(op, v);
                        if (left > 0 && op == ILOAD && v == 8) {
                            left--; fit++;
                            super.visitVarInsn(ALOAD, 0); super.visitFieldInsn(GETFIELD, "e", "bt", "I"); super.visitInsn(IADD);
                        }
                    }
                };
                if (!p && !o) return mv;
                return new MethodVisitor(ASM9, mv) {
                    int want, idx;   // want: offset SIPUSH terakhir yang dicari
                    void unit(int local) {   // ev[0][local]
                        super.visitVarInsn(ALOAD, 0); super.visitFieldInsn(GETFIELD, "e", "ev", "[[B");
                        super.visitInsn(ICONST_0); super.visitInsn(AALOAD); super.visitVarInsn(ILOAD, local); super.visitInsn(BALOAD);
                    }
                    public void visitIntInsn(int op, int v) { super.visitIntInsn(op, v); if (op == SIPUSH && (v == 1515 || v == 1919)) want = v; }
                    public void visitVarInsn(int op, int v) { super.visitVarInsn(op, v); if (op == ILOAD) idx = v; }
                    boolean eoSeen;
                    public void visitFieldInsn(int op, String ow, String n, String d) {
                        // tepat sebelum pembacaan eO pertama (ALOAD 0 sudah di stack)
                        if (p && op == GETFIELD && n.equals("eO") && !eoSeen) {
                            eoSeen = true; btn++;
                            unit(1);
                            super.visitVarInsn(ALOAD, 0); super.visitFieldInsn(GETFIELD, "e", "eO", "B");
                            super.visitMethodInsn(INVOKESTATIC, "zs", "button", "(II)V", false);
                        }
                        super.visitFieldInsn(op, ow, n, d);
                    }
                    public void visitInsn(int op) {
                        super.visitInsn(op);
                        if (op != BASTORE) return;
                        if (p && want == 1919) { fire++; unit(1); super.visitIntInsn(BIPUSH, 127); super.visitMethodInsn(INVOKESTATIC, "zs", "order", "(II)V", false); }
                        if (o && want == 1515) {
                            ord++; unit(3);
                            super.visitVarInsn(ALOAD, 0); super.visitFieldInsn(GETFIELD, "e", "eu", "[B");
                            super.visitIntInsn(SIPUSH, 1919); unit(3); super.visitInsn(IADD); super.visitInsn(BALOAD);
                            super.visitMethodInsn(INVOKESTATIC, "zs", "order", "(II)V", false);
                        }
                        want = 0;
                    }
                };
            }
        }, 0);
        return w.toByteArray();
    }
}

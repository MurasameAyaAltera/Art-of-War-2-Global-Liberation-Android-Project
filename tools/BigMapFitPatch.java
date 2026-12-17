// Peta Besar: zoom ke-3 "pas" (skala pecahan) yang membuat peta menyentuh batas panel (garis merah): atas-bawah untuk peta tinggi, kiri-kanan untuk peta lebar.
// Level zoom jadi: 1 (-), 2, lalu PAS (tombol + sekali lagi). Skala pas = fitN/fitD (pecahan), dipegang Bridge; e.eZ dipaksa 1 saat pas.
//
// Perubahan di class e (semua lewat Bridge, kode sisipan netral lokal/frame; ClassWriter COMPUTE_MAXS):
//  e.X()V  : fitPrep(g,h) di awal; batas panel 200/280 -> Bridge.capW()/capH() (landscape: sampai garis merah);
//            g*eZ, h*eZ -> zpan (ukuran panel, dibulatkan ke atas); (px-eT)/eZ dst -> zdiv (petak dari piksel);
//            loop gambar melangkah per SEL: lebar sel Bridge.cw, tinggi sel Bridge.rh (non-pas = eZ, hasil piksel IDENTIK dgn sebelumnya);
//            lebar run (var 6) kini dalam piksel; klip tepi kiri/kanan bingkai: literal 500 -> Bridge.bufW (bingkai kanan panel lebar
//            dulu terpotong di x=500: "frame terpotong").
//  e.e()V  : posisi kursor (eX-eV)*eZ -> zcur (tengah sel saat pas); garis silang kursor disambung sampai tepi panel (Bridge.crossExtend).
//  e.g(II)V: sentuh panel (x-eT)/eZ -> zdiv.   e.D()V: tombol zoom 1/3 -> zoomStep; (eR/eZ) -> zdiv.
//  e.<init>, e.ao(), e.aq(): setelah PUTFIELD eZ -> Bridge.zoomReset() (game baru / muat save: zoom pas mati).
// Pakai SEKALI (gagal keras bila situs tidak tepat atau sudah dipatch):
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/BigMapFitPatch.java masuk.jar keluar.jar
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class BigMapFitPatch {
    static final String BR = "javax/microedition/lcdui/Bridge";
    static final Map<String, Integer> cnt = new TreeMap<>();
    static void c(String k) { cnt.merge(k, 1, Integer::sum); }
    static boolean already;

    // aksi per kemunculan GETFIELD e.eZ di e.X()V (urut bytecode, 32 situs)
    static final String[] XACT = {
        "PAN", "PAN", "DIV", "DIV", "PAN", "PAN", "DIV", "DIV",                    // 1-8   ukuran panel + posisi gulir awal
        "DIV", "DIV", "DIV", "DIV", "DIV", "DIV", "DIV", "DIV", "DIV", "DIV", "DIV", // 9-19  petak dari piksel (baris/kolom)
        "CW",                                                                        // 20    px < x1 - lebarSel
        "ONE", "RH", "ONE", "RH",                                                   // 21-24 isi run: lebar = run (piksel), tinggi = rh
        "CW", "RH",                                                                  // 25-26 sel tunggal
        "ONE", "RH",                                                                // 27-28 flush run
        "CW", "RH",                                                                  // 29-30 langkah loop
        "KEEP", "KEEP" };                                                            // 31-32 offset kisi (eV=eW=0 saat pas)

    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipFile in = new ZipFile(args[0]); ZipOutputStream out = new ZipOutputStream(bos)) {
            for (ZipEntry en : Collections.list(in.entries())) {
                byte[] b = in.getInputStream(en).readAllBytes();
                if (en.getName().equals("e.class")) b = patch(b);
                out.putNextEntry(new ZipEntry(en.getName())); out.write(b); out.closeEntry();
            }
        }
        if (already) throw new IllegalStateException("sudah dipatch (Bridge.fitPrep ditemukan); tidak ditulis");
        String[][] want = {
            {"X.eZ", "32"}, {"X.PAN", "4"}, {"X.DIV", "15"}, {"X.cellsite", "8"}, {"X.cellins", "2"}, {"X.cap", "4"}, {"X.clip500", "2"}, {"X.iinc", "2"}, {"X.run1", "1"}, {"X.prep", "1"},
            {"e.cur", "2"}, {"e.cross", "1"}, {"g.DIV", "2"}, {"D.zoom", "1"}, {"D.DIV", "4"}, {"reset", "3"} };
        StringBuilder bad = new StringBuilder();
        for (String[] w : want) if (cnt.getOrDefault(w[0], 0) != Integer.parseInt(w[1])) bad.append(w[0]).append("=").append(cnt.getOrDefault(w[0], 0)).append("(harus ").append(w[1]).append(") ");
        if (bad.length() > 0) throw new IllegalStateException("situs tidak cocok: " + bad + "; tidak ditulis. Hitung: " + cnt);
        java.nio.file.Files.write(java.nio.file.Paths.get(args[1]), bos.toByteArray());
        System.out.println("BigMapFitPatch ok: " + cnt);
    }

    static byte[] patch(byte[] b) {
        ClassReader cr = new ClassReader(b);
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
                String m = name + desc;
                String kind = m.equals("X()V") ? "X" : m.equals("e()V") ? "e" : m.equals("g(II)V") ? "g" : m.equals("D()V") ? "D"
                        : (m.equals("<init>(La;)V") || m.equals("ao()V") || m.equals("aq()V")) ? "R" : null;
                if (kind == null) return mv;
                return new Patcher(mv, kind);
            }
        }, 0);
        return cw.toByteArray();
    }

    static class Patcher extends MethodVisitor {
        final String kind; int ez = 0;
        String pend = null;                 // aksi yang menunggu opcode berikutnya (IDIV/IMUL)
        int l1 = -1, l2 = -1, l3 = -1;      // opcode 3 instruksi terakhir (visitInsn saja); -2 = instruksi lain
        int pv1 = -1, pv2 = -1;             // untuk deteksi ILOAD 9/4 + IF_ICMPGE (loop) : indeks var instruksi var terakhir
        boolean lastIconst1 = false, rowDone = false, colDone = false;
        Patcher(MethodVisitor mv, String kind) { super(Opcodes.ASM9, mv); this.kind = kind; }

        void rec(int op) { l3 = l2; l2 = l1; l1 = op; }
        void chk() { if (pend != null) throw new IllegalStateException("situs " + kind + ": instruksi tak terduga setelah GETFIELD eZ (menunggu " + pend + ")"); }
        void call(String n, String d) { super.visitMethodInsn(Opcodes.INVOKESTATIC, BR, n, d, false); }
        void getE(String f, String d) { super.visitVarInsn(Opcodes.ALOAD, 0); super.visitFieldInsn(Opcodes.GETFIELD, "e", f, d); }

        @Override public void visitCode() {
            super.visitCode();
            if (kind.equals("X")) {   // Bridge.fitPrep(i.g, i.h)
                getE("i", "Lh;"); super.visitFieldInsn(Opcodes.GETFIELD, "h", "g", "B");
                getE("i", "Lh;"); super.visitFieldInsn(Opcodes.GETFIELD, "h", "h", "B");
                call("fitPrep", "(II)V"); c("X.prep");
            }
        }

        @Override public void visitFieldInsn(int op, String o, String n, String d) {
            if (pend != null) chk();
            boolean isEZ = o.equals("e") && n.equals("eZ") && d.equals("I");
            if (isEZ && op == Opcodes.GETFIELD) {
                ez++;
                if (kind.equals("X")) {
                    c("X.eZ");
                    if (ez > XACT.length) throw new IllegalStateException("terlalu banyak eZ di X()");
                    String a = XACT[ez - 1];
                    switch (a) {
                        case "KEEP": super.visitFieldInsn(op, o, n, d); break;
                        case "PAN": case "DIV": super.visitFieldInsn(op, o, n, d); pend = a; break;
                        case "CW": super.visitInsn(Opcodes.POP); super.visitFieldInsn(Opcodes.GETSTATIC, BR, "cw", "I"); c("X.cellsite"); break;
                        case "RH": super.visitInsn(Opcodes.POP); super.visitFieldInsn(Opcodes.GETSTATIC, BR, "rh", "I"); c("X.cellsite"); break;
                        case "ONE": super.visitInsn(Opcodes.POP); super.visitInsn(Opcodes.ICONST_1); break;
                        default: throw new IllegalStateException(a);
                    }
                } else if (kind.equals("e")) { super.visitFieldInsn(op, o, n, d); pend = "CUR"; }
                else if (kind.equals("g") || kind.equals("D")) { super.visitFieldInsn(op, o, n, d); pend = "DIV"; }
                else super.visitFieldInsn(op, o, n, d);
                rec(-2); lastIconst1 = false; return;
            }
            super.visitFieldInsn(op, o, n, d);
            if (isEZ && op == Opcodes.PUTFIELD && kind.equals("R")) { call("zoomReset", "()V"); c("reset"); }
            if (o.equals(BR) && n.equals("fitPrep")) already = true;
            rec(-2); lastIconst1 = false;
        }

        @Override public void visitInsn(int op) {
            if (pend != null) {
                String p = pend; pend = null;
                if (p.equals("DIV") && op == Opcodes.IDIV) { call("zdiv", "(II)I"); c(kind + ".DIV"); rec(-2); lastIconst1 = false; return; }
                if (p.equals("PAN") && op == Opcodes.IMUL) { call("zpan", "(II)I"); c("X.PAN"); rec(-2); lastIconst1 = false; return; }
                if (p.equals("CUR") && op == Opcodes.IMUL) { call("zcur", "(II)I"); c("e.cur"); rec(-2); lastIconst1 = false; return; }
                throw new IllegalStateException("situs " + kind + ": setelah GETFIELD eZ diharapkan " + p + " tetapi opcode " + op);
            }
            // D(): tombol zoom: ... GETFIELD a.fZ ; ICONST_1 ; IADD ; ICONST_2 ; IDIV ; PUTFIELD e.eZ  -> setelah IDIV: Bridge.zoomStep(abs, eZ, g, h)
            if (kind.equals("D") && op == Opcodes.IDIV && l1 == Opcodes.ICONST_2 && l2 == Opcodes.IADD && l3 == Opcodes.ICONST_1) {
                super.visitInsn(op);
                getE("eZ", "I");
                getE("i", "Lh;"); super.visitFieldInsn(Opcodes.GETFIELD, "h", "g", "B");
                getE("i", "Lh;"); super.visitFieldInsn(Opcodes.GETFIELD, "h", "h", "B");
                call("zoomStep", "(IIII)I"); c("D.zoom");
                rec(-2); lastIconst1 = false; return;
            }
            super.visitInsn(op);
            rec(op);
            lastIconst1 = op == Opcodes.ICONST_1;
        }

        @Override public void visitVarInsn(int op, int v) {
            if (pend != null) chk();
            if (kind.equals("X") && op == Opcodes.ISTORE && v == 6 && lastIconst1) {   // run = 1  ->  run = lebar sel (piksel)
                super.visitInsn(Opcodes.POP);
                super.visitFieldInsn(Opcodes.GETSTATIC, BR, "cw", "I");
                super.visitVarInsn(op, v); c("X.run1");
                pv2 = pv1; pv1 = v; rec(-2); lastIconst1 = false; return;
            }
            super.visitVarInsn(op, v);
            pv2 = pv1; pv1 = (op == Opcodes.ILOAD ? v : -1); rec(-2); lastIconst1 = false;
        }

        @Override public void visitIincInsn(int v, int inc) {
            if (pend != null) chk();
            if (kind.equals("X") && v == 6 && inc == 1) {                                // run++ -> run += lebar sel
                super.visitVarInsn(Opcodes.ILOAD, 6);
                super.visitFieldInsn(Opcodes.GETSTATIC, BR, "cw", "I");
                super.visitInsn(Opcodes.IADD);
                super.visitVarInsn(Opcodes.ISTORE, 6); c("X.iinc");
            } else super.visitIincInsn(v, inc);
            rec(-2); lastIconst1 = false;
        }

        @Override public void visitIntInsn(int op, int a) {
            if (pend != null) chk();
            if (kind.equals("X") && op == Opcodes.SIPUSH && a == 200) { call("capW", "()I"); c("X.cap"); }
            else if (kind.equals("X") && op == Opcodes.SIPUSH && a == 280) { call("capH", "()I"); c("X.cap"); }
            else if (kind.equals("X") && op == Opcodes.SIPUSH && a == 500) { super.visitFieldInsn(Opcodes.GETSTATIC, BR, "bufW", "I"); c("X.clip500"); }
            else super.visitIntInsn(op, a);
            rec(-2); lastIconst1 = false;
        }

        @Override public void visitJumpInsn(int op, Label l) {
            if (pend != null) chk();
            super.visitJumpInsn(op, l);
            // loop gambar: ILOAD 9 ; ILOAD 4 ; IF_ICMPGE (baris)   dan   ILOAD 10 ; ILOAD 2 ; IF_ICMPGE (kolom) : hitung tinggi/lebar sel
            if (kind.equals("X") && op == Opcodes.IF_ICMPGE) {
                if (!rowDone && pv2 == 9 && pv1 == 4) {          // hanya loop gambar pertama (loop kisi sesudahnya memakai variabel yang sama)
                    rowDone = true;
                    super.visitVarInsn(Opcodes.ILOAD, 9); getE("eU", "I"); super.visitInsn(Opcodes.ISUB); getE("eZ", "I"); call("cellH", "(II)V"); c("X.cellins");
                } else if (!colDone && pv2 == 10 && pv1 == 2) {
                    colDone = true;
                    super.visitVarInsn(Opcodes.ILOAD, 10); getE("eT", "I"); super.visitInsn(Opcodes.ISUB); getE("eZ", "I"); call("cellW", "(II)V"); c("X.cellins");
                }
            }
            pv1 = pv2 = -1; rec(-2); lastIconst1 = false;
        }

        @Override public void visitMethodInsn(int op, String o, String n, String d, boolean itf) {
            if (pend != null) chk();
            if (o.equals(BR) && n.equals("fitPrep")) already = true;
            super.visitMethodInsn(op, o, n, d, itf);
            if (kind.equals("e") && op == Opcodes.INVOKEVIRTUAL && o.equals("e") && n.equals("a") && d.equals("(III)V")) {   // sprite kursor 2032 baru digambar: sambung garis silang
                getE("aJ", "[Ljavax/microedition/lcdui/Graphics;"); getE("aK", "B"); super.visitInsn(Opcodes.AALOAD);
                getE("eT", "I"); getE("eX", "I"); getE("eV", "I"); super.visitInsn(Opcodes.ISUB); getE("eZ", "I"); call("zcur", "(II)I"); super.visitInsn(Opcodes.IADD); super.visitIntInsn(Opcodes.SIPUSH, 200); super.visitInsn(Opcodes.ISUB);
                getE("eU", "I"); getE("eY", "I"); getE("eW", "I"); super.visitInsn(Opcodes.ISUB); getE("eZ", "I"); call("zcur", "(II)I"); super.visitInsn(Opcodes.IADD); super.visitIntInsn(Opcodes.SIPUSH, 200); super.visitInsn(Opcodes.ISUB);
                getE("eT", "I"); getE("eU", "I"); getE("eR", "I"); getE("eS", "I"); getE("eP", "I"); getE("eQ", "I");
                call("crossExtend", "(Ljavax/microedition/lcdui/Graphics;IIIIIIII)V"); c("e.cross");
            }
            rec(-2); lastIconst1 = false;
        }
        @Override public void visitLabel(Label l) { super.visitLabel(l); rec(-2); lastIconst1 = false; pv1 = pv2 = -1; }
        @Override public void visitLdcInsn(Object v) { if (pend != null) chk(); super.visitLdcInsn(v); rec(-2); lastIconst1 = false; }
        @Override public void visitTypeInsn(int op, String t) { if (pend != null) chk(); super.visitTypeInsn(op, t); rec(-2); lastIconst1 = false; }
    }
}

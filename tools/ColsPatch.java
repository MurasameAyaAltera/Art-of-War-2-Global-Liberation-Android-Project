// Tahap 2 (landscape): viewport dinamis LEBAR. Mengganti literal kolom peta dengan GETSTATIC ke Bridge
// (mapCols, colsPlus1..3, bufW). Pola sama dengan RowsPatch: GETSTATIC mendorong int seperti bipush/sipush,
// sehingga StackMapTable tetap valid.
//
// Pakai: java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/ColsPatch.java masuk.jar keluar.jar
//
// Dua jenis situs:
//  1) Situs berindeks (kelas|metode|indeks, nilai diharapkan) - indeks = tools/Dump.java.
//  2) Pola "GETFIELD h.i ; bipush 8" (batas kanan area terlihat = h.i + 8): SEMUA diganti mapCols.
// Bila ada situs yang tidak cocok / tidak ditemukan, patch GAGAL.
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class ColsPatch {
    static final String BRIDGE = "javax/microedition/lcdui/Bridge";
    static final int MIN_PATTERN_SITES = 32;

    static final class Site {
        final String cls, method; final int idx, expect; final String field;
        Site(String cls, String method, int idx, int expect, String field) {
            this.cls = cls; this.method = method; this.idx = idx; this.expect = expect; this.field = field;
        }
        String key() { return cls + "|" + method + "|" + idx; }
    }

    static final List<Site> SITES = Arrays.asList(
        // --- scroll peta horizontal: cache e.eD = a.ey [rows+2][cols+3] ---
        new Site("e", "u()V", 30, 10, "colsPlus2"),      // kolom terakhir cache (indeks), geser kiri
        new Site("e", "v()V", 77, 10, "colsPlus2"),      // loop geser kanan: i < cols+2
        new Site("e", "v()V", 111, 10, "colsPlus2"),     // kolom baru di ujung kanan
        new Site("e", "w()V", 33, 11, "colsPlus3"),
        new Site("e", "w()V", 60, 11, "colsPlus3"),
        new Site("e", "x()V", 81, 11, "colsPlus3"),
        new Site("e", "x()V", 109, 11, "colsPlus3"),
        new Site("e", "c(II)V", 4, 10, "colsPlus2"),
        new Site("e", "c(II)V", 9, 11, "colsPlus3"),
        new Site("e", "c(II)V", 41, 11, "colsPlus3"),
        new Site("e", "c(II)V", 144, 11, "colsPlus3"),
        // --- kelas h: h.P short[rows+2][cols+2] dan loop pembersihnya ---
        new Site("h", "<init>(La;)V", 22, 10, "colsPlus2"),
        new Site("h", "c()V", 5, 10, "colsPlus2"),
        new Site("h", "a()V", 170, 10, "colsPlus2"),     // pembersih h.P
        new Site("h", "a()V", 237, 11, "colsPlus3"),     // pembersih h.L (= a.ey)
        // --- kelas a: cache a.ey [rows+2][cols+3], buffer dunia (cols+1)*30 lebar ---
        new Site("a", "<init>(Laow2;)V", 88, 11, "colsPlus3"),
        new Site("a", "h()V", 24, 270, "bufW"),
        new Site("a", "run()V", 27, 270, "bufW"),
        new Site("a", "run()V", 50, 270, "bufW")
    );

    public static void main(String[] args) throws Exception {
        if (args.length != 2) { System.err.println("pakai: ColsPatch masuk.jar keluar.jar"); System.exit(2); }
        Map<String, Site> bySite = new HashMap<>();
        for (Site s : SITES) bySite.put(s.key(), s);
        Set<String> applied = new HashSet<>();
        int[] pattern = new int[1];
        Set<String> patClasses = new HashSet<>(Arrays.asList("a", "e", "h"));

        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] data = in.readAllBytes();
                String name = e.getName();
                if (name.endsWith(".class") && !name.contains("/")) {
                    String cls = name.substring(0, name.length() - 6);
                    if (patClasses.contains(cls)) {
                        ClassReader cr = new ClassReader(data);
                        ClassWriter cw = new ClassWriter(cr, 0);
                        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                            public MethodVisitor visitMethod(int acc, String mname, String desc, String sig, String[] ex) {
                                MethodVisitor base = super.visitMethod(acc, mname, desc, sig, ex);
                                String mkey = mname + desc;
                                return new MethodVisitor(Opcodes.ASM9, base) {
                                    int idx = 0;
                                    boolean prevHi = false;   // instruksi sebelumnya = GETFIELD h.i B
                                    private boolean hit(int op, int val) {
                                        int i = idx++;
                                        boolean ph = prevHi; prevHi = false;
                                        Site s = bySite.get(cls + "|" + mkey + "|" + i);
                                        if (s != null) {
                                            if (s.expect != val || (op != Opcodes.BIPUSH && op != Opcodes.SIPUSH))
                                                throw new IllegalStateException("situs " + s.key() + " tidak cocok: op=" + op + " val=" + val + " harapan=" + s.expect);
                                            applied.add(s.key());
                                            super.visitFieldInsn(Opcodes.GETSTATIC, BRIDGE, s.field, "I");
                                            return true;
                                        }
                                        if (ph && op == Opcodes.BIPUSH && val == 8) {
                                            pattern[0]++;
                                            super.visitFieldInsn(Opcodes.GETSTATIC, BRIDGE, "mapCols", "I");
                                            return true;
                                        }
                                        return false;
                                    }
                                    public void visitInsn(int op) { idx++; prevHi = false; super.visitInsn(op); }
                                    public void visitIntInsn(int op, int v) {
                                        if (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH) { if (hit(op, v)) return; }
                                        else { idx++; prevHi = false; }
                                        super.visitIntInsn(op, v);
                                    }
                                    public void visitVarInsn(int op, int v) { idx++; prevHi = false; super.visitVarInsn(op, v); }
                                    public void visitTypeInsn(int op, String t) { idx++; prevHi = false; super.visitTypeInsn(op, t); }
                                    public void visitFieldInsn(int op, String o, String n, String d) {
                                        Site s = bySite.get(cls + "|" + mkey + "|" + idx++);
                                        if (s != null && op == Opcodes.GETSTATIC && o.equals(BRIDGE) && n.equals(s.field)) applied.add(s.key());
                                        prevHi = (op == Opcodes.GETFIELD && o.equals("h") && n.equals("i") && d.equals("B"));
                                        super.visitFieldInsn(op, o, n, d);
                                    }
                                    public void visitMethodInsn(int op, String o, String n, String d, boolean itf) { idx++; prevHi = false; super.visitMethodInsn(op, o, n, d, itf); }
                                    public void visitLdcInsn(Object v) { idx++; prevHi = false; super.visitLdcInsn(v); }
                                    public void visitJumpInsn(int op, Label l) { idx++; prevHi = false; super.visitJumpInsn(op, l); }
                                    public void visitIincInsn(int v, int i) { idx++; prevHi = false; super.visitIincInsn(v, i); }
                                    public void visitMultiANewArrayInsn(String d, int n) { idx++; prevHi = false; super.visitMultiANewArrayInsn(d, n); }
                                    public void visitTableSwitchInsn(int lo, int hi, Label d, Label... l) { idx++; prevHi = false; super.visitTableSwitchInsn(lo, hi, d, l); }
                                    public void visitLookupSwitchInsn(Label d, int[] k, Label[] l) { idx++; prevHi = false; super.visitLookupSwitchInsn(d, k, l); }
                                };
                            }
                        }, 0);
                        data = cw.toByteArray();
                    }
                }
                out.putNextEntry(new ZipEntry(name));
                out.write(data);
                out.closeEntry();
            }
        }
        List<String> missing = new ArrayList<>();
        for (Site s : SITES) if (!applied.contains(s.key())) missing.add(s.key());
        if (!missing.isEmpty()) throw new IllegalStateException("situs tidak ditemukan: " + missing);
        if (pattern[0] < MIN_PATTERN_SITES && pattern[0] != 0) throw new IllegalStateException("situs pola h.i+8 hanya " + pattern[0]);
        System.out.println("ok: " + applied.size() + " situs berindeks + " + pattern[0] + " situs pola h.i+8 -> " + args[1]);
    }
}

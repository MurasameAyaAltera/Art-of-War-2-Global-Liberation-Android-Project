// Tahap 3: viewport dinamis. Mengganti literal yang terkait jumlah baris peta dengan GETSTATIC ke
// javax/microedition/lcdui/Bridge. GETSTATIC mendorong int seperti bipush/sipush, jadi StackMapTable
// tetap valid dan frame tidak perlu dihitung ulang.
//
// Pemakaian (ASM bawaan JDK):
//   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED tools/RowsPatch.java masuk.jar keluar.jar
//
// Setiap situs dicocokkan dengan: kelas, metode+deskriptor, indeks instruksi (sama dengan tools/Dump.java),
// dan nilai literal yang diharapkan. Bila tidak cocok, patch GAGAL (tidak diam-diam).
import jdk.internal.org.objectweb.asm.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class RowsPatch {
    static final String BRIDGE = "javax/microedition/lcdui/Bridge";

    /** Satu situs patch. */
    static final class Site {
        final String cls, method; final int idx, expect; final String field;
        Site(String cls, String method, int idx, int expect, String field) {
            this.cls = cls; this.method = method; this.idx = idx; this.expect = expect; this.field = field;
        }
        String key() { return cls + "|" + method + "|" + idx; }
    }

    // Situs terverifikasi (lihat HANDOVER_STATE.MD bagian 4). Format: kelas, metode+desc, indeks, nilai, field Bridge.
    static final List<Site> SITES = Arrays.asList(
        // --- scroll peta: batas loop (e.u/v/w/x, e.c(II)) ---
        new Site("e", "u()V", 37, 18, "rowsPlus2"),
        new Site("e", "u()V", 60, 18, "rowsPlus2"),
        new Site("e", "v()V", 8, 18, "rowsPlus2"),
        new Site("e", "v()V", 39, 18, "rowsPlus2"),
        new Site("e", "v()V", 82, 18, "rowsPlus2"),   // geser cache e.eD ke kanan
        new Site("e", "v()V", 105, 18, "rowsPlus2"),
        new Site("e", "w()V", 35, 17, "rowsPlus1"),
        new Site("e", "w()V", 102, 18, "rowsPlus2"),
        new Site("e", "x()V", 86, 17, "rowsPlus1"),
        new Site("e", "x()V", 113, 17, "rowsPlus1"),
        new Site("e", "c(II)V", 19, 17, "rowsPlus1"),
        new Site("e", "c(II)V", 24, 18, "rowsPlus2"),
        new Site("e", "c(II)V", 46, 18, "rowsPlus2"),
        new Site("e", "c(II)V", 152, 18, "rowsPlus2"),   // PENYEBAB MACET 2: efek baris >=18 dibebaskan tapi masih tertaut di e.eD -> list melingkar
        // --- HUD bawah: id 134 & 144 (y = 320 -> viewH). #38/#40 (320/290) SENGAJA tidak diubah (perhitungan % 20). ---
        new Site("e", "a(Z)V", 123, 320, "viewH"),
        new Site("e", "a(Z)V", 137, 320, "viewH"),
        // --- layar dalam game (pause/info/peta besar) dipusatkan pada viewport penuh ---
        new Site("e", "a(Z)V", 150, 160, "midY"),
        new Site("e", "f()V", 106, 160, "midY"),
        new Site("e", "f()V", 123, 160, "midY"),
        new Site("e", "f()V", 135, 160, "midY"),
        new Site("e", "f()V", 151, 160, "midY"),
        new Site("e", "f()V", 163, 160, "midY"),
        new Site("e", "f()V", 175, 160, "midY"),
        new Site("e", "f()V", 206, 160, "midY"),
        new Site("e", "f()V", 251, 160, "midY"),
        new Site("e", "f()V", 258, 320, "viewH"),
        new Site("e", "X()V", 197, 320, "viewH"),
        // zona softkey pada sentuhan bawaan (Peta Besar): y >= 305 -> viewH-15
        new Site("e", "g(II)V", 16, 305, "softY"),
        new Site("e", "g(II)V", 27, 305, "softY"),
        new Site("e", "g(II)V", 46, 305, "softY"),
        new Site("e", "g(II)V", 227, 305, "softY"),
        new Site("e", "g(II)V", 520, 305, "softY"),
        // --- jumlah baris terlihat default (h.p, byte) ---
        new Site("e", "d(II)V", 200, 16, "mapRows"),
        new Site("e", "d(II)V", 214, 16, "mapRows"),  // batas bawah kamera: tinggi peta - baris terlihat
        // --- klip buffer dunia: b(IIIII) setClip(0,0,500,500) -> tinggi = bufH (500 = batas lama, HUD bawah terpotong di 26 baris) ---
        // e()/X()/m() SENGAJA tidak diubah: layar Pause/Peta Besar (lihat handover).
        new Site("e", "b(IIIII)V", 605, 500, "bufH"),
        // --- kelas h: default h.p, alokasi h.P short[rows+2][10], loop pembersih h.P ---
        new Site("h", "<init>(La;)V", 3, 16, "mapRows"),
        new Site("h", "<init>(La;)V", 21, 18, "rowsPlus2"),
        new Site("h", "a()V", 177, 18, "rowsPlus2"),
        new Site("h", "c()V", 12, 18, "rowsPlus2"),   // PENYEBAB MACET: h.P tak dikosongkan penuh -> linked list objek (h.O) melingkar
        new Site("h", "a()V", 244, 18, "rowsPlus2"),   // h.L == a.ey (cache rows+2): loop pembersih harus mencakup seluruh cache
        // --- kelas a: cache a.ey [rows+2][11], buffer dunia 270x340 ---
        new Site("a", "<init>(Laow2;)V", 87, 18, "rowsPlus2"),
        new Site("a", "h()V", 25, 340, "bufH"),
        new Site("a", "run()V", 28, 340, "bufH"),
        new Site("a", "run()V", 51, 340, "bufH")
    );

    /** Hitung instruksi seperti tools/Dump.java agar indeks cocok. */
    static boolean isInsn(int kind) { return true; }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) { System.err.println("pakai: RowsPatch masuk.jar keluar.jar"); System.exit(2); }
        Map<String, Site> bySite = new HashMap<>();
        for (Site s : SITES) bySite.put(s.key(), s);
        Set<String> applied = new HashSet<>();

        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
             ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] data = in.readAllBytes();
                String name = e.getName();
                if (name.endsWith(".class") && !name.contains("/")) {
                    String cls = name.substring(0, name.length() - 6);
                    boolean any = false;
                    for (Site s : SITES) if (s.cls.equals(cls)) { any = true; break; }
                    if (any) {
                        ClassReader cr = new ClassReader(data);
                        ClassWriter cw = new ClassWriter(cr, 0);   // tanpa COMPUTE_FRAMES: frame lama tetap dipakai
                        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                            public MethodVisitor visitMethod(int acc, String mname, String desc, String sig, String[] ex) {
                                MethodVisitor base = super.visitMethod(acc, mname, desc, sig, ex);
                                String mkey = mname + desc;
                                return new MethodVisitor(Opcodes.ASM9, base) {
                                    int idx = 0;
                                    // nomor instruksi: harus sama dengan Dump.java (setiap visitXxxInsn menambah 1)
                                    private boolean hit(int op, int val) {
                                        int i = idx++;
                                        Site s = bySite.get(cls + "|" + mkey + "|" + i);
                                        if (s == null) return false;
                                        if (s.expect != val || (op != Opcodes.BIPUSH && op != Opcodes.SIPUSH))
                                            throw new IllegalStateException("situs " + s.key() + " tidak cocok: op=" + op + " val=" + val + " harapan=" + s.expect);
                                        applied.add(s.key());
                                        super.visitFieldInsn(Opcodes.GETSTATIC, BRIDGE, s.field, "I");
                                        return true;
                                    }
                                    public void visitInsn(int op) { idx++; super.visitInsn(op); }
                                    public void visitIntInsn(int op, int v) {
                                        if (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH) { if (hit(op, v)) return; }
                                        else idx++;
                                        super.visitIntInsn(op, v);
                                    }
                                    public void visitVarInsn(int op, int v) { idx++; super.visitVarInsn(op, v); }
                                    public void visitTypeInsn(int op, String t) { idx++; super.visitTypeInsn(op, t); }
                                    public void visitFieldInsn(int op, String o, String n, String d) {
                                        Site s = bySite.get(cls + "|" + mkey + "|" + idx++);   // jar yang sudah dipatch: situs lama dianggap selesai
                                        if (s != null && op == Opcodes.GETSTATIC && o.equals(BRIDGE) && n.equals(s.field)) applied.add(s.key());
                                        super.visitFieldInsn(op, o, n, d);
                                    }
                                    public void visitMethodInsn(int op, String o, String n, String d, boolean itf) { idx++; super.visitMethodInsn(op, o, n, d, itf); }
                                    public void visitLdcInsn(Object v) { idx++; super.visitLdcInsn(v); }
                                    public void visitJumpInsn(int op, Label l) { idx++; super.visitJumpInsn(op, l); }
                                    public void visitIincInsn(int v, int i) { idx++; super.visitIincInsn(v, i); }
                                    public void visitMultiANewArrayInsn(String d, int n) { idx++; super.visitMultiANewArrayInsn(d, n); }
                                    public void visitTableSwitchInsn(int lo, int hi, Label d, Label... l) { idx++; super.visitTableSwitchInsn(lo, hi, d, l); }
                                    public void visitLookupSwitchInsn(Label d, int[] k, Label[] l) { idx++; super.visitLookupSwitchInsn(d, k, l); }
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
        System.out.println("ok: " + applied.size() + " situs diterapkan -> " + args[1]);
    }
}

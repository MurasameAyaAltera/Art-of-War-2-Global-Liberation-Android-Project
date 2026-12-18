import java.io.*; import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*; import jdk.internal.org.objectweb.asm.tree.analysis.*;
/**
 * BAGIAN 86 Tahap 4b: limit bangunan & pasukan 50 -> 100 per tim (id 1..200).
 * Pakai (SEKALI, di atas jar s4a):
 *   java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *        --add-exports java.base/jdk.internal.org.objectweb.asm.tree.analysis=ALL-UNNAMED repo/tools/Tahap4bLimit.java \
 *        tools/AoW2_GL_classes_s4a.jar tools/AoW2_GL_classes_s4b.jar t4b_toolkit/t4b_sites.txt [--dry]
 * Tahap A: situs konstanta (t4b_sites.txt, dibuat gen_spec.py): "kelas<TAB>metode+desc<TAB>indeks<TAB>lama<TAB>baru".
 *   Indeks = nomor instruksi opcode pada penomoran parse.py (label/frame/baris tidak dihitung) pada jar s4a.
 *   Semua node dikumpulkan SEBELUM edit apa pun, sehingga indeks tidak bergeser. Teks lama dicek; ada yang beda -> gagal keras.
 * Tahap B: celah T3 -- h.eh dan h.ei (byte[400], antrean hit/damage) menyimpan ID: -> short[400], I2B dibuang,
 *   BALOAD/BASTORE -> SALOAD/SASTORE, penyimpan save (e.a/b([Z[B[S[IIIII)V) diberi SWAP (baris pindah ke slot [S).
 */
public class Tahap4bLimit implements Opcodes {
  static final int EXPECT_SITES = 298, EXPECT_EHEI_GET = 47, EXPECT_I2B = 2, EXPECT_SWAP = 8, EXPECT_ALLOC = 2;
  static final Set<String> EHEI = Set.of("h.eh", "h.ei");
  static final Set<String> SAVE = Set.of("e.a([Z[B[S[IIIII)V", "e.b([Z[B[S[IIIII)V");
  static String txt(AbstractInsnNode n) { return n instanceof IntInsnNode i ? (n.getOpcode()==BIPUSH?"BIPUSH ":n.getOpcode()==SIPUSH?"SIPUSH ":"?? ")+i.operand : "?"+n.getOpcode(); }
  static IntInsnNode mk(String t) { String[] p = t.split(" "); return new IntInsnNode(p[0].equals("BIPUSH")?BIPUSH:SIPUSH, Integer.parseInt(p[1])); }
  static void fail(String s) { System.err.println("GAGAL: " + s); System.exit(2); }

  public static void main(String[] a) throws Exception {
    boolean dry = a.length > 3;
    ZipFile z = new ZipFile(a[0]);
    Map<String, ClassNode> cls = new LinkedHashMap<>();
    for (ZipEntry e : Collections.list(z.entries())) if (e.getName().endsWith(".class") && !e.getName().startsWith("crk/")) {
      ClassNode c = new ClassNode(); new ClassReader(z.getInputStream(e)).accept(c, 0); cls.put(c.name, c); }
    // ---- Tahap A: kumpulkan node target (sebelum edit) ----
    Map<String, List<AbstractInsnNode>> ops = new HashMap<>(); Map<String, Integer> tcb = new HashMap<>(); Map<AbstractInsnNode, MethodNode> own = new IdentityHashMap<>();
    for (ClassNode c : cls.values()) for (MethodNode m : c.methods) {
      List<AbstractInsnNode> l = new ArrayList<>(); for (AbstractInsnNode n : m.instructions) if (n.getOpcode() >= 0) { l.add(n); own.put(n, m); }
      ops.put(c.name + "." + m.name + m.desc, l); tcb.put(c.name + "." + m.name + m.desc, m.tryCatchBlocks.size()); }
    List<Object[]> todo = new ArrayList<>(); int bad = 0;
    for (String ln : java.nio.file.Files.readAllLines(java.nio.file.Path.of(a[2]))) {
      if (ln.isBlank()) continue; String[] f = ln.split("\t"); String key = f[0] + "." + f[1];
      List<AbstractInsnNode> l = ops.get(key); if (l == null) { System.err.println("metode tak ada: " + key); bad++; continue; }
      int idx = Integer.parseInt(f[2]) - tcb.get(key);   // parse.py ikut menghitung baris TRYCATCHBLOCK
      if (idx < 0 || idx >= l.size()) { System.err.println("indeks di luar: " + ln); bad++; continue; }
      AbstractInsnNode n = l.get(idx);
      if (!txt(n).equals(f[3])) { System.err.println("TEKS BEDA " + key + "#" + f[2] + " ada '" + txt(n) + "' harap '" + f[3] + "'"); bad++; continue; }
      todo.add(new Object[]{c(cls, f[0]), n, f[4], key + "#" + f[2] + " " + f[3] + " -> " + f[4]});
    }
    if (bad > 0) fail(bad + " situs bermasalah"); if (todo.size() != EXPECT_SITES) fail("situs " + todo.size() + " != " + EXPECT_SITES);
    // ---- Tahap B: analisis eh/ei (pada s4a, sebelum edit) ----
    int get = 0, i2b = 0, swp = 0, alloc = 0; List<Runnable> actions = new ArrayList<>();
    for (ClassNode c : cls.values()) {
      for (FieldNode f : c.fields) if (EHEI.contains(c.name + "." + f.name)) { if (!f.desc.equals("[B")) fail("desc " + f.name); actions.add(() -> f.desc = "[S"); }
      for (MethodNode m : c.methods) { if (m.instructions.size() == 0) continue;
        boolean has = false; for (AbstractInsnNode n : m.instructions) if (n instanceof FieldInsnNode fi && EHEI.contains(fi.owner + "." + fi.name)) has = true;
        if (!has) continue;
        Frame<SourceValue>[] fr = new Analyzer<>(new SourceInterpreter()).analyze(c.name, m); AbstractInsnNode[] ins = m.instructions.toArray();
        Set<AbstractInsnNode> refs = new HashSet<>();
        for (AbstractInsnNode n : ins) if (n instanceof FieldInsnNode fi && EHEI.contains(fi.owner + "." + fi.name)) {
          refs.add(n); get++; actions.add(() -> fi.desc = "[S");
          if (n.getOpcode() == PUTFIELD) { AbstractInsnNode p = n.getPrevious(); while (p.getOpcode() < 0) p = p.getPrevious();
            if (p instanceof IntInsnNode ii && p.getOpcode() == NEWARRAY && ii.operand == T_BYTE) { alloc++; actions.add(() -> ii.operand = T_SHORT); } else fail("alokasi eh/ei bukan NEWARRAY byte " + c.name + "." + m.name); } }
        for (int i = 0; i < ins.length; i++) { AbstractInsnNode in = ins[i]; int op = in.getOpcode(); Frame<SourceValue> f = fr[i]; if (f == null) continue; int sz = f.getStackSize();
          if (op == BALOAD || op == BASTORE) { SourceValue arr = f.getStack(op == BALOAD ? sz - 2 : sz - 3); boolean all = !arr.insns.isEmpty(), any = false;
            for (AbstractInsnNode s : arr.insns) { if (refs.contains(s)) any = true; else all = false; }
            if (any && !all) fail("sumber array campur " + c.name + "." + m.name + "#" + i);
            if (any) { final AbstractInsnNode fin = in, fm = in; actions.add(() -> m.instructions.set(fin, new InsnNode(op == BALOAD ? SALOAD : SASTORE)));
              if (op == BASTORE) { SourceValue val = f.getStack(sz - 1); for (AbstractInsnNode s : val.insns) if (s.getOpcode() == I2B) { i2b++; actions.add(() -> m.instructions.remove(s)); } } } }
          else if (in instanceof MethodInsnNode mi && SAVE.contains(mi.owner + "." + mi.name + mi.desc)) {
            int top = sz - Type.getArgumentTypes(mi.desc).length; SourceValue b = f.getStack(top + 1); boolean any = false;
            for (AbstractInsnNode s : b.insns) if (refs.contains(s)) any = true;
            if (any) { // cari ACONST_NULL ([S) tepat sesudah array
              AbstractInsnNode p = null; for (int j = i - 1; j >= 0; j--) if (fr[j] != null && ins[j].getOpcode() == ACONST_NULL && fr[j].getStackSize() == top + 2) { p = ins[j]; break; }
              if (p == null) fail("slot [S tak ketemu " + c.name + "." + m.name); final AbstractInsnNode pp = p; swp++; actions.add(() -> m.instructions.insert(pp, new InsnNode(SWAP))); } }
        } } }
    System.out.println("Tahap A situs=" + todo.size() + " | Tahap B field-ref=" + get + " alokasi=" + alloc + " I2B=" + i2b + " SWAP=" + swp);
    if (get != EXPECT_EHEI_GET || alloc != EXPECT_ALLOC || i2b != EXPECT_I2B || swp != EXPECT_SWAP) fail("jumlah Tahap B tak sesuai harapan (" + EXPECT_EHEI_GET + "/" + EXPECT_ALLOC + "/" + EXPECT_I2B + "/" + EXPECT_SWAP + ")");
    // ---- Tahap C: rentang id per tim ada di DATA (a.bZ via h.r/h.s): s[10]+it = id awal {1,51,1,51}, s[11]+it = id akhir {50,100,50,100} ----
    ClassNode hc = c(cls, "h"); MethodNode hinit = null, hd = null;
    for (MethodNode m : hc.methods) { if (m.name.equals("<init>") && m.desc.equals("(La;)V")) hinit = m; if (m.name.equals("d") && m.desc.equals("()V")) hd = m; }
    FieldInsnNode putS = null; for (AbstractInsnNode n : hinit.instructions) if (n instanceof FieldInsnNode fi && fi.getOpcode() == PUTFIELD && fi.owner.equals("h") && fi.name.equals("s")) putS = fi;
    if (putS == null) fail("PUTFIELD h.s tak ada");
    AbstractInsnNode rd = ops.get("h.d()V").get(76 - tcb.get("h.d()V"));   // BALOAD pembaca r[s[11]+it] (indeks parse.py di s4a)
    if (rd.getOpcode() != BALOAD || !(rd.getNext() != null)) fail("h.d()V#76 bukan BALOAD");
    { AbstractInsnNode q = ops.get("h.d()V").get(77 - tcb.get("h.d()V")); if (q.getOpcode() != IF_ICMPGT) fail("h.d()V#77 bukan IF_ICMPGT"); }
    final FieldInsnNode fPutS = putS; final MethodNode fHinit = hinit, fHd = hd; final AbstractInsnNode fRd = rd;
    actions.add(() -> { InsnList il = new InsnList(); int[][] st = {{10, 1, 101, 0}, {10, 3, 101, 0}, {11, 1, 200, 1}, {11, 3, 200, 1}};
      for (int[] t : st) { il.add(new VarInsnNode(ALOAD, 0)); il.add(new FieldInsnNode(GETFIELD, "h", "r", "[B")); il.add(new VarInsnNode(ALOAD, 0)); il.add(new FieldInsnNode(GETFIELD, "h", "s", "[S"));
        il.add(new IntInsnNode(BIPUSH, t[0])); il.add(new InsnNode(SALOAD)); il.add(new InsnNode(ICONST_1 + t[1] - 1)); il.add(new InsnNode(IADD));
        il.add(t[2] > 127 ? new IntInsnNode(SIPUSH, t[2]) : new IntInsnNode(BIPUSH, t[2])); il.add(new InsnNode(I2B)); il.add(new InsnNode(BASTORE)); }
      fHinit.instructions.insert(fPutS, il);
      InsnList m2 = new InsnList(); m2.add(new IntInsnNode(SIPUSH, 255)); m2.add(new InsnNode(IAND)); fHd.instructions.insert(fRd, m2); });
    if (dry) { for (Object[] t : todo) System.out.println("DRY " + t[3]); return; }
    // ---- terapkan ----
    for (Object[] t : todo) { AbstractInsnNode n = (AbstractInsnNode) t[1]; own.get(n).instructions.set(n, mk((String) t[2])); }
    for (Runnable r : actions) r.run();
    ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]));
    for (ZipEntry e : Collections.list(z.entries())) { byte[] data; ClassNode c = e.getName().endsWith(".class") ? cls.get(e.getName().substring(0, e.getName().length() - 6)) : null;
      if (c != null) { ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS); c.accept(w); data = w.toByteArray(); } else data = z.getInputStream(e).readAllBytes();
      out.putNextEntry(new ZipEntry(e.getName())); out.write(data); out.closeEntry(); }
    out.close(); System.out.println("OK -> " + a[1]);
  }
  static ClassNode c(Map<String, ClassNode> m, String n) { ClassNode c = m.get(n); if (c == null) fail("kelas " + n); return c; }
}

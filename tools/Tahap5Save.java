import java.io.*; import java.util.*; import java.util.zip.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/**
 * BAGIAN 86 Tahap 5a: Save/Load (e.an = simpan, e.ao = muat) untuk id 1..200 (stride 201).
 * Pakai (SEKALI, di atas jar s4b):
 *   java $X repo/tools/Tahap5Save.java tools/AoW2_GL_classes_s4b.jar tools/AoW2_GL_classes_s5a.jar [--dry]
 * Aturan per metode (an, ao): R1 hitungan kolom eu 100->200; R2 stride kolom 101->201; R3 ev (7 bit, 51) -> (8 bit, 101);
 *   R4 h.eD (7 bit, offset 1) -> (9 bit, offset 201); R5 h.eh/h.ei (8 bit, offset 128) -> (9 bit, offset 200);
 *   R6 metode baru e.t5()V (dipanggil di awal an/ao): bit/offset DATA kolom id eu (ah[ai[8]+c], ah[ai[9]+c]) -> 9 bit / 200.
 * Gagal keras bila jumlah situs per aturan != 1 per metode.
 */
public class Tahap5Save implements Opcodes {
  static final int[] IDCOLS = {16, 19, 20, 21, 22, 49, 50, 55, 57, 67};
  static final Set<String> OFF = Set.of(System.getProperty("off","-").split(","));
  static void fail(String s) { System.err.println("GAGAL: " + s); System.exit(2); }
  static String t(AbstractInsnNode n) {
    int o = n.getOpcode();
    if (n instanceof IntInsnNode i) return (o == BIPUSH ? "BIPUSH " : o == SIPUSH ? "SIPUSH " : "NEWARRAY ") + i.operand;
    if (n instanceof FieldInsnNode f) return Printer0.op(o) + " " + f.owner + "." + f.name;
    if (n instanceof MethodInsnNode m) return Printer0.op(o) + " " + m.owner + "." + m.name;
    if (n instanceof VarInsnNode v) return Printer0.op(o) + " " + v.var;
    return Printer0.op(o);
  }
  static class Printer0 { static String op(int o) { return jdk.internal.org.objectweb.asm.util.Printer.OPCODES[o]; } }
  static List<AbstractInsnNode> ops(MethodNode m) { List<AbstractInsnNode> l = new ArrayList<>(); for (AbstractInsnNode n : m.instructions) if (n.getOpcode() >= 0) l.add(n); return l; }
  static boolean at(List<AbstractInsnNode> l, int i, String... s) { if (i < 0 || i + s.length > l.size()) return false; for (int k = 0; k < s.length; k++) if (!t(l.get(i + k)).equals(s[k])) return false; return true; }
  static boolean fieldBefore(List<AbstractInsnNode> l, int i, String f) { for (int k = i - 1; k >= Math.max(0, i - 8); k--) if (l.get(k) instanceof FieldInsnNode x && x.getOpcode() == GETFIELD) return (x.owner + "." + x.name).equals(f); return false; }
  static IntInsnNode bi(int v) { return new IntInsnNode(v >= -128 && v <= 127 ? BIPUSH : SIPUSH, v); }
  public static void main(String[] a) throws Exception {
    boolean dry = a.length > 2;
    ZipFile z = new ZipFile(a[0]); Map<String, ClassNode> cls = new LinkedHashMap<>();
    for (ZipEntry e : Collections.list(z.entries())) if (e.getName().endsWith(".class") && !e.getName().startsWith("crk/")) { ClassNode c = new ClassNode(); new ClassReader(z.getInputStream(e)).accept(c, 0); cls.put(c.name, c); }
    ClassNode E = cls.get("e"); if (E == null) fail("kelas e");
    int total = 0;
    for (String mn : new String[]{"an", "ao"}) {
      MethodNode m = null; for (MethodNode x : E.methods) if (x.name.equals(mn) && x.desc.equals("()V")) m = x; if (m == null) fail("metode " + mn);
      final MethodNode M = m; List<AbstractInsnNode> l = ops(m); int[] cnt = new int[6]; List<Runnable> act = new ArrayList<>();
      for (int i = 0; i < l.size(); i++) {
        final int ii = i;
        if (at(l, i, "BIPUSH 100", "ALOAD 0", "GETFIELD e.ah") && i >= 2 && t(l.get(i - 2)).equals("BIPUSH 52")) { cnt[1]++; act.add(() -> M.instructions.set(l.get(ii), bi(200))); }
        if (at(l, i, "BIPUSH 101", "IADD") && l.get(i + 2).getOpcode() == ISTORE) { cnt[2]++; act.add(() -> M.instructions.set(l.get(ii), bi(201))); }
        if (at(l, i, "BIPUSH 7", "ICONST_0", "BIPUSH 51", "ICONST_0") && (t(l.get(i + 4)).equals("INVOKESPECIAL e.a") || t(l.get(i + 4)).equals("INVOKESPECIAL e.b"))) { cnt[3]++; if (!OFF.contains("3")) act.add(() -> { M.instructions.set(l.get(ii), bi(8)); M.instructions.set(l.get(ii + 2), bi(101)); }); }
        if (at(l, i, "BIPUSH 7", "ICONST_0", "BIPUSH 60", "ICONST_1") && fieldBefore(l, i, "h.eD")) { cnt[4]++; if (!OFF.contains("4")) act.add(() -> { M.instructions.set(l.get(ii), bi(9)); M.instructions.set(l.get(ii + 3), bi(201)); }); }
        if (at(l, i, "BIPUSH 8", "ICONST_0", "SIPUSH 400", "SIPUSH 128") && (fieldBefore(l, i, "h.eh") || fieldBefore(l, i, "h.ei"))) { cnt[5]++; if (!OFF.contains("5")) act.add(() -> { M.instructions.set(l.get(ii), bi(9)); M.instructions.set(l.get(ii + 3), bi(200)); }); }
      }
      int[] want = {0, 1, mn.equals("an") ? 1 : 0, 1, 1, 2};
      if (mn.equals("ao")) { int pre = 0; for (int i = 0; i + 3 < l.size(); i++) if (at(l, i, "BIPUSH 52", "IF_ICMPGE", "SIPUSH 201", "IADD")) pre++; if (pre != 1) fail("ao stride 201 bawaan T4b tak ditemukan: " + pre); }
      for (int k = 1; k <= 5; k++) if (cnt[k] != want[k]) fail(mn + " aturan R" + k + " situs=" + cnt[k] + " harap " + want[k]);
      System.out.println(mn + ": R1=" + cnt[1] + " R2=" + cnt[2] + " R3=" + cnt[3] + " R4=" + cnt[4] + " R5=" + cnt[5]);
      if (dry) continue;
      for (Runnable r : act) r.run();
      InsnList h = new InsnList(); h.add(new VarInsnNode(ALOAD, 0)); h.add(new MethodInsnNode(INVOKESPECIAL, "e", "t5", "()V", false)); m.instructions.insert(h); total++;
    }

    // R7: penghitung loop byte (I2B sebelum ISTORE) yang dibandingkan dengan konstanta > 127 -> loop tak berujung. Buang I2B.
    int r7 = 0;
    for (ClassNode cn : cls.values()) for (MethodNode mm : cn.methods) {
      List<AbstractInsnNode> l = ops(mm); Set<Integer> vars = new TreeSet<>();
      for (int i = 0; i + 2 < l.size(); i++) if (l.get(i).getOpcode() == ILOAD && l.get(i + 1) instanceof IntInsnNode ii && ii.getOpcode() == SIPUSH && ii.operand >= 128 && ii.operand <= 400 && l.get(i + 2).getOpcode() >= IF_ICMPEQ && l.get(i + 2).getOpcode() <= IF_ICMPLE) vars.add(((VarInsnNode) l.get(i)).var);
      for (int v : vars) { int c = 0; for (int i = 0; i + 1 < l.size(); i++) if (l.get(i).getOpcode() == I2B && l.get(i + 1).getOpcode() == ISTORE && ((VarInsnNode) l.get(i + 1)).var == v) { c++; if (!dry) mm.instructions.remove(l.get(i)); }
        if (c > 0) { r7 += c; System.out.println("R7 " + cn.name + "." + mm.name + mm.desc + " var" + v + " I2B dibuang=" + c); } }
    }
    System.out.println("R7 total I2B dibuang=" + r7);
    if (dry) return;
    MethodNode t5 = new MethodNode(ACC_PRIVATE, "t5", "()V", null, null); InsnList s = t5.instructions;
    for (int c : OFF.contains("6") ? new int[0] : IDCOLS) for (int w = 0; w < 2; w++) {
      s.add(new VarInsnNode(ALOAD, 0)); s.add(new FieldInsnNode(GETFIELD, "e", "ah", "[B"));
      s.add(new VarInsnNode(ALOAD, 0)); s.add(new FieldInsnNode(GETFIELD, "e", "ai", "[S")); s.add(bi(8 + w)); s.add(new InsnNode(SALOAD)); s.add(bi(c)); s.add(new InsnNode(IADD));
      if (w == 0) s.add(bi(9)); else { s.add(bi(200)); s.add(new InsnNode(I2B)); }
      s.add(new InsnNode(BASTORE)); }
    s.add(new InsnNode(RETURN)); t5.maxStack = 6; t5.maxLocals = 1; E.methods.add(t5);
    ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]));
    for (ZipEntry e : Collections.list(z.entries())) { byte[] data; ClassNode c = e.getName().endsWith(".class") ? cls.get(e.getName().substring(0, e.getName().length() - 6)) : null;
      if (c != null) { ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS); c.accept(w); data = w.toByteArray(); } else data = z.getInputStream(e).readAllBytes();
      out.putNextEntry(new ZipEntry(e.getName())); out.write(data); out.closeEntry(); }
    out.close(); System.out.println("OK -> " + a[1]);
  }
}

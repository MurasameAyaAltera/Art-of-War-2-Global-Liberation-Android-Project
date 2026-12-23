import java.io.*; import java.nio.file.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Random Map: judul balik + Mountain/Forest meniru map contoh (laporan user 2026-12-23, jar s6q -> s6r).
 *
 *  Layar: judul kedua layar "RANDOM GENERATOR" -> "RANDOM MAP" (ID "PETA ACAK" lewat lg,
 *  konsisten menu CUSTOM GAME), segitiga/panah kiri-kanan nilai di SETTINGS yang ditambah
 *  RandomGeneratorPatch dihapus seluruhnya. START/SETTINGS tetap di tengah (y165/179),
 *  keterangan layout tetap ikut bahasa (lg.t).
 *
 *  Hasil peta: aowtool/RandomGen.class diganti hasil compile sumber editor
 *  app/src/main/java/com/aowmaps/tool/RandomGen.java (paket aowtool, -source 8 -target 8,
 *  versi class 52 -> 51). MOUNTAIN meniru "Save Rogers" (map12: batu sel 38%, pohon 16%,
 *  danau 6,7%, bebas 33%): pass lebih sempit, massa gunung dominan batu, danau cekungan
 *  lebih besar/banyak, lembah terang tanah lebih sedikit. FOREST meniru "Miguel Capture"
 *  (campaign K3: pohon sel 31%, air 14%, bebas 46%, rute 3): cluster pohon lebih besar/
 *  rapat/tebal, jalan setapak rumput tipis 1-2 sel, tanah hanya kantong basis.
 *  RIVER, DESERT, OFF tidak disentuh (hasil seed sama byte-identik, dibuktikan probe).
 *  lg.class diganti hasil compile tools/lang/lg.java (pasangan GENERATOR ACAK dicabut).
 *
 *  Siapkan dulu (dari root repo):
 *    mkdir -p /tmp/aowtool-src/aowtool /tmp/aowtool-classes /tmp/lg-classes
 *    for f in AowMap Passability MapScript Briefing RandomGen Power; do
 *      sed 's/^package com.aowmaps.tool;/package aowtool;/' \
 *        app/src/main/java/com/aowmaps/tool/$f.java > /tmp/aowtool-src/aowtool/$f.java; done
 *    javac -nowarn -source 8 -target 8 -d /tmp/aowtool-classes /tmp/aowtool-src/aowtool/*.java
 *    javac -nowarn -source 8 -target 8 -cp <sim>/out:masuk.jar -d /tmp/lg-classes tools/lang/lg.java
 *  Pakai SEKALI di atas s6q:
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/RandomMapPatch.java masuk.jar keluar.jar /tmp/aowtool-classes/aowtool /tmp/lg-classes/lg.class
 *  Gagal keras bila situs tidak persis (termasuk sudah dipatch), bila himpunan
 *  aowtool/RandomGen*.class di jar != di direktori compile, atau class pengganti
 *  memakai invokedynamic. */
public class RandomMapPatch {
  static MethodNode method(ClassNode c, String name, String desc) {
    for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
    throw new IllegalStateException(c.name + "." + name + desc + " tidak ada");
  }
  static byte[] write(ClassNode c) {
    ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
      protected String getCommonSuperClass(String a, String b) { return "java/lang/Object"; }
    };
    c.accept(w); return w.toByteArray();
  }
  /** Turunkan versi class 52 -> 51; tolak invokedynamic (tag 18) di constant pool. */
  static byte[] down51(byte[] b, String name) {
    if (b.length < 10 || (b[0] & 0xff) != 0xca || (b[1] & 0xff) != 0xfe)
      throw new IllegalStateException(name + ": bukan class");
    int major = ((b[6] & 0xff) << 8) | (b[7] & 0xff);
    if (major != 51 && major != 52)
      throw new IllegalStateException(name + ": major " + major + " (wajib 51/52)");
    int cp = ((b[8] & 0xff) << 8) | (b[9] & 0xff), p = 10;
    for (int i = 1; i < cp; i++) {
      int tag = b[p++] & 0xff;
      switch (tag) {
        case 1: p += 2 + (((b[p] & 0xff) << 8) | (b[p + 1] & 0xff)); break;
        case 3: case 4: p += 4; break;
        case 5: case 6: p += 8; i++; break;
        case 7: case 8: case 16: case 19: case 20: p += 2; break;
        case 9: case 10: case 11: case 12: case 17: p += 4; break;
        case 15: p += 3; break;
        case 18: throw new IllegalStateException(name + ": invokedynamic, tidak aman diturunkan ke 51");
        default: throw new IllegalStateException(name + ": tag CP " + tag + " tidak dikenal");
      }
    }
    byte[] r = b.clone(); r[6] = 0; r[7] = 51; return r;
  }
  static boolean isPush(AbstractInsnNode i, int v) {
    return (i.getOpcode() == Opcodes.BIPUSH || i.getOpcode() == Opcodes.SIPUSH)
        && ((IntInsnNode) i).operand == v;
  }
  static boolean isCall(AbstractInsnNode i, int op, String owner, String name) {
    return i.getOpcode() == op && i instanceof MethodInsnNode
        && ((MethodInsnNode) i).owner.equals(owner) && ((MethodInsnNode) i).name.equals(name);
  }
  static byte[] patchRmn(byte[] b) {
    ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0);
    MethodNode pt = method(c, "pt", "(Ljavax/microedition/lcdui/Graphics;Ljavax/microedition/lcdui/Canvas;)V");
    AbstractInsnNode[] ins = pt.instructions.toArray();
    int titles = 0, arrows = 0;
    for (int k = 0; k < ins.length; k++) {
      AbstractInsnNode i = ins[k];
      if (i instanceof LdcInsnNode && "RANDOM GENERATOR".equals(((LdcInsnNode) i).cst)) {
        ((LdcInsnNode) i).cst = "RANDOM MAP"; titles++;
      }
      // segitiga nilai: blok sesudah txt(...) yang menggambar RSet.text(row), dari
      // iload 20 / iload 7 / if_icmpne sampai fillTriangle kedua -> hapus seluruhnya
      if (isCall(i, Opcodes.INVOKESTATIC, "crk/RSet", "text")
          && k + 4 < ins.length && isCall(ins[k + 1], Opcodes.INVOKESTATIC, "rmn", "txt")
          && ins[k + 2].getOpcode() == Opcodes.ILOAD && ((VarInsnNode) ins[k + 2]).var == 20
          && ins[k + 3].getOpcode() == Opcodes.ILOAD && ((VarInsnNode) ins[k + 3]).var == 7
          && ins[k + 4].getOpcode() == Opcodes.IF_ICMPNE) {
        int tris = 0, last = -1;
        for (int j = k + 2; j < ins.length && tris < 2; j++) {
          if (isCall(ins[j], Opcodes.INVOKEVIRTUAL, "javax/microedition/lcdui/Graphics", "fillTriangle")) {
            tris++; last = j;
          }
        }
        if (tris != 2) throw new IllegalStateException("blok segitiga tidak persis: fillTriangle=" + tris);
        for (int j = k + 2; j <= last; j++) pt.instructions.remove(ins[j]);
        arrows++;
      }
    }
    if (titles != 2 || arrows != 1)
      throw new IllegalStateException("situs rmn.pt tidak persis: judul=" + titles + " segitiga=" + arrows
          + " (wajib 2/1) — jar mungkin sudah dipatch / bukan s6q");
    return write(c);
  }
  public static void main(String[] a) throws Exception {
    if (a.length != 4) {
      System.err.println("pakai: RandomMapPatch masuk.jar keluar.jar dirAowtoolClasses lg.class");
      System.exit(2);
    }
    Map<String, byte[]> repl = new TreeMap<String, byte[]>();
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(Paths.get(a[2]), "RandomGen*.class")) {
      for (Path pth : ds) repl.put("aowtool/" + pth.getFileName().toString(),
          down51(Files.readAllBytes(pth), pth.getFileName().toString()));
    }
    if (repl.isEmpty()) throw new IllegalStateException("tidak ada RandomGen*.class di " + a[2]);
    byte[] lg = down51(Files.readAllBytes(Paths.get(a[3])), "lg.class");
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream();
    Set<String> seen = new TreeSet<String>(); int nLg = 0, nRmn = 0; long rgTime = 0;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes(); String n = en.getName();
        if (repl.containsKey(n)) { b = repl.get(n); seen.add(n); rgTime = en.getTime(); }
        else if (n.startsWith("aowtool/RandomGen") && n.endsWith(".class"))
          throw new IllegalStateException(n + " ada di jar tapi tidak di hasil compile");
        else if (n.equals("lg.class")) { b = lg; nLg++; }
        else if (n.equals("rmn.class")) { b = patchRmn(b); nRmn++; }
        JarEntry e2 = new JarEntry(n); e2.setTime(en.getTime());
        out.putNextEntry(e2); out.write(b); out.closeEntry();
      }
      // inner class baru dari sumber (mis. Comparator rute alternatif) belum ada di jar lama: sisipkan
      for (Map.Entry<String, byte[]> e : repl.entrySet()) {
        if (seen.contains(e.getKey())) continue;
        JarEntry e2 = new JarEntry(e.getKey()); e2.setTime(rgTime);
        out.putNextEntry(e2); out.write(e.getValue()); out.closeEntry();
        seen.add(e.getKey());
      }
    }
    if (!seen.equals(repl.keySet()) || nLg != 1 || nRmn != 1)
      throw new IllegalStateException("penggantian tidak persis: RandomGen " + seen.size() + "/" + repl.size()
          + ", lg=" + nLg + ", rmn=" + nRmn);
    try (OutputStream os = new FileOutputStream(a[1])) { os.write(bos.toByteArray()); }
    System.out.println("OK RandomGen " + repl.size() + " class + lg.class (versi 51), rmn.pt judul RANDOM MAP + segitiga dihapus");
  }
}

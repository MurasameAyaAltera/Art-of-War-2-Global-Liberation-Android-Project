import java.io.*; import java.nio.file.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Random Generator sesuai nama layout (laporan user 2026-12-23, jar s6p -> s6q).
 *
 *  Hasil peta: aowtool/RandomGen.class diganti hasil compile sumber editor
 *  app/src/main/java/com/aowmaps/tool/RandomGen.java (paket diganti aowtool,
 *  -source 8 -target 8, lalu versi class diturunkan 52 -> 51 seperti lg).
 *  Generator dalam game (crk/RPost) dan editor memang berbagi logika yang
 *  sama (aowtool.RandomGen == com.aowmaps.tool.RandomGen), jadi satu sumber
 *  ini mengubah keduanya. Perubahan generatornya sendiri ada di sumber itu:
 *  RIVER pohon lebih tipis + tempat menyeberang lebih banyak + jaringan
 *  jalan, FOREST pohon tidak menutup separuh peta + jalan setapak rumput
 *  lebih banyak + laut dikurangi, MOUNTAIN jalan/pass lebih banyak.
 *  Jalur DESERT dan OFF tidak disentuh (terbukti hasil seed sama identik).
 *
 *  Layar: judul kedua layar "RANDOM MAP"/"MAP SETTINGS" -> "RANDOM
 *  GENERATOR" (ID "GENERATOR ACAK" lewat lg), START/SETTINGS digeser
 *  turun 4 (teks y161/175 -> 165/179, highlight 155 -> 159, pitch tetap
 *  14), keterangan layout baris 0 dibungkus lg.t (sebelumnya selalu
 *  Indonesia), dan panah kecil kiri/kanan nilai pada baris terpilih.
 *  lg.class diganti hasil compile tools/lang/lg.java (pasangan judul +
 *  terjemahan keterangan layout), versi class 51.
 *
 *  Siapkan dulu (dari root repo):
 *    mkdir -p /tmp/aowtool-src/aowtool /tmp/aowtool-classes /tmp/lg-classes
 *    for f in AowMap Passability MapScript Briefing RandomGen Power; do
 *      sed 's/^package com.aowmaps.tool;/package aowtool;/' \
 *        app/src/main/java/com/aowmaps/tool/$f.java > /tmp/aowtool-src/aowtool/$f.java; done
 *    javac -nowarn -source 8 -target 8 -d /tmp/aowtool-classes /tmp/aowtool-src/aowtool/*.java
 *    javac -nowarn -source 8 -target 8 -cp <sim>/out:masuk.jar -d /tmp/lg-classes tools/lang/lg.java
 *  Pakai SEKALI di atas s6p:
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/RandomGeneratorPatch.java masuk.jar keluar.jar /tmp/aowtool-classes/aowtool /tmp/lg-classes/lg.class
 *  Gagal keras bila situs tidak persis (termasuk sudah dipatch), bila
 *  himpunan aowtool/RandomGen*.class di jar != di direktori compile, atau
 *  bila class pengganti memakai invokedynamic (tidak aman di versi 51). */
public class RandomGeneratorPatch {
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
    int title1 = 0, title2 = 0, hl = 0, yStart = 0, ySet = 0, hint = 0, arrows = 0;
    for (int k = 0; k < ins.length; k++) {
      AbstractInsnNode i = ins[k];
      if (i instanceof LdcInsnNode && "RANDOM MAP".equals(((LdcInsnNode) i).cst)) {
        ((LdcInsnNode) i).cst = "RANDOM GENERATOR"; title1++;
      } else if (i instanceof LdcInsnNode && "MAP SETTINGS".equals(((LdcInsnNode) i).cst)) {
        ((LdcInsnNode) i).cst = "RANDOM GENERATOR"; title2++;
      }
      // highlight item layar pertama: iconst_3, sipush 155, bipush 14, iload 6, imul, iadd ... anim
      if (isPush(i, 155) && k >= 1 && ins[k - 1].getOpcode() == Opcodes.ICONST_3
          && k + 1 < ins.length && isPush(ins[k + 1], 14)) {
        pt.instructions.set(i, new IntInsnNode(Opcodes.SIPUSH, 159)); hl++;
      }
      // teks START/SETTINGS: sipush y, getstatic hlO, iconst_0/1, iaload, iadd
      if ((isPush(i, 161) || isPush(i, 175)) && k + 2 < ins.length
          && ins[k + 1].getOpcode() == Opcodes.GETSTATIC
          && ((FieldInsnNode) ins[k + 1]).name.equals("hlO")) {
        if (ins[k + 2].getOpcode() == Opcodes.ICONST_0 && isPush(i, 161)) {
          pt.instructions.set(i, new IntInsnNode(Opcodes.SIPUSH, 165)); yStart++;
        } else if (ins[k + 2].getOpcode() == Opcodes.ICONST_1 && isPush(i, 175)) {
          pt.instructions.set(i, new IntInsnNode(Opcodes.SIPUSH, 179)); ySet++;
        }
      }
      // keterangan layout ikut bahasa: RSet.hint(...) -> lg.t(RSet.hint(...))
      if (isCall(i, Opcodes.INVOKESTATIC, "crk/RSet", "hint")) {
        pt.instructions.insert(i, new MethodInsnNode(Opcodes.INVOKESTATIC, "lg", "t",
            "(Ljava/lang/String;)Ljava/lang/String;", false));
        hint++;
      }
      // panah nilai: sesudah txt(...) yang menggambar RSet.text(row) di loop baris
      if (isCall(i, Opcodes.INVOKESTATIC, "crk/RSet", "text")
          && k + 1 < ins.length && isCall(ins[k + 1], Opcodes.INVOKESTATIC, "rmn", "txt")) {
        pt.instructions.insert(ins[k + 1], arrowCode());
        arrows++;
      }
    }
    if (title1 != 1 || title2 != 1 || hl != 1 || yStart != 1 || ySet != 1 || hint != 2 || arrows != 1)
      throw new IllegalStateException("situs rmn.pt tidak persis: judul1=" + title1 + " judul2=" + title2
          + " highlight=" + hl + " yStart=" + yStart + " ySet=" + ySet + " hint=" + hint + " panah=" + arrows
          + " (wajib 1/1/1/1/1/2/1) — jar mungkin sudah dipatch / bukan s6p");
    return write(c);
  }
  /** Panah kiri/kanan nilai baris terpilih. Lokal pt: 0=g, 7=baris terpilih, 12=lebar kotak,
   *  15=x kotak, 20=indeks baris, 21=y baris. Nilai rata kanan di x+lebar-12. */
  static InsnList arrowCode() {
    InsnList l = new InsnList();
    LabelNode end = new LabelNode();
    l.add(new VarInsnNode(Opcodes.ILOAD, 20));
    l.add(new VarInsnNode(Opcodes.ILOAD, 7));
    l.add(new JumpInsnNode(Opcodes.IF_ICMPNE, end));
    l.add(new VarInsnNode(Opcodes.ALOAD, 0));
    l.add(new LdcInsnNode(Integer.valueOf(14269439)));
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "javax/microedition/lcdui/Graphics", "setColor", "(I)V", false));
    // panah kanan: (vr+1,cy-3) (vr+1,cy+3) (vr+5,cy), vr = x+lebar-12, cy = yBaris+8
    l.add(new VarInsnNode(Opcodes.ALOAD, 0));
    for (int[] pt : new int[][]{{1, 5}, {1, 11}, {5, 8}}) {
      l.add(new VarInsnNode(Opcodes.ILOAD, 15));
      l.add(new VarInsnNode(Opcodes.ILOAD, 12));
      l.add(new InsnNode(Opcodes.IADD));
      l.add(new IntInsnNode(Opcodes.BIPUSH, 12 - pt[0]));
      l.add(new InsnNode(Opcodes.ISUB));
      l.add(new VarInsnNode(Opcodes.ILOAD, 21));
      l.add(new IntInsnNode(Opcodes.BIPUSH, pt[1]));
      l.add(new InsnNode(Opcodes.IADD));
    }
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "javax/microedition/lcdui/Graphics", "fillTriangle", "(IIIIII)V", false));
    // panah kiri: (vl-5,cy-3) (vl-5,cy+3) (vl-9,cy), vl = vr - lebar teks nilai
    l.add(new VarInsnNode(Opcodes.ALOAD, 0));
    for (int[] pt : new int[][]{{5, 5}, {5, 11}, {9, 8}}) {
      l.add(new VarInsnNode(Opcodes.ILOAD, 15));
      l.add(new VarInsnNode(Opcodes.ILOAD, 12));
      l.add(new InsnNode(Opcodes.IADD));
      l.add(new IntInsnNode(Opcodes.BIPUSH, 12));
      l.add(new InsnNode(Opcodes.ISUB));
      l.add(new VarInsnNode(Opcodes.ILOAD, 20));
      l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "crk/RSet", "text", "(I)Ljava/lang/String;", false));
      l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "rmn", "ccTw", "(Ljava/lang/String;)I", false));
      l.add(new InsnNode(Opcodes.ISUB));
      l.add(new IntInsnNode(Opcodes.BIPUSH, pt[0]));
      l.add(new InsnNode(Opcodes.ISUB));
      l.add(new VarInsnNode(Opcodes.ILOAD, 21));
      l.add(new IntInsnNode(Opcodes.BIPUSH, pt[1]));
      l.add(new InsnNode(Opcodes.IADD));
    }
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "javax/microedition/lcdui/Graphics", "fillTriangle", "(IIIIII)V", false));
    l.add(end);
    return l;
  }
  public static void main(String[] a) throws Exception {
    if (a.length != 4) {
      System.err.println("pakai: RandomGeneratorPatch masuk.jar keluar.jar dirAowtoolClasses lg.class");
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
    System.out.println("OK RandomGen " + repl.size() + " class + lg.class (versi 51), rmn.pt judul/item/hint/panah");
  }
}

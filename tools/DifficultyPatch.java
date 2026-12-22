import java.io.*; import java.util.*; import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*; import jdk.internal.org.objectweb.asm.tree.*;
/** Difficulty bisa diatur dari Map Editor (permintaan user 2026-12-22, script
 *  Python versi JAR lama tools/aow2_difficulty.py sebagai acuan parameter).
 *
 *  Analisis zd s6l: metode/field sama dengan build_zd script (score/prod/gv/gw/
 *  mark/skill/fire/timer/money/hit/bar + k/r0/r1, dipanggil e: bar/score,
 *  h: sisanya; h.J sudah "already" untuk patch timer script), TAPI nilai
 *  tabelnya lebih ringan dari preset "current" script dan hit() sudah adaptasi
 *  limit-100 (pembagi tim 100, h.F short[], offset 4623/3216). Menimpa zd
 *  dengan hasil build_zd script akan merusak hit dan mengubah keseimbangan.
 *
 *  Perbaikan: zd.class diganti hasil kompilasi tools/zd.java — rumus persis
 *  s6l, tabel string charAt menjadi public static int[70] T (14 parameter
 *  urutan script x 5 level, pct1 x10) bernilai awal tabel s6l persis. Host
 *  Android (DifficultyConfig) mengisi T dari difficulty.json di root data
 *  saat boot dan saat kembali dari editor; tanpa berkas = perilaku s6l.
 *  Tidak ada class lain yang berubah.
 *
 *  Pakai SEKALI di atas s6l:
 *    javac --release 8 -cp masuk.jar -d keluar tools/zd.java
 *    java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
 *         --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED \
 *         tools/DifficultyPatch.java masuk.jar keluar/zd.class keluar.jar
 *  Gagal keras bila zd lama tidak berbentuk s6l (metode/field beda), zd baru
 *  tidak punya T/method lengkap, atau patch sudah diterapkan (zd lama punya T). */
public class DifficultyPatch {
  static Set<String> methods(ClassNode c) {
    Set<String> s = new TreeSet<String>();
    for (MethodNode m : c.methods) s.add(m.name + m.desc);
    return s;
  }
  static Set<String> fields(ClassNode c) {
    Set<String> s = new TreeSet<String>();
    for (FieldNode f : c.fields) s.add(f.name + ":" + f.desc);
    return s;
  }
  public static void main(String[] a) throws Exception {
    if (a.length != 3) { System.err.println("pakai: DifficultyPatch masuk.jar zd.class keluar.jar"); System.exit(2); }
    byte[] zdNew = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[1]));
    ClassNode nc = new ClassNode(); new ClassReader(zdNew).accept(nc, 0);
    Set<String> wantM = new TreeSet<String>(Arrays.asList(
        "<init>()V", "score(II)I", "prod(ILh;)I", "gv(Lh;)I", "gw(Lh;)I",
        "mark(Le;)I", "skill()I", "fire(Le;)I", "timer(Le;)I", "money(Lh;I)I",
        "hit(Lh;II)V", "bar(ILe;)I"));
    if (!nc.name.equals("zd") || !methods(nc).containsAll(wantM)
        || !fields(nc).contains("T:[I") || !fields(nc).contains("k:I")
        || !fields(nc).contains("r0:I") || !fields(nc).contains("r1:I"))
      throw new IllegalStateException("zd.class baru harus punya T:[I, k/r0/r1, dan 12 metode zd");
    JarFile in = new JarFile(a[0]); ByteArrayOutputStream bos = new ByteArrayOutputStream();
    boolean seen = false;
    try (JarOutputStream out = new JarOutputStream(bos)) {
      for (JarEntry en : Collections.list(in.entries())) {
        byte[] b = in.getInputStream(en).readAllBytes();
        if (en.getName().equals("zd.class")) {
          seen = true;
          ClassNode oc = new ClassNode(); new ClassReader(b).accept(oc, 0);
          if (fields(oc).contains("T:[I"))
            throw new IllegalStateException("zd lama sudah punya T: patch sudah diterapkan");
          if (!methods(oc).equals(wantM)
              || !fields(oc).equals(new TreeSet<String>(Arrays.asList("k:I", "r0:I", "r1:I"))))
            throw new IllegalStateException("zd lama bukan bentuk s6l: metode=" + methods(oc)
                + " field=" + fields(oc));
          b = zdNew;
        }
        out.putNextEntry(new JarEntry(en.getName())); out.write(b); out.closeEntry();
      }
    }
    if (!seen) throw new IllegalStateException("zd.class tidak ada di jar masuk");
    try (FileOutputStream f = new FileOutputStream(a[2])) { f.write(bos.toByteArray()); }
    System.out.println("OK zd.class diganti (T int[70], nilai awal s6l)");
  }
}

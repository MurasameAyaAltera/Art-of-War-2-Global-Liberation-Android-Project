import java.io.*; import java.nio.file.*; import java.util.*; import java.util.jar.*;
/** Panel CHEAT diperbesar 1,5x (permintaan user 2026-12-24, jar s6s -> s6t).
 *
 *  Panel lama 200x119 px game, baris 14, teks glyph ukuran asli. Di viewport
 *  landscape lebar panel baru 300x179, baris 21, teks diskalakan 1,5x lewat
 *  Bridge.textZoom (host Graphics menskalakan glyph lembar font terhadap
 *  tengah baris). Viewport sempit (<480) tetap ukuran lama. Tap baris
 *  langsung memilih+menerapkan baris itu (cht.tap, diteruskan host Touch).
 *  Hanya cht.class yang diganti (sumber tools/cht/cht.java, string lg.t
 *  eksplisit); panel sfx/sted/lg tidak berubah.
 *
 *  Pakai SEKALI di atas s6s:
 *    javac -source 8 -target 8 -cp <host+jar> -d work-cheat/classes tools/cht/cht.java
 *    (major class 52 diturunkan patch ini ke 51, sama seperti bgm.class)
 *    java tools/CheatPanelPatch.java masuk.jar keluar.jar work-cheat/classes/cht.class
 *  Gagal keras bila cht.class sudah memuat textZoom (sudah dipatch). */
public class CheatPanelPatch {
  public static void main(String[] a) throws Exception {
    if (a.length != 3) throw new IllegalArgumentException("pakai: CheatPanelPatch masuk.jar keluar.jar cht.class");
    byte[] newCht = Files.readAllBytes(Paths.get(a[2]));
    if (!new String(newCht, "ISO-8859-1").contains("textZoom"))
      throw new IllegalStateException("cht.class baru tidak memuat textZoom; bukan hasil tools/cht/cht.java");
    int major = ((newCht[6] & 255) << 8) | (newCht[7] & 255);
    if (major == 52) { newCht[6] = 0; newCht[7] = 51; }
    else if (major != 51) throw new IllegalStateException("major cht.class " + major + ", harus 51/52");
    int replaced = 0;
    try (JarInputStream in = new JarInputStream(new FileInputStream(a[0]));
         JarOutputStream out = new JarOutputStream(new FileOutputStream(a[1]))) {
      JarEntry e;
      while ((e = in.getNextJarEntry()) != null) {
        byte[] b = in.readAllBytes();
        if (e.getName().equals("cht.class")) {
          if (new String(b, "ISO-8859-1").contains("textZoom"))
            throw new IllegalStateException("cht.class sudah dipatch (textZoom ada); tidak ditulis ulang");
          b = newCht; replaced++;
        }
        JarEntry ne = new JarEntry(e.getName());
        ne.setTime(e.getTime());
        out.putNextEntry(ne); out.write(b); out.closeEntry();
      }
    }
    if (replaced != 1) { Files.deleteIfExists(Paths.get(a[1])); throw new IllegalStateException("cht.class terganti " + replaced + "x, harus 1"); }
    System.out.println("ok: cht.class diganti (panel CHEAT 1,5x), entri lain utuh");
  }
}

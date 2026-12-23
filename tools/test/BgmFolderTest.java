import com.aowmod.gl.android.BgmFolder;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;

/** Uji desktop Custom BGM folder data (BgmFolder): folder kosong = perilaku
 *  lama, MIDI/MP3 eksternal tampil urut nama, berkas rusak dilewati, pilihan
 *  tersimpan menurut nama, berkas hilang jatuh ke BGM1, batas jumlah.
 *  Pakai (dari root repo):
 *    javac -cp app/src/main/java:<android.jar> -d out tools/test/BgmFolderTest.java
 *    java -cp out:app/src/main/resources BgmFolderTest */
public class BgmFolderTest {
    static int ok, fail;
    static void check(String name, boolean cond) {
        if (cond) ok++; else { fail++; System.out.println("GAGAL " + name); }
    }
    static void write(File f, byte[] b) throws Exception { Files.write(f.toPath(), b); }
    static byte[] midi() { return new byte[] { 'M', 'T', 'h', 'd', 0, 0, 0, 6, 1, 2, 3 }; }
    static byte[] mp3() { return new byte[] { 'I', 'D', '3', 3, 0, 0, 0, 0, 0, 0, 1 }; }

    public static void main(String[] a) throws Exception {
        File root = Files.createTempDirectory("bgmtest").toFile();
        File dir = new File(root, "bgm");
        File persist = new File(root, "bgm-pilihan.txt");
        BgmFolder.init(dir, persist);

        check("folder dibuat otomatis", dir.isDirectory());
        check("README dibuat", new File(dir, "README.txt").isFile());
        check("bawaan 4 (s0..s3 di resources)", BgmFolder.builtinCount() == 4);
        check("folder kosong count=4", BgmFolder.count() == 4);
        check("label bawaan", BgmFolder.label(0).equals("BGM1") && BgmFolder.label(3).equals("BGM4"));
        check("stream bawaan null (jalur APK lama)", BgmFolder.streamForIndex(2) == null);
        check("resolve tanpa pilihan clamp", BgmFolder.resolveSelection(2) == 2
                && BgmFolder.resolveSelection(9) == 0);

        write(new File(dir, "zeta song.mp3"), mp3());
        write(new File(dir, "Alpha Theme.mid"), midi());
        write(new File(dir, "rusak.mp3"), new byte[] { 1, 2, 3, 4, 5 });
        write(new File(dir, "bukan lagu.txt"), mp3());
        write(new File(dir, "Nama Lagu Yang Sangat Panjang Sekali.midi"), midi());
        BgmFolder.refresh();
        check("count 4+3 (rusak/txt dilewati)", BgmFolder.count() == 7);
        check("urut nama: Alpha dulu", BgmFolder.label(4).equals("Alpha Theme"));
        check("label mp3 tanpa ekstensi", BgmFolder.label(6).equals("zeta song"));
        check("label panjang dipotong rapi", BgmFolder.label(5).length() == 16
                && BgmFolder.label(5).endsWith(".."));
        InputStream in = BgmFolder.streamForIndex(6);
        check("stream mp3 folder terbaca", in != null && in.read() == 'I');
        if (in != null) in.close();
        check("magic mp3/midi", BgmFolder.isMp3(mp3()) && BgmFolder.isMidi(midi())
                && !BgmFolder.isMp3(midi()) && !BgmFolder.isMidi(mp3()));

        // Pilihan folder tersimpan menurut nama, boot ulang (init lagi) ketemu indeksnya
        BgmFolder.persistSelection(6);
        BgmFolder.init(dir, persist);
        check("pilihan folder boot ulang", BgmFolder.resolveSelection(0) == 6);
        // Berkas terpilih dihapus -> jatuh BGM1, pilihan dibersihkan
        new File(dir, "zeta song.mp3").delete();
        BgmFolder.refresh();
        check("berkas hilang jatuh BGM1", BgmFolder.resolveSelection(6) == 0);
        check("pilihan bersih sesudah fallback", BgmFolder.resolveSelection(0) == 0);
        // Pilihan bawaan tersimpan
        BgmFolder.persistSelection(2);
        check("pilihan bawaan boot ulang", BgmFolder.resolveSelection(0) == 2);

        // Batas jumlah folder
        for (int i = 0; i < 60; i++) write(new File(dir, String.format("lagu%02d.mp3", i)), mp3());
        BgmFolder.refresh();
        check("batas 50 berkas folder", BgmFolder.count() == 4 + BgmFolder.MAX_FOLDER);

        System.out.println("BgmFolderTest " + ok + "/" + (ok + fail) + (fail == 0 ? " LULUS" : " GAGAL"));
        if (fail > 0) System.exit(1);
    }
}
